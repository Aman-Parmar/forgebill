// WebCrypto port of relay/src/security.mjs — same rules, async digests.
export const DEFAULT_ALLOWED_PAYMENT_HOSTS = new Set(["checkout.stripe.com", "buy.stripe.com"]);
export const SUPPORTED_CURRENCIES = new Set(["USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR"]);
const UUID_V4_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const enc = new TextEncoder();

function hex(bytes) { return [...new Uint8Array(bytes)].map((b) => b.toString(16).padStart(2, "0")).join(""); }
function b64url(bytes) {
  let s = ""; for (const b of new Uint8Array(bytes)) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}
function b64urlDecode(str) {
  const s = str.replace(/-/g, "+").replace(/_/g, "/");
  return atob(s + "=".repeat((4 - (s.length % 4)) % 4));
}

export async function sha256Hex(value) {
  return hex(await crypto.subtle.digest("SHA-256", enc.encode(value)));
}
async function hmac(secret, data) {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return crypto.subtle.sign("HMAC", key, enc.encode(data));
}

export function timingSafeEqualHex(aHex, bHex) {
  if (typeof aHex !== "string" || typeof bHex !== "string") return false;
  if (!aHex.length || aHex.length !== bHex.length) return false;
  if (!/^[0-9a-f]+$/i.test(aHex) || !/^[0-9a-f]+$/i.test(bHex)) return false;
  let diff = 0;
  const a = aHex.toLowerCase(), b = bHex.toLowerCase();
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
function timingSafeEqualStr(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

export async function verifyStripeSignature(rawBody, sigHeader, webhookSecret, nowSec = Math.floor(Date.now() / 1000), toleranceSec = 300) {
  if (!webhookSecret || typeof sigHeader !== "string" || typeof rawBody !== "string")
    return { ok: false, reason: "missing_signature_or_secret", status: 401 };
  let timestamp = null; const v1Sigs = [];
  for (const part of sigHeader.split(",").map((s) => s.trim()).filter(Boolean)) {
    const eq = part.indexOf("="); if (eq <= 0) continue;
    const k = part.slice(0, eq), v = part.slice(eq + 1);
    if (k === "t" && /^\d+$/.test(v)) timestamp = Number(v);
    else if (k === "v1" && /^[0-9a-f]{64}$/i.test(v)) v1Sigs.push(v);
  }
  if (timestamp === null || !Number.isSafeInteger(timestamp) || !v1Sigs.length)
    return { ok: false, reason: "malformed_signature", status: 401 };
  if (Math.abs(nowSec - timestamp) > toleranceSec)
    return { ok: false, reason: "timestamp_out_of_window", status: 400 };
  const expected = hex(await hmac(webhookSecret, `${timestamp}.${rawBody}`));
  if (!v1Sigs.some((sig) => timingSafeEqualHex(sig, expected)))
    return { ok: false, reason: "signature_mismatch", status: 401 };
  return { ok: true, timestamp };
}

export async function signOAuthState(payload, secret, ttlMs = 10 * 60 * 1000, nowMs = Date.now()) {
  if (!secret) throw new Error("OAuth state secret is required");
  const nonce = payload.nonce || hex(crypto.getRandomValues(new Uint8Array(16)));
  const full = { deviceId: payload.deviceId, nonce, exp: nowMs + ttlMs };
  const encoded = b64url(enc.encode(JSON.stringify(full)));
  const sig = b64url(await hmac(secret, encoded));
  return { state: `${encoded}.${sig}`, nonce, exp: full.exp };
}

export async function verifyOAuthState(stateToken, secret, nowMs = Date.now()) {
  if (typeof stateToken !== "string" || !secret) return { ok: false, reason: "missing_state" };
  const dot = stateToken.indexOf(".");
  if (dot <= 0 || dot === stateToken.length - 1) return { ok: false, reason: "malformed_state" };
  const encoded = stateToken.slice(0, dot), sig = stateToken.slice(dot + 1);
  const expectedSig = b64url(await hmac(secret, encoded));
  if (!timingSafeEqualStr(sig, expectedSig)) return { ok: false, reason: "invalid_state_signature" };
  try {
    const parsed = JSON.parse(b64urlDecode(encoded));
    if (!parsed || !UUID_V4_RE.test(parsed.deviceId || "") || typeof parsed.nonce !== "string" ||
        parsed.nonce.length < 16 || typeof parsed.exp !== "number")
      return { ok: false, reason: "invalid_state_payload" };
    if (nowMs > parsed.exp) return { ok: false, reason: "state_expired" };
    return { ok: true, payload: parsed };
  } catch { return { ok: false, reason: "corrupt_state" }; }
}

export function validateDeviceRegistration(body) {
  if (!body || typeof body !== "object") return "Invalid JSON body";
  if (!UUID_V4_RE.test(body.deviceId || "")) return "Invalid deviceId";
  if (typeof body.deviceToken !== "string" || body.deviceToken.length < 32 ||
      body.deviceToken.length > 256 || /[\s\x00-\x1f]/.test(body.deviceToken)) return "Invalid deviceToken";
  return null;
}

export function validateCreateLinkPayload(body) {
  if (!body || typeof body !== "object") return "Invalid JSON body";
  if (!UUID_V4_RE.test(body.docSyncId || "")) return "Invalid docSyncId";
  if (typeof body.docNumber !== "string" || !body.docNumber.trim().length ||
      body.docNumber.length > 64 || /[\r\n\x00-\x1f]/.test(body.docNumber)) return "Invalid docNumber";
  const currency = typeof body.currency === "string" ? body.currency.trim().toUpperCase() : "";
  if (!SUPPORTED_CURRENCIES.has(currency)) return "Unsupported currency";
  if (typeof body.amountCents !== "number" || !Number.isSafeInteger(body.amountCents) ||
      body.amountCents <= 0 || body.amountCents > 100_000_000_000) return "Invalid amountCents";
  if (body.description !== undefined && (typeof body.description !== "string" ||
      body.description.length > 200 || /[\x00-\x1f]/.test(body.description))) return "Invalid description";
  return null;
}

export function validatePaymentUrl(urlString, allowedHosts = DEFAULT_ALLOWED_PAYMENT_HOSTS) {
  if (typeof urlString !== "string" || !urlString.length || urlString.length > 2048) return false;
  if (/[\s\x00-\x1f]/.test(urlString)) return false;
  try {
    const u = new URL(urlString);
    return u.protocol === "https:" && !u.username && !u.password && allowedHosts.has(u.hostname.toLowerCase());
  } catch { return false; }
}

export function isValidUuidV4(value) { return typeof value === "string" && UUID_V4_RE.test(value); }
