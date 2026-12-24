export function createStripeClient({ stripeSecretKey, stripeClientId, fetchImpl = fetch }) {
  async function postForm(url, params, headers = {}) {
    const res = await fetchImpl(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        ...headers,
      },
      body: new URLSearchParams(params).toString(),
    });
    const json = await res.json();
    if (!res.ok) {
      const msg = json?.error?.message || `Stripe HTTP ${res.status}`;
      const err = new Error(msg);
      err.status = res.status;
      throw err;
    }
    return json;
  }

  return {
    buildAuthorizeUrl({ state, redirectUri }) {
      const url = new URL("https://connect.stripe.com/oauth/authorize");
      url.searchParams.set("response_type", "code");
      url.searchParams.set("client_id", stripeClientId);
      url.searchParams.set("scope", "read_write");
      url.searchParams.set("state", state);
      url.searchParams.set("redirect_uri", redirectUri);
      return url.toString();
    },

    async exchangeOAuthCode(code) {
      const res = await postForm("https://connect.stripe.com/oauth/token", {
        grant_type: "authorization_code",
        code,
        client_secret: stripeSecretKey,
      });
      return {
        stripeAccountId: res.stripe_user_id,
        accountLabel: res.stripe_user_id,
      };
    },

    async getPaymentIntentMetadata(paymentIntentId, stripeAccountId) {
      const res = await fetchImpl(
        `https://api.stripe.com/v1/payment_intents/${encodeURIComponent(paymentIntentId)}`,
        { headers: { Authorization: `Bearer ${stripeSecretKey}`, "Stripe-Account": stripeAccountId } },
      );
      const json = await res.json();
      if (!res.ok) return null;
      return json?.metadata || null;
    },

    async createCheckoutSession({
      stripeAccountId,
      docSyncId,
      docNumber,
      currency,
      amountCents,
      description,
      deviceId,
      successUrl,
      cancelUrl,
      idempotencyKey,
    }) {
      const params = {
        mode: "payment",
        // Card everywhere; ACH (us_bank_account) for USD — cheaper for large invoices.
        "payment_method_types[0]": "card",
        ...(currency.toUpperCase() === "USD" ? { "payment_method_types[1]": "us_bank_account" } : {}),
        "line_items[0][price_data][currency]": currency.toLowerCase(),
        "line_items[0][price_data][unit_amount]": String(amountCents),
        "line_items[0][price_data][product_data][name]": description || `Invoice ${docNumber}`,
        "line_items[0][quantity]": "1",
        success_url: successUrl,
        cancel_url: cancelUrl,
        client_reference_id: docSyncId,
        "metadata[hb_device_id]": deviceId,
        "metadata[hb_doc_sync_id]": docSyncId,
        "metadata[hb_doc_number]": docNumber,
        "metadata[hb_expected_cents]": String(amountCents),
        "metadata[hb_currency]": currency.toUpperCase(),
        "payment_intent_data[metadata][hb_device_id]": deviceId,
        "payment_intent_data[metadata][hb_doc_sync_id]": docSyncId,
        "payment_intent_data[metadata][hb_doc_number]": docNumber,
        "payment_intent_data[metadata][hb_expected_cents]": String(amountCents),
        "payment_intent_data[metadata][hb_currency]": currency.toUpperCase(),
      };
      const session = await postForm("https://api.stripe.com/v1/checkout/sessions", params, {
        Authorization: `Bearer ${stripeSecretKey}`,
        "Stripe-Account": stripeAccountId,
        "Idempotency-Key": idempotencyKey,
      });
      return {
        sessionId: session.id,
        paymentUrl: session.url,
      };
    },
  };
}
