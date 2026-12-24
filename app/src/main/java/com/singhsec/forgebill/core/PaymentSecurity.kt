package com.singhsec.forgebill.core

import java.net.URI

/**
 * Strict URL, UUID, and event-ID validation for online payment links and relay sync.
 * Prevents open-redirect / phishing URL injection, CRLF header/PDF injection, and
 * malformed sync event spoofing.
 */
object PaymentSecurity {
    val DEFAULT_ALLOWED_PAYMENT_HOSTS = setOf(
        "checkout.stripe.com",
        "buy.stripe.com",
        "connect.stripe.com",
    )

    private val UUID_V4_REGEX = Regex(
        "^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
        RegexOption.IGNORE_CASE,
    )
    private val EVENT_ID_REGEX = Regex("^[A-Za-z0-9_.:-]{1,128}$")
    private val CURRENCY_REGEX = Regex("^[A-Z]{3}$")
    private val CONTROL_CHARS = Regex("[\\s\\x00-\\x1f]")

    fun isValidSyncUuid(value: String): Boolean = UUID_V4_REGEX.matches(value)

    fun isSafeExternalEventId(value: String): Boolean = EVENT_ID_REGEX.matches(value)

    fun isValidCurrency(value: String): Boolean = CURRENCY_REGEX.matches(value.trim().uppercase())

    fun isValidPaymentUrl(
        url: String,
        extraAllowedHosts: Set<String> = emptySet(),
        allowLoopbackHttp: Boolean = false,
    ): Boolean {
        if (url.isBlank() || url.length > 2048 || CONTROL_CHARS.containsMatchIn(url)) return false
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (!uri.userInfo.isNullOrEmpty()) return false
            val isLoopback = host == "127.0.0.1" || host == "localhost"
            if (scheme == "http" && !(allowLoopbackHttp && isLoopback)) return false
            if (scheme != "https" && scheme != "http") return false
            val allowed = DEFAULT_ALLOWED_PAYMENT_HOSTS + extraAllowedHosts.map { it.lowercase() }
            host in allowed || (allowLoopbackHttp && isLoopback)
        } catch (_: Exception) {
            false
        }
    }

    fun isValidRelayBaseUrl(url: String, allowLoopbackHttp: Boolean = false): Boolean {
        if (url.isBlank() || url.length > 512 || CONTROL_CHARS.containsMatchIn(url)) return false
        return try {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (!uri.userInfo.isNullOrEmpty()) return false
            if (!uri.query.isNullOrEmpty() || !uri.fragment.isNullOrEmpty()) return false
            val isLoopback = host == "127.0.0.1" || host == "localhost"
            when (scheme) {
                "https" -> true
                "http" -> allowLoopbackHttp && isLoopback
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    /** Sanitize text sent to external checkout description so no client PII or control chars leak. */
    fun sanitizeCheckoutDescription(docNumber: String): String {
        val clean = docNumber.replace(Regex("[\\r\\n\\x00-\\x1f]+"), " ").trim()
        return if (clean.isBlank()) "HammerBill Invoice" else "Invoice ${clean.take(64)}"
    }
}
