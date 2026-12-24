# HammerBill — Play Console declarations

## Data Safety
- Does your app collect or share any of the required user data types? **Yes (Optional Pro feature only).**
  Core invoicing, clients, timer, expenses, mileage, and reports stay 100% on-device.
  If a Pro user opts into Stripe Connect payment links, transient invoice metadata
  (invoice number, integer amount, currency, opaque invoice sync UUID, and anonymous
  device token) passes through the payment relay to Stripe. No client names, emails,
  or line-item PII are sent.
- Is all user data encrypted in transit? **Yes (HTTPS/TLS enforced).**
- Data deletion: users delete records in-app, disconnect Stripe in Settings, or uninstall.

## Financial features declaration
Declare Stripe Connect third-party payment-link facilitation for client invoices:
HammerBill generates Stripe Checkout links on the contractor's own connected Stripe
account and syncs webhook settlement status. HammerBill itself never holds funds,
custody, or process cards directly. Category is **Business**.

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
- INTERNET & ACCESS_NETWORK_STATE (phone app only): optional Pro Stripe Connect
  OAuth, payment-link creation, and automated payment status sync.
- No location (mileage is manual odometer entry), no contacts,
  no camera/microphone (receipt/logo via system photo picker), no SMS/calls.
- BILLING (added by Play Billing library): Pro subscription/lifetime purchase.

## Ads declaration
No ads. No advertising ID.

## Government / news / health declarations
Not a government app, not a news app, no health features.

## Wear OS
Standalone Wear OS app (same package), Data Layer sync with phone, no server.
Declare Wear OS form factor; screenshots in docs/screenshots/.
