# HammerBill relay — Cloudflare Worker (primary)

Stripe Connect payment-link relay for HammerBill Pro. Same API as the Node
relay in `../relay/` (kept as reference/legacy; this Worker is the one to
deploy). The app only needs the relay base URL
(default `https://relay.forgebill.singhsec.com`).

Why Cloudflare: no server to patch or secure — Cloudflare terminates TLS,
runs the Worker in an isolate, and hosts state in D1. Stripe holds all card
data and funds; the relay stores only an anonymous device ID, a hashed
device token, the connected Stripe account ID, and payment-status events
until the app collects them. No client names, emails, or line items.

## Routes
`GET /health` · `POST /v1/devices/register` · `POST /v1/connect/start` ·
`GET /v1/connect/callback` · `GET /v1/connect/status` · `DELETE /v1/connect` ·
`POST /v1/payment-links` · `POST /v1/webhooks/stripe` ·
`GET /v1/sync/events` · `POST /v1/sync/ack` · `GET /paid` · `GET /cancelled`

Security: HMAC webhook verification (WebCrypto, 5-min replay window),
single-use OAuth state nonces, device-token hashes only, D1 rate-limit
counters (register 20/min/IP, links 60/min/device), webhook idempotency,
30-day pruning via cron. Secrets via `wrangler secret` only.

## Deploy (summary)
1. `wrangler d1 create hammerbill-relay` → put the ID in `wrangler.toml`
2. `wrangler d1 migrations apply hammerbill-relay --remote`
3. `wrangler secret put` × 4 (see `wrangler.toml` header)
4. `wrangler deploy`
5. Stripe Connect redirect + webhook point at the deployed base URL
   (`/v1/connect/callback`, `/v1/webhooks/stripe`)
6. Custom domain `relay.forgebill.singhsec.com` (uncomment route in
   `wrangler.toml` once the zone is on Cloudflare)

Tests: `npm test` (node:test, real schema/SQL via node:sqlite shim).
