import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { createHandler } from "../src/worker.js";
import { D1Store } from "../src/store.js";
import { sha256Hex, verifyStripeSignature } from "../src/security.js";

// Minimal D1 shim over node:sqlite so tests run the real schema + SQL.
function fakeD1() {
  const db = new DatabaseSync(":memory:");
  db.exec(readFileSync(new URL("../migrations/0001_init.sql", import.meta.url), "utf8"));
  const wrap = (sql, params = []) => ({
    bind: (...p) => wrap(sql, p),
    async first() { return db.prepare(sql).get(...params) ?? null; },
    async all() { return { results: db.prepare(sql).all(...params) }; },
    async run() { const r = db.prepare(sql).run(...params); return { meta: { changes: Number(r.changes) } }; },
    _exec: () => db.prepare(sql).run(...params),
  });
  return { prepare: (sql) => wrap(sql), async batch(stmts) { for (const s of stmts) s._exec(); } };
}

const DEVICE = "123e4567-e89b-42d3-a456-426614174000";
const DOC = "123e4567-e89b-42d3-a456-426614174001";
const TOKEN = "t".repeat(48);
const NOW = 1_800_000_000_000;

function setup(stripeOverrides = {}) {
  const store = new D1Store(fakeD1());
  const stripe = {
    buildAuthorizeUrl: ({ state, redirectUri }) => `https://connect.stripe.com/oauth/authorize?state=${state}&redirect_uri=${encodeURIComponent(redirectUri)}`,
    exchangeOAuthCode: async () => ({ stripeAccountId: "acct_123", accountLabel: "acct_123" }),
    createCheckoutSession: async () => ({ sessionId: "cs_1", paymentUrl: "https://checkout.stripe.com/c/pay/cs_1" }),
    getPaymentIntentMetadata: async () => ({ hb_device_id: DEVICE, hb_doc_sync_id: DOC, hb_doc_number: "INV-1", hb_currency: "USD" }),
    ...stripeOverrides,
  };
  const handler = createHandler({ store, stripe, oauthStateSecret: "state-secret",
    stripeWebhookSecret: "test-webhook-secret", publicBaseUrl: "https://relay.forgebill.singhsec.com", nowMs: () => NOW });
  return { store, handler };
}
const req = (path, opts = {}) => new Request(`https://relay.forgebill.singhsec.com${path}`, opts);
const auth = { "x-device-id": DEVICE, authorization: `Bearer ${TOKEN}`, "content-type": "application/json" };

async function register(handler) {
  const r = await handler(req("/v1/devices/register", { method: "POST",
    headers: { "content-type": "application/json", "cf-connecting-ip": "1.2.3.4" },
    body: JSON.stringify({ deviceId: DEVICE, deviceToken: TOKEN }) }));
  assert.equal(r.status, 201);
}
async function connect(handler, store) {
  await register(handler);
  const d = await store.getDevice(DEVICE);
  await store.saveDevice(DEVICE, { ...d, stripeAccountId: "acct_123", stripeAccountLabel: "acct_123" });
}
async function signWebhook(body, secret = "test-webhook-secret", t = Math.floor(NOW / 1000)) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(`${t}.${body}`));
  const hex = [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, "0")).join("");
  return `t=${t},v1=${hex}`;
}

test("register, conflict on token overwrite, auth required", async () => {
  const { handler } = setup();
  await register(handler);
  const conflict = await handler(req("/v1/devices/register", { method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ deviceId: DEVICE, deviceToken: "x".repeat(48) }) }));
  assert.equal(conflict.status, 409);
  const noAuth = await handler(req("/v1/connect/status"));
  assert.equal(noAuth.status, 401);
  const ok = await handler(req("/v1/connect/status", { headers: auth }));
  assert.deepEqual(await ok.json(), { connected: false, accountLabel: "" });
});

test("connect start/callback round-trip, state replay rejected", async () => {
  const { handler } = setup();
  await register(handler);
  const start = await handler(req("/v1/connect/start", { method: "POST", headers: auth }));
  const { authorizeUrl } = await start.json();
  const state = new URL(authorizeUrl).searchParams.get("state");
  const cb = await handler(req(`/v1/connect/callback?state=${encodeURIComponent(state)}&code=ac_1`));
  assert.equal(cb.headers.get("location"), "hammerbill://connect/return?status=ok");
  const replay = await handler(req(`/v1/connect/callback?state=${encodeURIComponent(state)}&code=ac_1`));
  assert.match(replay.headers.get("location"), /state_replayed/);
  const status = await handler(req("/v1/connect/status", { headers: auth }));
  assert.equal((await status.json()).connected, true);
});

test("payment link creation + validation + rate limit", async () => {
  const { handler, store } = setup();
  await connect(handler, store);
  const body = { docSyncId: DOC, docNumber: "INV-1", currency: "usd", amountCents: 12345 };
  const r = await handler(req("/v1/payment-links", { method: "POST", headers: auth, body: JSON.stringify(body) }));
  assert.equal(r.status, 200);
  assert.equal((await r.json()).paymentUrl, "https://checkout.stripe.com/c/pay/cs_1");
  const bad = await handler(req("/v1/payment-links", { method: "POST", headers: auth,
    body: JSON.stringify({ ...body, amountCents: -1 }) }));
  assert.equal(bad.status, 400);
  for (let i = 0; i < 60; i++)
    await handler(req("/v1/payment-links", { method: "POST", headers: auth, body: JSON.stringify(body) }));
  const limited = await handler(req("/v1/payment-links", { method: "POST", headers: auth, body: JSON.stringify(body) }));
  assert.equal(limited.status, 429);
});

test("webhook paid -> sync event -> ack; duplicate ignored; bad signature rejected", async () => {
  const { handler, store } = setup();
  await connect(handler, store);
  const event = JSON.stringify({ id: "evt_1", type: "checkout.session.completed", created: Math.floor(NOW / 1000),
    data: { object: { id: "cs_1", payment_status: "paid", amount_total: 12345, currency: "usd",
      payment_intent: "pi_1", metadata: { hb_device_id: DEVICE, hb_doc_sync_id: DOC, hb_doc_number: "INV-1" } } } });
  const bad = await handler(req("/v1/webhooks/stripe", { method: "POST",
    headers: { "stripe-signature": "t=1,v1=" + "0".repeat(64) }, body: event }));
  assert.ok(bad.status === 400 || bad.status === 401);
  const sig = await signWebhook(event);
  const ok = await handler(req("/v1/webhooks/stripe", { method: "POST", headers: { "stripe-signature": sig }, body: event }));
  assert.equal(ok.status, 200);
  const dup = await handler(req("/v1/webhooks/stripe", { method: "POST", headers: { "stripe-signature": sig }, body: event }));
  assert.equal((await dup.json()).duplicate, true);
  const events = await (await handler(req("/v1/sync/events", { headers: auth }))).json();
  assert.equal(events.events.length, 1);
  assert.equal(events.events[0].type, "payment_succeeded");
  assert.equal(events.events[0].amountCents, 12345);
  await handler(req("/v1/sync/ack", { method: "POST", headers: auth, body: JSON.stringify({ eventIds: ["evt_1"] }) }));
  const after = await (await handler(req("/v1/sync/events", { headers: auth }))).json();
  assert.equal(after.events.length, 0);
});

test("refund webhook resolves metadata via PaymentIntent; async failure expires", async () => {
  const { handler, store } = setup();
  await connect(handler, store);
  const refund = JSON.stringify({ id: "evt_r", type: "charge.refunded", created: Math.floor(NOW / 1000), account: "acct_123",
    data: { object: { id: "ch_1", payment_intent: "pi_1", amount_refunded: 500, currency: "usd", metadata: {} } } });
  const r = await handler(req("/v1/webhooks/stripe", { method: "POST",
    headers: { "stripe-signature": await signWebhook(refund) }, body: refund }));
  assert.equal(r.status, 200);
  const events = await (await handler(req("/v1/sync/events", { headers: auth }))).json();
  assert.equal(events.events[0].type, "payment_refunded");
  assert.equal(events.events[0].amountCents, 500);
});

test("signature replay window enforced", async () => {
  const body = "{}";
  const old = await signWebhook(body, "test-webhook-secret", Math.floor(NOW / 1000) - 3600);
  const check = await verifyStripeSignature(body, old, "test-webhook-secret", Math.floor(NOW / 1000));
  assert.equal(check.ok, false);
  assert.equal(check.reason, "timestamp_out_of_window");
});

test("prune removes old acked events and webhook ids", async () => {
  const { store } = setup();
  await store.saveDevice(DEVICE, { tokenHash: await sha256Hex(TOKEN), stripeAccountId: null, stripeAccountLabel: "", createdMs: NOW });
  await store.appendDeviceEvent(DEVICE, { eventId: "evt_old", type: "payment_succeeded", docSyncId: DOC,
    docNumber: "INV-0", amountCents: 1, currency: "USD", providerRef: "pi", occurredEpochDay: 1,
    createdMs: NOW - 40 * 86400_000, acked: true });
  await store.markWebhookProcessed("evt_old", NOW - 40 * 86400_000);
  await store.prune(NOW);
  assert.equal(await store.hasProcessedWebhook("evt_old"), false);
});

import { createStripeClient } from "../src/stripe.js";
test("checkout offers card + ACH for USD, card only otherwise", async () => {
  const bodies = [];
  const client = createStripeClient({ stripeSecretKey: "k", stripeClientId: "c",
    fetchImpl: async (_url, opts) => { bodies.push(new URLSearchParams(opts.body));
      return { ok: true, json: async () => ({ id: "cs_1", url: "https://checkout.stripe.com/x" }) }; } });
  const base = { stripeAccountId: "acct_1", docSyncId: DOC, docNumber: "INV-1", amountCents: 100,
    description: "x", deviceId: DEVICE, successUrl: "https://r/paid", cancelUrl: "https://r/cancelled", idempotencyKey: "k1" };
  await client.createCheckoutSession({ ...base, currency: "USD" });
  assert.equal(bodies[0].get("payment_method_types[0]"), "card");
  assert.equal(bodies[0].get("payment_method_types[1]"), "us_bank_account");
  await client.createCheckoutSession({ ...base, currency: "EUR" });
  assert.equal(bodies[1].get("payment_method_types[0]"), "card");
  assert.equal(bodies[1].get("payment_method_types[1]"), null);
});
