import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";
import crypto from "node:crypto";
import { createRelayHandler } from "../src/app.mjs";
import { RelayStore } from "../src/store.mjs";
import {
  signOAuthState,
  validatePaymentUrl,
  verifyOAuthState,
  verifyStripeSignature,
} from "../src/security.mjs";

const OAUTH_SECRET = "test-oauth-state-secret-32-bytes-long";
const WEBHOOK_SECRET = "whsec_test_secret_value_123456";

function signWebhook(rawBody, secret, timestampSec) {
  const sig = crypto
    .createHmac("sha256", secret)
    .update(`${timestampSec}.${rawBody}`, "utf8")
    .digest("hex");
  return `t=${timestampSec},v1=${sig}`;
}

async function withServer({ stripeOverrides = {}, nowMs = () => 1_760_000_000_000 } = {}, fn) {
  const store = new RelayStore(null);
  const stripeCalls = [];
  const stripe = {
    buildAuthorizeUrl({ state, redirectUri }) {
      return `https://connect.stripe.com/oauth/authorize?state=${encodeURIComponent(state)}&redirect_uri=${encodeURIComponent(redirectUri)}`;
    },
    async exchangeOAuthCode(code) {
      stripeCalls.push({ op: "exchangeOAuthCode", code });
      return { stripeAccountId: "acct_1TestConnected", accountLabel: "acct_1TestConnected" };
    },
    async createCheckoutSession(input) {
      stripeCalls.push({ op: "createCheckoutSession", input });
      return {
        sessionId: "cs_test_123",
        paymentUrl: "https://checkout.stripe.com/c/pay/cs_test_123",
      };
    },
    ...stripeOverrides,
  };
  const handler = createRelayHandler({
    store,
    stripe,
    oauthStateSecret: OAUTH_SECRET,
    stripeWebhookSecret: WEBHOOK_SECRET,
    publicBaseUrl: "https://relay.example.com",
    nowMs,
  });
  const server = http.createServer(handler);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  try {
    await fn({ baseUrl, store, stripeCalls });
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

test("security: Stripe signature verifies valid, rejects tampered, stale, and supports key rotation", () => {
  const raw = JSON.stringify({ id: "evt_1", type: "checkout.session.completed" });
  const now = 1_760_000_000;
  const valid = signWebhook(raw, WEBHOOK_SECRET, now);
  assert.equal(verifyStripeSignature(raw, valid, WEBHOOK_SECRET, now).ok, true);

  // Key rotation header with old + new v1
  const rotated = `t=${now},v1=${"0".repeat(64)},v1=${valid.split("v1=")[1]}`;
  assert.equal(verifyStripeSignature(raw, rotated, WEBHOOK_SECRET, now).ok, true);

  // Tampered body
  assert.equal(verifyStripeSignature(raw + " ", valid, WEBHOOK_SECRET, now).status, 401);

  // Replay outside 5-minute window
  assert.equal(verifyStripeSignature(raw, valid, WEBHOOK_SECRET, now + 301).status, 400);

  // Wrong secret
  assert.equal(verifyStripeSignature(raw, valid, "whsec_wrong", now).status, 401);
});

test("security: OAuth state HMAC detects tampering and expiration", () => {
  const deviceId = "11111111-1111-4111-8111-111111111111";
  const { state } = signOAuthState({ deviceId }, OAUTH_SECRET, 60_000, 1_000_000);
  const ok = verifyOAuthState(state, OAUTH_SECRET, 1_050_000);
  assert.equal(ok.ok, true);
  assert.equal(ok.payload.deviceId, deviceId);

  // Tampered character
  const tampered = state.slice(0, -2) + "AA";
  assert.equal(verifyOAuthState(tampered, OAUTH_SECRET, 1_050_000).ok, false);

  // Expired
  assert.equal(verifyOAuthState(state, OAUTH_SECRET, 1_060_001).reason, "state_expired");
});

test("security: validatePaymentUrl strictly allows HTTPS Stripe checkout hosts only", () => {
  assert.equal(validatePaymentUrl("https://checkout.stripe.com/c/pay/cs_123"), true);
  assert.equal(validatePaymentUrl("https://buy.stripe.com/test_abc"), true);
  assert.equal(validatePaymentUrl("http://checkout.stripe.com/c/pay/cs_123"), false);
  assert.equal(validatePaymentUrl("https://evil.example/checkout.stripe.com"), false);
  assert.equal(validatePaymentUrl("javascript:alert(1)"), false);
  assert.equal(validatePaymentUrl("https://user:pass@checkout.stripe.com/x"), false);
  assert.equal(validatePaymentUrl("https://checkout.stripe.com/a\nb"), false);
});

test("integration & security: full connect -> payment link -> webhook -> sync -> ack flow", async () => {
  const fixedNow = 1_760_000_000_000;
  const deviceA = "11111111-1111-4111-8111-111111111111";
  const tokenA = "tokA_0123456789abcdef0123456789abcdef";
  const deviceB = "22222222-2222-4222-8222-222222222222";
  const tokenB = "tokB_0123456789abcdef0123456789abcdef";
  const docSyncId = "33333333-3333-4333-8333-333333333333";

  await withServer({ nowMs: () => fixedNow }, async ({ baseUrl, store }) => {
    // 1. Register Device A and verify raw token is hashed, not stored in plaintext.
    let res = await fetch(`${baseUrl}/v1/devices/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ deviceId: deviceA, deviceToken: tokenA }),
    });
    assert.equal(res.status, 201);
    const storedA = store.getDevice(deviceA);
    assert.notEqual(storedA.tokenHash, tokenA);

    // Hijack attempt with same deviceId + different token must fail 409.
    res = await fetch(`${baseUrl}/v1/devices/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ deviceId: deviceA, deviceToken: tokenB }),
    });
    assert.equal(res.status, 409);

    // Register Device B too.
    res = await fetch(`${baseUrl}/v1/devices/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ deviceId: deviceB, deviceToken: tokenB }),
    });
    assert.equal(res.status, 201);

    // 2. Payment link before OAuth connect fails cleanly with 400.
    res = await fetch(`${baseUrl}/v1/payment-links`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Device-Id": deviceA,
        Authorization: `Bearer ${tokenA}`,
      },
      body: JSON.stringify({
        docSyncId,
        docNumber: "INV-1042",
        currency: "USD",
        amountCents: 45000,
      }),
    });
    assert.equal(res.status, 400);

    // 3. Start OAuth & complete callback, verify single-use nonce replay rejection.
    res = await fetch(`${baseUrl}/v1/connect/start`, {
      method: "POST",
      headers: { "X-Device-Id": deviceA, Authorization: `Bearer ${tokenA}` },
    });
    assert.equal(res.status, 200);
    const { authorizeUrl } = await res.json();
    const state = new URL(authorizeUrl).searchParams.get("state");

    res = await fetch(
      `${baseUrl}/v1/connect/callback?code=ac_test_1&state=${encodeURIComponent(state)}`,
      { redirect: "manual" },
    );
    assert.equal(res.status, 302);
    assert.equal(res.headers.get("location"), "hammerbill://connect/return?status=ok");

    // Replaying the same OAuth callback state must be rejected.
    res = await fetch(
      `${baseUrl}/v1/connect/callback?code=ac_test_2&state=${encodeURIComponent(state)}`,
      { redirect: "manual" },
    );
    assert.equal(res.status, 302);
    assert.equal(
      res.headers.get("location"),
      "hammerbill://connect/return?status=error&reason=state_replayed",
    );

    // 4. Create payment link now succeeds and returns allowlisted Stripe URL.
    res = await fetch(`${baseUrl}/v1/payment-links`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Device-Id": deviceA,
        Authorization: `Bearer ${tokenA}`,
      },
      body: JSON.stringify({
        docSyncId,
        docNumber: "INV-1042",
        currency: "USD",
        amountCents: 45000,
      }),
    });
    assert.equal(res.status, 200);
    const link = await res.json();
    assert.equal(link.paymentUrl, "https://checkout.stripe.com/c/pay/cs_test_123");

    // 5. Webhook without valid signature is rejected 401.
    const webhookBody = JSON.stringify({
      id: "evt_paid_1",
      type: "checkout.session.completed",
      created: 1_760_000_000,
      data: {
        object: {
          id: "cs_test_123",
          payment_status: "paid",
          amount_total: 45000,
          currency: "usd",
          payment_intent: "pi_test_1",
          metadata: {
            hb_device_id: deviceA,
            hb_doc_sync_id: docSyncId,
            hb_doc_number: "INV-1042",
          },
        },
      },
    });
    res = await fetch(`${baseUrl}/v1/webhooks/stripe`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "Stripe-Signature": "t=1760000000,v1=deadbeef" },
      body: webhookBody,
    });
    assert.equal(res.status, 401);

    // Signed webhook succeeds, and duplicate delivery is deduplicated.
    const validSig = signWebhook(webhookBody, WEBHOOK_SECRET, 1_760_000_000);
    res = await fetch(`${baseUrl}/v1/webhooks/stripe`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "Stripe-Signature": validSig },
      body: webhookBody,
    });
    assert.equal(res.status, 200);

    res = await fetch(`${baseUrl}/v1/webhooks/stripe`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "Stripe-Signature": validSig },
      body: webhookBody,
    });
    assert.equal(res.status, 200);
    assert.equal((await res.json()).duplicate, true);

    // 6. Tenant isolation: Device B sees 0 events and cannot ack Device A's event.
    res = await fetch(`${baseUrl}/v1/sync/events`, {
      headers: { "X-Device-Id": deviceB, Authorization: `Bearer ${tokenB}` },
    });
    assert.equal(res.status, 200);
    assert.deepEqual((await res.json()).events, []);

    res = await fetch(`${baseUrl}/v1/sync/ack`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Device-Id": deviceB,
        Authorization: `Bearer ${tokenB}`,
      },
      body: JSON.stringify({ eventIds: ["evt_paid_1"] }),
    });
    assert.equal(res.status, 200);

    // Device A still sees its single unacked event.
    res = await fetch(`${baseUrl}/v1/sync/events`, {
      headers: { "X-Device-Id": deviceA, Authorization: `Bearer ${tokenA}` },
    });
    assert.equal(res.status, 200);
    const { events } = await res.json();
    assert.equal(events.length, 1);
    assert.equal(events[0].amountCents, 45000);
    assert.equal(events[0].currency, "USD");
    assert.equal(events[0].docSyncId, docSyncId);

    // Device A acks it -> queue becomes empty.
    res = await fetch(`${baseUrl}/v1/sync/ack`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Device-Id": deviceA,
        Authorization: `Bearer ${tokenA}`,
      },
      body: JSON.stringify({ eventIds: ["evt_paid_1"] }),
    });
    assert.equal(res.status, 200);

    res = await fetch(`${baseUrl}/v1/sync/events`, {
      headers: { "X-Device-Id": deviceA, Authorization: `Bearer ${tokenA}` },
    });
    assert.deepEqual((await res.json()).events, []);
  });
});

test("security: rejects malicious upstream payment URL from Stripe mock", async () => {
  const deviceId = "11111111-1111-4111-8111-111111111111";
  const token = "tokA_0123456789abcdef0123456789abcdef";
  await withServer(
    {
      stripeOverrides: {
        async createCheckoutSession() {
          return { sessionId: "cs_bad", paymentUrl: "https://evil-phishing.example/pay" };
        },
      },
    },
    async ({ baseUrl, store }) => {
      await fetch(`${baseUrl}/v1/devices/register`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ deviceId, deviceToken: token }),
      });
      store.saveDevice(deviceId, {
        ...store.getDevice(deviceId),
        stripeAccountId: "acct_123",
      });
      const res = await fetch(`${baseUrl}/v1/payment-links`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-Device-Id": deviceId,
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          docSyncId: "33333333-3333-4333-8333-333333333333",
          docNumber: "INV-1",
          currency: "USD",
          amountCents: 1000,
        }),
      });
      assert.equal(res.status, 502);
    },
  );
});

test("webhook: charge.refunded resolves metadata via PaymentIntent; async payment succeeds", async () => {
  const fixedNow = 1_760_000_000_000;
  const deviceId = "44444444-4444-4444-8444-444444444444";
  const token = "tokC_0123456789abcdef0123456789abcdef";
  const docSyncId = "55555555-5555-4555-8555-555555555555";
  const meta = { hb_device_id: deviceId, hb_doc_sync_id: docSyncId, hb_doc_number: "INV-9", hb_currency: "USD" };
  await withServer({
    nowMs: () => fixedNow,
    stripeOverrides: { async getPaymentIntentMetadata() { return meta; } },
  }, async ({ baseUrl, store }) => {
    store.saveDevice(deviceId, { tokenHash: "x", stripeAccountId: "acct_1", stripeAccountLabel: "", createdMs: fixedNow });
    const send = async (event) => {
      const raw = JSON.stringify(event);
      return fetch(`${baseUrl}/v1/webhooks/stripe`, {
        method: "POST",
        headers: { "stripe-signature": signWebhook(raw, WEBHOOK_SECRET, fixedNow / 1000) },
        body: raw,
      });
    };
    // Refund charge carries no metadata; relay must fetch it from the PI.
    let res = await send({ id: "evt_refund1", type: "charge.refunded", created: fixedNow / 1000,
      data: { object: { id: "ch_1", payment_intent: "pi_1", amount_refunded: 5000, currency: "usd", metadata: {} } } });
    assert.equal(res.status, 200);
    // Async payment method settling after checkout completion.
    res = await send({ id: "evt_async1", type: "checkout.session.async_payment_succeeded", created: fixedNow / 1000,
      data: { object: { id: "cs_1", payment_intent: "pi_2", amount_total: 12000, currency: "usd", metadata: meta } } });
    assert.equal(res.status, 200);
    // Duplicate async event is idempotent.
    res = await send({ id: "evt_async1", type: "checkout.session.async_payment_succeeded", created: fixedNow / 1000,
      data: { object: { id: "cs_1", payment_intent: "pi_2", amount_total: 12000, currency: "usd", metadata: meta } } });
    assert.equal((await res.json()).duplicate, true);
    const events = store.getUnackedEvents(deviceId);
    assert.equal(events.length, 2);
    assert.equal(events[0].type, "payment_refunded");
    assert.equal(events[0].amountCents, 5000);
    assert.equal(events[1].type, "payment_succeeded");
    assert.equal(events[1].amountCents, 12000);
  });
});

test("security: device registration is rate limited", async () => {
  await withServer({}, async ({ baseUrl }) => {
    let last;
    for (let i = 0; i < 21; i++) {
      last = await fetch(`${baseUrl}/v1/devices/register`, {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ deviceId: `66666666-6666-4666-8666-${String(i).padStart(12, "0")}`,
          deviceToken: "tokR_0123456789abcdef0123456789abcdef" }),
      });
    }
    assert.equal(last.status, 429);
  });
});
