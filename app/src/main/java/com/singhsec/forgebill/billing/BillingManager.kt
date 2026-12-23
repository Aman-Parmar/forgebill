package com.singhsec.forgebill.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.singhsec.forgebill.core.Products
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ProductOffer(
    val productId: String,
    val title: String,
    val priceText: String,
    val offerToken: String? = null,
    val isSubscription: Boolean = true,
)

/**
 * Play Billing 9. Entitlement = any owned, acknowledged-or-pending-ack
 * purchase of a Pro product. Grace/hold: Play keeps the purchase in
 * PURCHASED state during grace; on hold it flips to UNSPECIFIED and Pro
 * pauses — records and export stay fully available either way.
 */
class BillingManager(context: Context) : PurchasesUpdatedListener {
    // Last known entitlement, so a Pro user is not flashed the paywall (or
    // stripped of Pro templates) while Play Billing is still connecting.
    // Refreshed on every successful purchase query; a failed query keeps it.
    private val prefs = context.applicationContext
        .getSharedPreferences("hammerbill_billing", Context.MODE_PRIVATE)
    private val _isPro = MutableStateFlow(prefs.getBoolean("is_pro", false))
    val isPro: StateFlow<Boolean> = _isPro
    private val _offers = MutableStateFlow<List<ProductOffer>>(emptyList())
    val offers: StateFlow<List<ProductOffer>> = _offers
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private var productDetails: Map<String, ProductDetails> = emptyMap()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun start() {
        if (client.isReady) { refresh(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
            }
            override fun onBillingServiceDisconnected() { /* auto-reconnect enabled */ }
        })
    }

    fun refresh() {
        queryPurchases()
        queryProducts()
    }

    private fun queryPurchases() {
        val subs = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS).build()
        val inapp = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP).build()
        var subPro = false
        client.queryPurchasesAsync(subs) { subResult, purchases ->
            if (subResult.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            subPro = purchases.any { it.isProPurchase() }
            purchases.forEach { acknowledgeIfNeeded(it) }
            client.queryPurchasesAsync(inapp) { inappResult, inappPurchases ->
                if (inappResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    return@queryPurchasesAsync
                }
                inappPurchases.forEach { acknowledgeIfNeeded(it) }
                val pro = subPro || inappPurchases.any { it.isProPurchase() }
                _isPro.value = pro
                prefs.edit().putBoolean("is_pro", pro).apply()
            }
        }
    }

    private fun Purchase.isProPurchase(): Boolean =
        purchaseState == Purchase.PurchaseState.PURCHASED &&
            products.any { it in Products.ALL }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED && !purchase.isAcknowledged) {
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken).build()
            ) { }
        }
    }

    private fun queryProducts() {
        val subParams = QueryProductDetailsParams.newBuilder().setProductList(
            Products.SUBSCRIPTIONS.map {
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(it).setProductType(BillingClient.ProductType.SUBS).build()
            }
        ).build()
        val inappParams = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(Products.LIFETIME)
                    .setProductType(BillingClient.ProductType.INAPP).build()
            )
        ).build()
        client.queryProductDetailsAsync(subParams) { _, result ->
            val subs = result.productDetailsList
            client.queryProductDetailsAsync(inappParams) { _, inappResult ->
                val all = subs + inappResult.productDetailsList
                productDetails = all.associateBy { it.productId }
                _offers.value = all.map { pd ->
                    val subOffer = pd.preferredOffer()
                    val price = subOffer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
                        ?: pd.oneTimePurchaseOfferDetails?.formattedPrice ?: ""
                    ProductOffer(
                        productId = pd.productId,
                        title = pd.title,
                        priceText = price,
                        offerToken = subOffer?.offerToken,
                        isSubscription = pd.productType == BillingClient.ProductType.SUBS,
                    )
                }
            }
        }
    }

    fun launchPurchase(activity: Activity, productId: String) {
        val pd = productDetails[productId]
        if (pd == null) {
            _message.value = "Plans are still loading from Google Play. Try again in a moment."
            start(); return
        }
        val builder = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd)
        pd.preferredOffer()?.offerToken?.let { builder.setOfferToken(it) }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(builder.build())).build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _message.value = "Google Play could not start checkout (${result.responseCode})."
        }
    }

    fun restore() {
        _message.value = "Checking your Google Play purchases…"
        start(); refresh()
    }

    /** The offer carrying a free-trial phase if there is one, else the first. */
    private fun ProductDetails.preferredOffer() =
        subscriptionOfferDetails?.firstOrNull { offer ->
            offer.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L }
        } ?: subscriptionOfferDetails?.firstOrNull()

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { acknowledgeIfNeeded(it) }
                queryPurchases()
                _message.value = if (purchases?.any {
                        it.purchaseState == Purchase.PurchaseState.PENDING } == true) {
                    "Purchase pending — Pro unlocks when Google Play confirms payment."
                } else "Welcome to HammerBill Pro."
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> { }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> queryPurchases()
            else -> _message.value = "Purchase did not complete (${result.responseCode})."
        }
    }

    fun clearMessage() { _message.value = null }
}
