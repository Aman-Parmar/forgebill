# HammerBill — invoices, estimates & job timer

Display name **HammerBill** (repo/package keep the portfolio codename
`forgebill` / `com.singhsec.forgebill`).

Android app for sole traders, contractors and freelancers: invoices,
estimates, job timer (phone + Wear OS), expenses, mileage, reports, PDF
share, CSV/JSON export. **Core app fully on-device/offline, no account, no
ads/tracking, no tax advice.** Optional Pro feature: Stripe Connect payment
links via the thin relay in `relay-worker/` (Cloudflare Worker + D1; `relay/` is the legacy Node version) (invoice number/amount/currency +
opaque IDs only; funds settle to the user's own Stripe account; webhook
sync auto-marks invoices paid). Phone app holds INTERNET for that feature
only; Wear stays offline.

- Phone: Kotlin, Compose Material 3, Room, DataStore, WorkManager, Glance,
  Play Billing 9.2.1. compileSdk 37 (Dec 2026 AndroidX requires it), target SDK 36, minSdk 26.
- Wear OS: Compose for Wear OS, Tile, complication, Data Layer sync.
  target SDK 35, minSdk 30.
- Money is integer cents everywhere; unit tests cover tax
  inclusive/exclusive, discounts, deposits, rounding, numbering, aging and
  timer rounding.
- Build proof is GitHub Actions (`.github/workflows/android.yml`): unit
  tests, lint, assembleDebug, bundleRelease, merged-manifest check (Wear INTERNET-absent),
  Roborazzi screenshots.
- Play submission pack: `docs/play/`.

Pro: $6.99/mo, $49.99/yr (7-day trial), $99.99 lifetime. Free: 3
invoices/month, 5 clients, 1 PDF template, job timer, CSV/JSON export
always free; existing records are never locked.

## License

Proprietary — all rights reserved. See [LICENSE](LICENSE). Bundled fonts
remain under their own OFL licenses in `docs/licenses/`.
