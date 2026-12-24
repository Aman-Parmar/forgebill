import {
  DEFAULT_ALLOWED_PAYMENT_HOSTS,
  isValidUuidV4,
  sha256Hex,
  signOAuthState,
  timingSafeEqualHex,
  validateCreateLinkPayload,
  validateDeviceRegistration,
  validatePaymentUrl,
  verifyOAuthState,
  verifyStripeSignature,
} from "./security.mjs";

const MAX_BODY_BYTES = 64 * 1024;

function jsonResponse(res, status, data) {
  const payload = JSON.stringify(data);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
  });
  res.end(payload);
}

function redirectResponse(res, location) {
  res.writeHead(302, {
    Location: location,
    "Cache-Control": "no-store",
  });
  res.end();
}

async function readRawBody(req, maxBytes = MAX_BODY_BYTES) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > maxBytes) {
      const err = new Error("Payload too large");
      err.status = 413;
      throw err;
    }
    chunks.push(chunk);
  }
  return Buffer.concat(chunks).toString("utf8");
}

function parseBearer(req) {
  const auth = req.headers.authorization || "";
  if (!auth.startsWith("Bearer ")) return null;
  const token = auth.slice(7).trim();
  return token.length >= 32 ? token : null;
}

function epochDayFromUnix(unixSeconds) {
  return Math.floor(unixSeconds / 86400);
}

export function createRelayHandler({
  store,
  stripe,
  oauthStateSecret,
  stripeWebhookSecret,
  publicBaseUrl = "https://relay.hammerbill.example",
  allowedPaymentHosts = DEFAULT_ALLOWED_PAYMENT_HOSTS,
  nowMs = () => Date.now(),
}) {
  const rateBuckets = new Map();
  function rateLimited(key, limit, windowMs = 60_000) {
    const now = nowMs();
    const bucket = (rateBuckets.get(key) || []).filter((t) => now - t < windowMs);
    if (bucket.length >= limit) { rateBuckets.set(key, bucket); return true; }
    bucket.push(now); rateBuckets.set(key, bucket); return false;
  }

  function authenticate(req) {
    const deviceId = req.headers["x-device-id"];
    const token = parseBearer(req);
    if (!isValidUuidV4(deviceId) || !token) return null;
    const record = store.getDevice(deviceId);
    if (!record) return null;
    if (!timingSafeEqualHex(sha256Hex(token), record.tokenHash)) return null;
    return { deviceId, record };
  }

  return async function handler(req, res) {
    try {
      const url = new URL(req.url || "/", publicBaseUrl);
      const pathname = url.pathname;
      const method = (req.method || "GET").toUpperCase();

      if (method === "GET" && pathname === "/health") {
        return jsonResponse(res, 200, { ok: true });
      }

      if (method === "POST" && pathname === "/v1/devices/register") {
        if (rateLimited(`register:${req.socket?.remoteAddress || "?"}`, 20)) {
          return jsonResponse(res, 429, { error: "Too many requests" });
        }
        const raw = await readRawBody(req);
        let body;
        try { body = JSON.parse(raw); } catch { return jsonResponse(res, 400, { error: "Invalid JSON" }); }
        const err = validateDeviceRegistration(body);
        if (err) return jsonResponse(res, 400, { error: err });

        const existing = store.getDevice(body.deviceId);
        const tokenHash = sha256Hex(body.deviceToken);
        if (existing) {
          // Never let an attacker overwrite an already-registered deviceId with a new token.
          if (!timingSafeEqualHex(tokenHash, existing.tokenHash)) {
            return jsonResponse(res, 409, { error: "Device already registered" });
          }
          return jsonResponse(res, 200, { registered: true });
        }
        store.saveDevice(body.deviceId, {
          tokenHash,
          stripeAccountId: null,
          stripeAccountLabel: "",
          createdMs: nowMs(),
        });
        return jsonResponse(res, 201, { registered: true });
      }

      if (method === "POST" && pathname === "/v1/connect/start") {
        const auth = authenticate(req);
        if (!auth) return jsonResponse(res, 401, { error: "Unauthorized" });
        const { state } = signOAuthState(
          { deviceId: auth.deviceId },
          oauthStateSecret,
          10 * 60 * 1000,
          nowMs(),
        );
        const redirectUri = `${publicBaseUrl.replace(/\/$/, "")}/v1/connect/callback`;
        const authorizeUrl = stripe.buildAuthorizeUrl({ state, redirectUri });
        return jsonResponse(res, 200, { authorizeUrl });
      }

      if (method === "GET" && pathname === "/v1/connect/callback") {
        const errorParam = url.searchParams.get("error");
        if (errorParam) {
          return redirectResponse(res, "hammerbill://connect/return?status=cancelled");
        }
        const stateToken = url.searchParams.get("state");
        const code = url.searchParams.get("code");
        const verified = verifyOAuthState(stateToken, oauthStateSecret, nowMs());
        if (!verified.ok) {
          return redirectResponse(
            res,
            `hammerbill://connect/return?status=error&reason=${encodeURIComponent(verified.reason)}`,
          );
        }
        const { deviceId, nonce, exp } = verified.payload;
        if (!store.consumeOAuthNonce(nonce, exp, nowMs())) {
          return redirectResponse(res, "hammerbill://connect/return?status=error&reason=state_replayed");
        }
        if (!code || code.length > 256) {
          return redirectResponse(res, "hammerbill://connect/return?status=error&reason=missing_code");
        }
        const device = store.getDevice(deviceId);
        if (!device) {
          return redirectResponse(res, "hammerbill://connect/return?status=error&reason=unknown_device");
        }
        const exchanged = await stripe.exchangeOAuthCode(code);
        if (!exchanged?.stripeAccountId) {
          return redirectResponse(res, "hammerbill://connect/return?status=error&reason=oauth_failed");
        }
        store.saveDevice(deviceId, {
          ...device,
          stripeAccountId: exchanged.stripeAccountId,
          stripeAccountLabel: exchanged.accountLabel || exchanged.stripeAccountId,
        });
        return redirectResponse(res, "hammerbill://connect/return?status=ok");
      }

      if (method === "GET" && pathname === "/v1/connect/status") {
        const auth = authenticate(req);
        if (!auth) return jsonResponse(res, 401, { error: "Unauthorized" });
        return jsonResponse(res, 200, {
          connected: Boolean(auth.record.stripeAccountId),
          accountLabel: auth.record.stripeAccountLabel || "",
        });
      }

      if (method === "DELETE" && pathname === "/v1/connect") {
        const auth = authenticate(req);
        if (!auth) return jsonResponse(res, 401, { error: "Unauthorized" });
        store.saveDevice(auth.deviceId, {
          ...auth.record,
          stripeAccountId: null,
          stripeAccountLabel: "",
        });
        return jsonResponse(res, 200, { connected: false });
      }

      if (method === "POST" && pathname === "/v1/payment-links") {
        const auth = authenticate(req);
        if (!auth) return jsonResponse(res, 401, { error: "Unauthorized" });
        if (rateLimited(`links:${auth.deviceId}`, 60)) {
          return jsonResponse(res, 429, { error: "Too many requests" });
        }
        if (!auth.record.stripeAccountId) {
          return jsonResponse(res, 400, { error: "Stripe account not connected" });
        }
        const raw = await readRawBody(req);
        let body;
        try { body = JSON.parse(raw); } catch { return jsonResponse(res, 400, { error: "Invalid JSON" }); }
        const err = validateCreateLinkPayload(body);
        if (err) return jsonResponse(res, 400, { error: err });

        const currency = body.currency.trim().toUpperCase();
        const idempotencyKey =
          typeof body.idempotencyKey === "string" && body.idempotencyKey.length <= 128
            ? body.idempotencyKey
            : `${auth.deviceId}:${body.docSyncId}:${body.amountCents}:${currency}`;
        const session = await stripe.createCheckoutSession({
          stripeAccountId: auth.record.stripeAccountId,
          docSyncId: body.docSyncId,
          docNumber: body.docNumber.trim(),
          currency,
          amountCents: body.amountCents,
          description: body.description?.trim() || `Invoice ${body.docNumber.trim()}`,
          deviceId: auth.deviceId,
          successUrl: `${publicBaseUrl.replace(/\/$/, "")}/paid?inv=${encodeURIComponent(body.docNumber.trim())}`,
          cancelUrl: `${publicBaseUrl.replace(/\/$/, "")}/cancelled`,
          idempotencyKey,
        });
        if (!validatePaymentUrl(session.paymentUrl, allowedPaymentHosts)) {
          return jsonResponse(res, 502, { error: "Upstream returned disallowed payment URL" });
        }
        return jsonResponse(res, 200, {
          sessionId: session.sessionId,
          paymentUrl: session.paymentUrl,
          amountCents: body.amountCents,
          currency,
        });
      }

      if (method === "POST" && pathname === "/v1/webhooks/stripe") {
        const raw = await readRawBody(req, 256 * 1024);
        const sig = req.headers["stripe-signature"];
        const check = verifyStripeSignature(
          raw,
          sig,
          stripeWebhookSecret,
          Math.floor(nowMs() / 1000),
        );
        if (!check.ok) {
          return jsonResponse(res, check.status, { error: check.reason });
        }
        let event;
        try { event = JSON.parse(raw); } catch { return jsonResponse(res, 400, { error: "Invalid JSON" }); }
        if (!event?.id || !event?.type) {
          return jsonResponse(res, 400, { error: "Malformed Stripe event" });
        }
        if (store.hasProcessedWebhook(event.id)) {
          return jsonResponse(res, 200, { received: true, duplicate: true });
        }

        const obj = event.data?.object || {};
        let meta = obj.metadata || {};
        // charge.refunded: metadata lives on the PaymentIntent, not the Charge.
        if (!meta.hb_device_id && typeof obj.payment_intent === "string" &&
            typeof stripe.getPaymentIntentMetadata === "function") {
          const acct = event.account || undefined;
          try { meta = (await stripe.getPaymentIntentMetadata(obj.payment_intent, acct)) || meta; }
          catch { /* fall through to ignored */ }
        }
        const deviceId = meta.hb_device_id;
        const docSyncId = meta.hb_doc_sync_id;
        if (!isValidUuidV4(deviceId) || !isValidUuidV4(docSyncId) || !store.getDevice(deviceId)) {
          store.markWebhookProcessed(event.id, nowMs());
          return jsonResponse(res, 200, { received: true, ignored: true });
        }

        const createdSec = typeof event.created === "number" ? event.created : Math.floor(nowMs() / 1000);
        if ((event.type === "checkout.session.completed" && obj.payment_status === "paid") ||
            event.type === "checkout.session.async_payment_succeeded") {
          const amountCents = Number(obj.amount_total);
          const currency = String(obj.currency || "").toUpperCase();
          if (Number.isSafeInteger(amountCents) && amountCents > 0 && currency.length === 3) {
            store.appendDeviceEvent(deviceId, {
              eventId: event.id,
              type: "payment_succeeded",
              docSyncId,
              docNumber: String(meta.hb_doc_number || ""),
              amountCents,
              currency,
              providerRef: String(obj.payment_intent || obj.id || event.id),
              occurredEpochDay: epochDayFromUnix(createdSec),
              createdMs: nowMs(),
              acked: false,
            });
          }
        } else if (event.type === "charge.refunded") {
          const amountRefunded = Number(obj.amount_refunded);
          const currency = String(obj.currency || "").toUpperCase();
          if (Number.isSafeInteger(amountRefunded) && amountRefunded > 0 && currency.length === 3) {
            store.appendDeviceEvent(deviceId, {
              eventId: event.id,
              type: "payment_refunded",
              docSyncId,
              docNumber: String(meta.hb_doc_number || ""),
              amountCents: amountRefunded,
              currency,
              providerRef: String(obj.payment_intent || obj.id || event.id),
              occurredEpochDay: epochDayFromUnix(createdSec),
              createdMs: nowMs(),
              acked: false,
            });
          }
        } else if (event.type === "checkout.session.async_payment_failed") {
          store.appendDeviceEvent(deviceId, {
            eventId: event.id, type: "session_expired", docSyncId,
            docNumber: String(meta.hb_doc_number || ""), amountCents: 0,
            currency: String(meta.hb_currency || "USD").toUpperCase(),
            providerRef: String(obj.id || event.id),
            occurredEpochDay: epochDayFromUnix(createdSec), createdMs: nowMs(), acked: false,
          });
        } else if (event.type === "checkout.session.expired") {
          store.appendDeviceEvent(deviceId, {
            eventId: event.id,
            type: "session_expired",
            docSyncId,
            docNumber: String(meta.hb_doc_number || ""),
            amountCents: 0,
            currency: String(meta.hb_currency || "USD").toUpperCase(),
            providerRef: String(obj.id || event.id),
            occurredEpochDay: epochDayFromUnix(createdSec),
            createdMs: nowMs(),
            acked: false,
          });
        }

        store.markWebhookProcessed(event.id, nowMs());
        return jsonResponse(res, 200, { received: true });
      }

      if (method === "GET" && pathname === "/v1/sync/events") {
        const auth = authenticate(req);
        if (!auth) return jsonResponse(res, 401, { error: "Unauthorized" });
        return jsonResponse(res, 200, { events: store.getUnackedEvents(auth.deviceId) });
      }

      if (method === "POST" && pathname === "/v1/sync/ack") {
        const auth = authenticate(req);
        if (!auth) return jsonResponse(res, 401, { error: "Unauthorized" });
        const raw = await readRawBody(req);
        let body;
        try { body = JSON.parse(raw); } catch { return jsonResponse(res, 400, { error: "Invalid JSON" }); }
        if (!Array.isArray(body?.eventIds) || body.eventIds.some((x) => typeof x !== "string")) {
          return jsonResponse(res, 400, { error: "Invalid eventIds" });
        }
        store.ackEvents(auth.deviceId, body.eventIds);
        return jsonResponse(res, 200, { acked: body.eventIds.length });
      }

      if (method === "GET" && (pathname === "/paid" || pathname === "/cancelled")) {
        res.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
        res.end(
          pathname === "/paid"
            ? "<html><body><h2>Payment received. You may close this page.</h2></body></html>"
            : "<html><body><h2>Payment cancelled. You may close this page.</h2></body></html>",
        );
        return;
      }

      return jsonResponse(res, 404, { error: "Not found" });
    } catch (err) {
      const status = err?.status || 500;
      return jsonResponse(res, status, { error: status === 413 ? "Payload too large" : "Internal error" });
    }
  };
}
