import fs from "node:fs";
import path from "node:path";

/**
 * Minimal persistence store for the thin relay.
 * Stores NO user PII and NO raw device bearer tokens (only SHA-256 token hashes).
 */
export class RelayStore {
  constructor(filePath = null) {
    this.filePath = filePath;
    this.state = {
      devices: {},          // deviceId -> { tokenHash, stripeAccountId, stripeAccountLabel, createdMs }
      consumedNonces: {},   // nonce -> expMs
      webhookEvents: {},    // stripeEventId -> processedMs
      deviceEvents: {},     // deviceId -> [event]
    };
    if (filePath && fs.existsSync(filePath)) {
      const raw = fs.readFileSync(filePath, "utf8");
      if (raw.trim()) {
        const parsed = JSON.parse(raw);
        this.state = { ...this.state, ...parsed };
      }
    }
  }

  _prune() {
    const stamps = [...Object.values(this.state.webhookEvents),
      ...Object.values(this.state.deviceEvents).flat().map((e) => e.createdMs || 0)];
    if (!stamps.length) return;
    const cutoff = Math.max(...stamps) - 30 * 24 * 60 * 60 * 1000;
    for (const [id, ms] of Object.entries(this.state.webhookEvents)) {
      if (ms < cutoff) delete this.state.webhookEvents[id];
    }
    for (const [deviceId, list] of Object.entries(this.state.deviceEvents)) {
      const kept = list.filter((e) => !e.acked || (e.createdMs || 0) >= cutoff);
      if (kept.length) this.state.deviceEvents[deviceId] = kept;
      else delete this.state.deviceEvents[deviceId];
    }
  }

  _persist() {
    this._prune();
    if (!this.filePath) return;
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    const tmp = `${this.filePath}.${process.pid}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.state), "utf8");
    fs.renameSync(tmp, this.filePath);
  }

  getDevice(deviceId) {
    return this.state.devices[deviceId] || null;
  }

  saveDevice(deviceId, record) {
    this.state.devices[deviceId] = record;
    this._persist();
  }

  consumeOAuthNonce(nonce, expMs, nowMs = Date.now()) {
    // Prune expired nonces opportunistically.
    for (const [k, v] of Object.entries(this.state.consumedNonces)) {
      if (v < nowMs) delete this.state.consumedNonces[k];
    }
    if (this.state.consumedNonces[nonce]) return false;
    this.state.consumedNonces[nonce] = expMs;
    this._persist();
    return true;
  }

  hasProcessedWebhook(stripeEventId) {
    return Boolean(this.state.webhookEvents[stripeEventId]);
  }

  markWebhookProcessed(stripeEventId, nowMs = Date.now()) {
    this.state.webhookEvents[stripeEventId] = nowMs;
    this._persist();
  }

  appendDeviceEvent(deviceId, event) {
    const list = this.state.deviceEvents[deviceId] || [];
    if (!list.some((e) => e.eventId === event.eventId)) {
      list.push(event);
      this.state.deviceEvents[deviceId] = list;
      this._persist();
    }
  }

  getUnackedEvents(deviceId) {
    return (this.state.deviceEvents[deviceId] || []).filter((e) => !e.acked);
  }

  ackEvents(deviceId, eventIds) {
    const set = new Set(eventIds);
    const list = this.state.deviceEvents[deviceId] || [];
    let changed = false;
    for (const ev of list) {
      if (set.has(ev.eventId) && !ev.acked) {
        ev.acked = true;
        changed = true;
      }
    }
    if (changed) this._persist();
  }
}
