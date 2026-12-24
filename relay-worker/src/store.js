// D1-backed store. Same semantics as relay/src/store.mjs (Node file store):
// no PII, token hashes only, webhook idempotency, 30-day pruning.
const RETENTION_MS = 30 * 24 * 60 * 60 * 1000;

export class D1Store {
  constructor(db) { this.db = db; }

  async getDevice(deviceId) {
    const r = await this.db.prepare(
      "SELECT device_id, token_hash, stripe_account_id, stripe_account_label, created_ms FROM devices WHERE device_id = ?"
    ).bind(deviceId).first();
    if (!r) return null;
    return { tokenHash: r.token_hash, stripeAccountId: r.stripe_account_id,
             stripeAccountLabel: r.stripe_account_label, createdMs: r.created_ms };
  }

  async saveDevice(deviceId, record) {
    await this.db.prepare(
      `INSERT INTO devices (device_id, token_hash, stripe_account_id, stripe_account_label, created_ms)
       VALUES (?, ?, ?, ?, ?)
       ON CONFLICT(device_id) DO UPDATE SET token_hash = excluded.token_hash,
         stripe_account_id = excluded.stripe_account_id,
         stripe_account_label = excluded.stripe_account_label`
    ).bind(deviceId, record.tokenHash, record.stripeAccountId ?? null,
           record.stripeAccountLabel || "", record.createdMs).run();
  }

  async consumeOAuthNonce(nonce, expMs, nowMs = Date.now()) {
    await this.db.prepare("DELETE FROM oauth_nonces WHERE exp_ms < ?").bind(nowMs).run();
    const r = await this.db.prepare(
      "INSERT OR IGNORE INTO oauth_nonces (nonce, exp_ms) VALUES (?, ?)"
    ).bind(nonce, expMs).run();
    return r.meta.changes === 1;
  }

  async hasProcessedWebhook(id) {
    const r = await this.db.prepare("SELECT stripe_event_id FROM webhook_events WHERE stripe_event_id = ?")
      .bind(id).first();
    return Boolean(r);
  }

  async markWebhookProcessed(id, nowMs = Date.now()) {
    await this.db.prepare("INSERT OR IGNORE INTO webhook_events (stripe_event_id, processed_ms) VALUES (?, ?)")
      .bind(id, nowMs).run();
  }

  async appendDeviceEvent(deviceId, e) {
    await this.db.prepare(
      `INSERT OR IGNORE INTO device_events
       (event_id, device_id, type, doc_sync_id, doc_number, amount_cents, currency,
        provider_ref, occurred_epoch_day, created_ms, acked)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    ).bind(e.eventId, deviceId, e.type, e.docSyncId, e.docNumber || "", e.amountCents,
           e.currency, e.providerRef, e.occurredEpochDay, e.createdMs, e.acked ? 1 : 0).run();
  }

  async getUnackedEvents(deviceId) {
    const { results } = await this.db.prepare(
      `SELECT event_id, type, doc_sync_id, doc_number, amount_cents, currency, provider_ref,
              occurred_epoch_day, created_ms FROM device_events
       WHERE device_id = ? AND acked = 0 ORDER BY created_ms`
    ).bind(deviceId).all();
    return results.map((r) => ({
      eventId: r.event_id, type: r.type, docSyncId: r.doc_sync_id, docNumber: r.doc_number,
      amountCents: r.amount_cents, currency: r.currency, providerRef: r.provider_ref,
      occurredEpochDay: r.occurred_epoch_day, createdMs: r.created_ms, acked: false,
    }));
  }

  async ackEvents(deviceId, eventIds) {
    if (!eventIds.length) return;
    const ph = eventIds.map(() => "?").join(",");
    await this.db.prepare(
      `UPDATE device_events SET acked = 1 WHERE device_id = ? AND event_id IN (${ph})`
    ).bind(deviceId, ...eventIds).run();
  }

  /** Fixed-window counter; returns true when over limit. */
  async rateLimited(key, limit, nowMs = Date.now(), windowMs = 60_000) {
    const windowStart = Math.floor(nowMs / windowMs) * windowMs;
    const r = await this.db.prepare(
      `INSERT INTO rate_limits (key, window_start_ms, count) VALUES (?, ?, 1)
       ON CONFLICT(key, window_start_ms) DO UPDATE SET count = count + 1
       RETURNING count`
    ).bind(key, windowStart).first();
    return r.count > limit;
  }

  async prune(nowMs = Date.now()) {
    const cutoff = nowMs - RETENTION_MS;
    await this.db.batch([
      this.db.prepare("DELETE FROM webhook_events WHERE processed_ms < ?").bind(cutoff),
      this.db.prepare("DELETE FROM device_events WHERE acked = 1 AND created_ms < ?").bind(cutoff),
      this.db.prepare("DELETE FROM oauth_nonces WHERE exp_ms < ?").bind(nowMs),
      this.db.prepare("DELETE FROM rate_limits WHERE window_start_ms < ?").bind(nowMs - 10 * 60_000),
    ]);
  }
}
