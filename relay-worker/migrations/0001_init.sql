-- HammerBill relay (Cloudflare D1). No PII, no raw device tokens (SHA-256 hashes only).
CREATE TABLE IF NOT EXISTS devices (
  device_id TEXT PRIMARY KEY,
  token_hash TEXT NOT NULL,
  stripe_account_id TEXT,
  stripe_account_label TEXT NOT NULL DEFAULT '',
  created_ms INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS oauth_nonces (
  nonce TEXT PRIMARY KEY,
  exp_ms INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS webhook_events (
  stripe_event_id TEXT PRIMARY KEY,
  processed_ms INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS device_events (
  event_id TEXT PRIMARY KEY,
  device_id TEXT NOT NULL,
  type TEXT NOT NULL,
  doc_sync_id TEXT NOT NULL,
  doc_number TEXT NOT NULL DEFAULT '',
  amount_cents INTEGER NOT NULL,
  currency TEXT NOT NULL,
  provider_ref TEXT NOT NULL,
  occurred_epoch_day INTEGER NOT NULL,
  created_ms INTEGER NOT NULL,
  acked INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_device_events_unacked ON device_events(device_id, acked, created_ms);
CREATE TABLE IF NOT EXISTS rate_limits (
  key TEXT NOT NULL,
  window_start_ms INTEGER NOT NULL,
  count INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (key, window_start_ms)
);
