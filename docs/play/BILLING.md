# HammerBill — Play Billing products (create exactly these IDs)

Billing Library 9.2.1. Product IDs are hardcoded in
`core/Entitlements.kt` (`Products`).

| Product ID | Type | Price (USD) | Notes |
|---|---|---|---|
| `hammerbill_pro_monthly` | Subscription | $6.99 / month | Base plan: monthly, auto-renewing |
| `hammerbill_pro_annual` | Subscription | $49.99 / year | Base plan: annual + free-trial introductory offer for new subscribers. **Play Console decision: set trial to 14 days** (matches Joist; invoicing value needs a real job cycle). App copy currently says 7-day — update paywall/listing copy to match the Console offer before release if 14d is chosen |
| `hammerbill_pro_lifetime` | One-time (in-app product) | $99.99 | Non-consumable; acknowledge on purchase |

- Free tier: 3 invoices/month, 5 clients, 1 PDF template, phone job timer,
  CSV/JSON export. Pro: unlimited, all templates, no watermark, expenses,
  mileage, recurring, reports, Wear OS timer/Tile/complication.
- Restore purchases button on paywall; entitlement re-checked on launch.
- Grace period: keep Pro while Play reports the subscription active;
  account hold pauses Pro but never locks records or export.
- Set prices per region in Play Console (USD anchors above); the app displays
  Play-localized prices at runtime with USD fallbacks only before load.
- Test with license testers + Play Billing Lab before release; test trial,
  upgrade/downgrade, cancel, refund, restore on a second device.
