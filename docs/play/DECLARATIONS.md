# HammerBill — Play Console declarations

## Data Safety
- Does your app collect or share any of the required user data types? **No.**
  The app has no INTERNET permission; all data is stored on-device.
  User-initiated exports/shares (PDF, CSV, JSON via Android share sheet /
  file picker) are not collection by the developer.
- Is all user data encrypted in transit? N/A (no data leaves the device
  except through user-initiated sharing to apps the user chooses).
- Data deletion: users delete records in-app or uninstall; no account exists.

## Financial features declaration
Select: **"My app doesn't provide any financial features."**
HammerBill creates invoice/estimate documents and records payments the user
received elsewhere. It does not offer banking, loans, payments, money
transfer, wallets, BNPL, trading, crypto, insurance, credit monitoring or
financial advice, and never moves money. Category is **Business**, not Finance.

## Content rating (IARC questionnaire)
- Category: Utility / Business. No violence, sexual content, language,
  gambling, or user-generated content sharing. No ads.
- Expected rating: Everyone / PEGI 3.

## Target audience
- Age group: 18+ (business tool for working adults). Not directed at children.
- Appeals to children: No.

## Permissions justification
- POST_NOTIFICATIONS: local reminders to the user about overdue invoices and
  recurring invoices due to issue. Never sent to clients.
- VIBRATE: haptic confirmation for watch/phone timer actions.
- WAKE_LOCK (Wear): timer display/complication updates.
- No INTERNET, no location (mileage is manual odometer entry), no contacts,
  no camera/microphone (receipt/logo via system photo picker), no SMS/calls.
- BILLING (added by Play Billing library): Pro subscription/lifetime purchase.

## Ads declaration
No ads. No advertising ID.

## Government / news / health declarations
Not a government app, not a news app, no health features.

## Wear OS
Standalone Wear OS app (same package), Data Layer sync with phone, no server.
Declare Wear OS form factor; screenshots in docs/screenshots/.
