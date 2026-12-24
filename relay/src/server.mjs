import http from "node:http";
import { createRelayHandler } from "./app.mjs";
import { RelayStore } from "./store.mjs";
import { createStripeClient } from "./stripeClient.mjs";

const port = Number(process.env.PORT || 8787);
const storePath = process.env.RELAY_STORE_PATH || "./data/relay-store.json";
const stripeSecretKey = process.env.STRIPE_SECRET_KEY || "";
const stripeClientId = process.env.STRIPE_CLIENT_ID || "";
const stripeWebhookSecret = process.env.STRIPE_WEBHOOK_SECRET || "";
const oauthStateSecret = process.env.OAUTH_STATE_SECRET || "";
const publicBaseUrl = process.env.PUBLIC_BASE_URL || `http://localhost:${port}`;

if (!oauthStateSecret || !stripeWebhookSecret) {
  console.error("OAUTH_STATE_SECRET and STRIPE_WEBHOOK_SECRET must be set.");
  process.exit(1);
}

const store = new RelayStore(storePath);
const stripe = createStripeClient({ stripeSecretKey, stripeClientId });
const handler = createRelayHandler({
  store,
  stripe,
  oauthStateSecret,
  stripeWebhookSecret,
  publicBaseUrl,
});

http.createServer(handler).listen(port, () => {
  console.log(`HammerBill payment relay listening on :${port}`);
});
