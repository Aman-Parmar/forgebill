package com.singhsec.forgebill.core

/** Free tier limits. Existing records and export are never locked. */
object Entitlements {
    const val FREE_INVOICES_PER_MONTH = 3
    const val FREE_CLIENTS = 5
    const val FREE_TEMPLATES = 1

    fun canCreateInvoice(isPro: Boolean, invoicesThisMonth: Int): Boolean =
        isPro || invoicesThisMonth < FREE_INVOICES_PER_MONTH

    fun canAddClient(isPro: Boolean, clientCount: Int): Boolean =
        isPro || clientCount < FREE_CLIENTS

    fun canUseTemplate(isPro: Boolean, templateId: Int): Boolean =
        isPro || templateId in 0 until FREE_TEMPLATES

    fun canUseProFeature(isPro: Boolean): Boolean = isPro

    fun canUseOnlinePayments(isPro: Boolean): Boolean = isPro

    fun canCreatePaymentLink(
        isPro: Boolean,
        kind: String,
        status: String,
        balanceCents: Long,
    ): Boolean = isPro && kind == "INVOICE" && status != "VOID" && balanceCents > 0
}

object Products {
    const val MONTHLY = "hammerbill_pro_monthly"
    const val ANNUAL = "hammerbill_pro_annual"
    const val LIFETIME = "hammerbill_pro_lifetime"
    val SUBSCRIPTIONS = listOf(MONTHLY, ANNUAL)
    val ALL = listOf(MONTHLY, ANNUAL, LIFETIME)
}
