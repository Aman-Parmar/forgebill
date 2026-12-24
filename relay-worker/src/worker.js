// HammerBill payment relay — Cloudflare Worker port of relay/src/app.mjs.
// Same routes/payloads as the Node relay; the app only needs the relay URL.
// Cloudflare terminates TLS and runs this in an isolate: no server to patch,
// no disk, secrets via `wrangler secret`, state in D1.
import {
  DEFAULT_ALLOWED_PAYMENT_HOSTS, isValidUuidV4, sha256Hex, signOAuthState,
  timingSafeEqualHex, validateCreateLinkPayload, validateDeviceRegistration,
  validatePaymentUrl, verifyOAuthState, verifyStripeSignature,
} from "./security.js";
import { D1Store } from "./store.js";
import { createStripeClient } from "./stripe.js";

const MAX_BODY_BYTES = 64 * 1024;

function json(status, data) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8",
               "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" },
  });
}
function redirect(location) {
  return new Response(null, { status: 302, headers: { Location: location, "Cache-Control": "no-store" } });
}
async function readRawBody(request, maxBytes = MAX_BODY_BYTES) {
  const buf = await request.arrayBuffer();
  if (buf.byteLength > maxBytes) { const e = new Error("Payload too large"); e.status = 413; throw e; }
  return new TextDecoder().decode(buf);
}
function parseBearer(request) {
  const auth = request.headers.get("authorization") || "";
  if (!auth.startsWith("Bearer ")) return null;
  const token = auth.slice(7).trim();
  return token.length >= 32 ? token : null;
}

export function createHandler({ store, stripe, oauthStateSecret, stripeWebhookSecret,
  publicBaseUrl, allowedPaymentHosts = DEFAULT_ALLOWED_PAYMENT_HOSTS, nowMs = () => Date.now() }) {

  async function authenticate(request) {
    const deviceId = request.headers.get("x-device-id");
    const token = parseBearer(request);
    if (!isValidUuidV4(deviceId) || !token) return null;
    const record = await store.getDevice(deviceId);
    if (!record) return null;
    if (!timingSafeEqualHex(await sha256Hex(token), record.tokenHash)) return null;
    return { deviceId, record };
  }

  return async function handler(request) {
    try {
      const url = new URL(request.url);
      const pathname = url.pathname;
      const method = request.method.toUpperCase();
      const base = publicBaseUrl.replace(/\/$/, "");

      if (method === "GET" && pathname === "/health") return json(200, { ok: true });

      if (method === "POST" && pathname === "/v1/devices/register") {
        const ip = request.headers.get("cf-connecting-ip") || "?";
        if (await store.rateLimited(`register:${ip}`, 20, nowMs())) return json(429, { error: "Too many requests" });
        let body; try { body = JSON.parse(await readRawBody(request)); }
        catch (e) { if (e.status) throw e; return json(400, { error: "Invalid JSON" }); }
        const err = validateDeviceRegistration(body);
        if (err) return json(400, { error: err });
        const existing = await store.getDevice(body.deviceId);
        const tokenHash = await sha256Hex(body.deviceToken);
        if (existing) {
          if (!timingSafeEqualHex(tokenHash, existing.tokenHash))
            return json(409, { error: "Device already registered" });
          return json(200, { registered: true });
        }
        await store.saveDevice(body.deviceId, { tokenHash, stripeAccountId: null, stripeAccountLabel: "", createdMs: nowMs() });
        return json(201, { registered: true });
      }

      if (method === "POST" && pathname === "/v1/connect/start") {
        const auth = await authenticate(request);
        if (!auth) return json(401, { error: "Unauthorized" });
        const { state } = await signOAuthState({ deviceId: auth.deviceId }, oauthStateSecret, 10 * 60 * 1000, nowMs());
        const authorizeUrl = stripe.buildAuthorizeUrl({ state, redirectUri: `${base}/v1/connect/callback` });
        return json(200, { authorizeUrl });
      }

      if (method === "GET" && pathname === "/v1/connect/callback") {
        if (url.searchParams.get("error")) return redirect("hammerbill://connect/return?status=cancelled");
        const verified = await verifyOAuthState(url.searchParams.get("state"), oauthStateSecret, nowMs());
        if (!verified.ok) return redirect(`hammerbill://connect/return?status=error&reason=${encodeURIComponent(verified.reason)}`);
        const { deviceId, nonce, exp } = verified.payload;
        if (!(await store.consumeOAuthNonce(nonce, exp, nowMs())))
          return redirect("hammerbill://connect/return?status=error&reason=state_replayed");
        const code = url.searchParams.get("code");
        if (!code || code.length > 256) return redirect("hammerbill://connect/return?status=error&reason=missing_code");
        const device = await store.getDevice(deviceId);
        if (!device) return redirect("hammerbill://connect/return?status=error&reason=unknown_device");
        const exchanged = await stripe.exchangeOAuthCode(code);
        if (!exchanged?.stripeAccountId) return redirect("hammerbill://connect/return?status=error&reason=oauth_failed");
        await store.saveDevice(deviceId, { ...device, stripeAccountId: exchanged.stripeAccountId,
          stripeAccountLabel: exchanged.accountLabel || exchanged.stripeAccountId });
        return redirect("hammerbill://connect/return?status=ok");
      }

      if (method === "GET" && pathname === "/v1/connect/status") {
        const auth = await authenticate(request);
        if (!auth) return json(401, { error: "Unauthorized" });
        return json(200, { connected: Boolean(auth.record.stripeAccountId), accountLabel: auth.record.stripeAccountLabel || "" });
      }

      if (method === "DELETE" && pathname === "/v1/connect") {
        const auth = await authenticate(request);
        if (!auth) return json(401, { error: "Unauthorized" });
        await store.saveDevice(auth.deviceId, { ...auth.record, stripeAccountId: null, stripeAccountLabel: "" });
        return json(200, { connected: false });
      }

      if (method === "POST" && pathname === "/v1/payment-links") {
        const auth = await authenticate(request);
        if (!auth) return json(401, { error: "Unauthorized" });
        if (await store.rateLimited(`links:${auth.deviceId}`, 60, nowMs())) return json(429, { error: "Too many requests" });
        if (!auth.record.stripeAccountId) return json(400, { error: "Stripe account not connected" });
        let body; try { body = JSON.parse(await readRawBody(request)); }
        catch (e) { if (e.status) throw e; return json(400, { error: "Invalid JSON" }); }
        const err = validateCreateLinkPayload(body);
        if (err) return json(400, { error: err });
        const currency = body.currency.trim().toUpperCase();
        const idempotencyKey = typeof body.idempotencyKey === "string" && body.idempotencyKey.length <= 128
          ? body.idempotencyKey : `${auth.deviceId}:${body.docSyncId}:${body.amountCents}:${currency}`;
        const session = await stripe.createCheckoutSession({
          stripeAccountId: auth.record.stripeAccountId, docSyncId: body.docSyncId,
          docNumber: body.docNumber.trim(), currency, amountCents: body.amountCents,
          description: body.description?.trim() || `Invoice ${body.docNumber.trim()}`,
          deviceId: auth.deviceId,
          successUrl: `${base}/paid?inv=${encodeURIComponent(body.docNumber.trim())}`,
          cancelUrl: `${base}/cancelled`, idempotencyKey,
        });
        if (!validatePaymentUrl(session.paymentUrl, allowedPaymentHosts))
          return json(502, { error: "Upstream returned disallowed payment URL" });
        return json(200, { sessionId: session.sessionId, paymentUrl: session.paymentUrl, amountCents: body.amountCents, currency });
      }

      if (method === "POST" && pathname === "/v1/webhooks/stripe") {
        const raw = await readRawBody(request, 256 * 1024);
        const check = await verifyStripeSignature(raw, request.headers.get("stripe-signature"),
          stripeWebhookSecret, Math.floor(nowMs() / 1000));
        if (!check.ok) return json(check.status, { error: check.reason });
        let event; try { event = JSON.parse(raw); } catch { return json(400, { error: "Invalid JSON" }); }
        if (!event?.id || !event?.type) return json(400, { error: "Malformed Stripe event" });
        if (await store.hasProcessedWebhook(event.id)) return json(200, { received: true, duplicate: true });

        const obj = event.data?.object || {};
        let meta = obj.metadata || {};
        if (!meta.hb_device_id && typeof obj.payment_intent === "string" &&
            typeof stripe.getPaymentIntentMetadata === "function") {
          try { meta = (await stripe.getPaymentIntentMetadata(obj.payment_intent, event.account || undefined)) || meta; }
          catch { /* fall through to ignored */ }
        }
        const deviceId = meta.hb_device_id, docSyncId = meta.hb_doc_sync_id;
        if (!isValidUuidV4(deviceId) || !isValidUuidV4(docSyncId) || !(await store.getDevice(deviceId))) {
          await store.markWebhookProcessed(event.id, nowMs());
          return json(200, { received: true, ignored: true });
        }
        const createdSec = typeof event.created === "number" ? event.created : Math.floor(nowMs() / 1000);
        const epochDay = Math.floor(createdSec / 86400);
        const baseEvent = { eventId: event.id, docSyncId, docNumber: String(meta.hb_doc_number || ""),
          occurredEpochDay: epochDay, createdMs: nowMs(), acked: false };

        if ((event.type === "checkout.session.completed" && obj.payment_status === "paid") ||
            event.type === "checkout.session.async_payment_succeeded") {
          const amountCents = Number(obj.amount_total), currency = String(obj.currency || "").toUpperCase();
          if (Number.isSafeInteger(amountCents) && amountCents > 0 && currency.length === 3)
            await store.appendDeviceEvent(deviceId, { ...baseEvent, type: "payment_succeeded",
              amountCents, currency, providerRef: String(obj.payment_intent || obj.id || event.id) });
        } else if (event.type === "charge.refunded") {
          const amountRefunded = Number(obj.amount_refunded), currency = String(obj.currency || "").toUpperCase();
          if (Number.isSafeInteger(amountRefunded) && amountRefunded > 0 && currency.length === 3)
            await store.appendDeviceEvent(deviceId, { ...baseEvent, type: "payment_refunded",
              amountCents: amountRefunded, currency, providerRef: String(obj.payment_intent || obj.id || event.id) });
        } else if (event.type === "checkout.session.async_payment_failed" || event.type === "checkout.session.expired") {
          await store.appendDeviceEvent(deviceId, { ...baseEvent, type: "session_expired", amountCents: 0,
            currency: String(meta.hb_currency || "USD").toUpperCase(), providerRef: String(obj.id || event.id) });
        }
        await store.markWebhookProcessed(event.id, nowMs());
        return json(200, { received: true });
      }

      if (method === "GET" && pathname === "/v1/sync/events") {
        const auth = await authenticate(request);
        if (!auth) return json(401, { error: "Unauthorized" });
        return json(200, { events: await store.getUnackedEvents(auth.deviceId) });
      }

      if (method === "POST" && pathname === "/v1/sync/ack") {
        const auth = await authenticate(request);
        if (!auth) return json(401, { error: "Unauthorized" });
        let body; try { body = JSON.parse(await readRawBody(request)); }
        catch (e) { if (e.status) throw e; return json(400, { error: "Invalid JSON" }); }
        if (!Array.isArray(body?.eventIds) || body.eventIds.some((x) => typeof x !== "string"))
          return json(400, { error: "Invalid eventIds" });
        await store.ackEvents(auth.deviceId, body.eventIds);
        return json(200, { acked: body.eventIds.length });
      }

      if (method === "GET" && (pathname === "/paid" || pathname === "/cancelled")) {
        const msg = pathname === "/paid" ? "Payment received. You may close this page."
                                         : "Payment cancelled. You may close this page.";
        return new Response(`<html><body><h2>${msg}</h2></body></html>`,
          { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
      }

      return json(404, { error: "Not found" });
    } catch (err) {
      const status = err?.status || 500;
      return json(status, { error: status === 413 ? "Payload too large" : "Internal error" });
    }
  };
}

export default {
  async fetch(request, env) {
    const missing = ["STRIPE_SECRET_KEY", "STRIPE_CLIENT_ID", "STRIPE_WEBHOOK_SECRET", "OAUTH_STATE_SECRET"]
      .filter((k) => !env[k]);
    if (missing.length) return json(500, { error: "Relay not configured" });
    const handler = createHandler({
      store: new D1Store(env.DB),
      stripe: createStripeClient({ stripeSecretKey: env.STRIPE_SECRET_KEY, stripeClientId: env.STRIPE_CLIENT_ID }),
      oauthStateSecret: env.OAUTH_STATE_SECRET,
      stripeWebhookSecret: env.STRIPE_WEBHOOK_SECRET,
      publicBaseUrl: env.PUBLIC_BASE_URL || new URL(request.url).origin,
    });
    return handler(request);
  },
  async scheduled(_event, env) {
    await new D1Store(env.DB).prune();
  },
};
