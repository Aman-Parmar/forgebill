package com.singhsec.forgebill.payments

import com.singhsec.forgebill.core.PaymentSecurity
import com.singhsec.forgebill.data.CredentialStore
import com.singhsec.forgebill.data.DeviceCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class ConnectStatusResponse(
    val connected: Boolean,
    val accountLabel: String,
)

data class PaymentLinkResponse(
    val sessionId: String,
    val paymentUrl: String,
    val amountCents: Long,
    val currency: String,
)

data class HttpTransportResponse(
    val statusCode: Int,
    val body: String,
)

fun interface HttpTransport {
    fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        jsonBody: String?,
    ): HttpTransportResponse
}

object UrlConnectionHttpTransport : HttpTransport {
    override fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        jsonBody: String?,
    ): HttpTransportResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            useCaches = false
            doInput = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (jsonBody != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""
            HttpTransportResponse(code, body)
        } finally {
            conn.disconnect()
        }
    }
}

class RelayException(val statusCode: Int, message: String) : Exception(message)

class PaymentRelayClient(
    private val credentials: CredentialStore,
    private val transport: HttpTransport = UrlConnectionHttpTransport,
    private val allowLoopbackHttp: Boolean = false,
    private val extraAllowedPaymentHosts: Set<String> = emptySet(),
) {
    private fun requireRelayBase(relayBaseUrl: String): String {
        val trimmed = relayBaseUrl.trim().trimEnd('/')
        if (!PaymentSecurity.isValidRelayBaseUrl(trimmed, allowLoopbackHttp = allowLoopbackHttp)) {
            throw RelayException(400, "Relay URL must use HTTPS.")
        }
        return trimmed
    }

    private fun authHeaders(creds: DeviceCredentials): Map<String, String> = mapOf(
        "X-Device-Id" to creds.deviceId,
        "Authorization" to "Bearer ${creds.deviceToken}",
    )

    suspend fun ensureDeviceRegistered(relayBaseUrl: String): DeviceCredentials =
        withContext(Dispatchers.IO) {
            val base = requireRelayBase(relayBaseUrl)
            val creds = credentials.getOrCreate()
            val payload = JSONObject().apply {
                put("deviceId", creds.deviceId)
                put("deviceToken", creds.deviceToken)
            }.toString()
            val res = transport.execute("POST", "$base/v1/devices/register", emptyMap(), payload)
            if (res.statusCode in 200..299) return@withContext creds
            if (res.statusCode == 409) {
                throw RelayException(409, "Device identity conflict on relay.")
            }
            throw RelayException(res.statusCode, parseError(res.body, "Could not register device."))
        }

    suspend fun startStripeConnect(relayBaseUrl: String): String = withContext(Dispatchers.IO) {
        val base = requireRelayBase(relayBaseUrl)
        val creds = ensureDeviceRegistered(base)
        val res = transport.execute("POST", "$base/v1/connect/start", authHeaders(creds), "{}")
        if (res.statusCode !in 200..299) {
            throw RelayException(res.statusCode, parseError(res.body, "Could not start Stripe Connect."))
        }
        val authorizeUrl = JSONObject(res.body).optString("authorizeUrl")
        if (!PaymentSecurity.isValidPaymentUrl(
                authorizeUrl,
                extraAllowedHosts = extraAllowedPaymentHosts,
                allowLoopbackHttp = allowLoopbackHttp,
            )
        ) {
            throw RelayException(502, "Relay returned an invalid OAuth URL.")
        }
        authorizeUrl
    }

    suspend fun getConnectStatus(relayBaseUrl: String): ConnectStatusResponse =
        withContext(Dispatchers.IO) {
            val base = requireRelayBase(relayBaseUrl)
            val creds = ensureDeviceRegistered(base)
            val res = transport.execute("GET", "$base/v1/connect/status", authHeaders(creds), null)
            if (res.statusCode !in 200..299) {
                throw RelayException(res.statusCode, parseError(res.body, "Could not check Stripe status."))
            }
            val json = JSONObject(res.body)
            ConnectStatusResponse(
                connected = json.optBoolean("connected", false),
                accountLabel = json.optString("accountLabel", ""),
            )
        }

    suspend fun disconnectStripe(relayBaseUrl: String) = withContext(Dispatchers.IO) {
        val base = requireRelayBase(relayBaseUrl)
        val creds = credentials.getOrCreate()
        val res = transport.execute("DELETE", "$base/v1/connect", authHeaders(creds), null)
        if (res.statusCode !in 200..299) {
            throw RelayException(res.statusCode, parseError(res.body, "Could not disconnect Stripe."))
        }
    }

    suspend fun createPaymentLink(
        relayBaseUrl: String,
        docSyncId: String,
        docNumber: String,
        currency: String,
        amountCents: Long,
        idempotencyKey: String,
    ): PaymentLinkResponse = withContext(Dispatchers.IO) {
        val base = requireRelayBase(relayBaseUrl)
        if (!PaymentSecurity.isValidSyncUuid(docSyncId)) {
            throw RelayException(400, "Invalid invoice sync identifier.")
        }
        if (amountCents <= 0L) {
            throw RelayException(400, "Amount must be greater than zero.")
        }
        if (!PaymentSecurity.isValidCurrency(currency)) {
            throw RelayException(400, "Unsupported currency.")
        }
        val creds = ensureDeviceRegistered(base)
        val body = JSONObject().apply {
            put("docSyncId", docSyncId)
            put("docNumber", docNumber.take(64))
            put("currency", currency.trim().uppercase())
            put("amountCents", amountCents)
            put("description", PaymentSecurity.sanitizeCheckoutDescription(docNumber))
            put("idempotencyKey", idempotencyKey.take(128))
        }.toString()
        val res = transport.execute("POST", "$base/v1/payment-links", authHeaders(creds), body)
        if (res.statusCode !in 200..299) {
            throw RelayException(res.statusCode, parseError(res.body, "Could not create payment link."))
        }
        val json = JSONObject(res.body)
        val paymentUrl = json.optString("paymentUrl")
        if (!PaymentSecurity.isValidPaymentUrl(
                paymentUrl,
                extraAllowedHosts = extraAllowedPaymentHosts,
                allowLoopbackHttp = allowLoopbackHttp,
            )
        ) {
            throw RelayException(502, "Relay returned a disallowed payment URL.")
        }
        PaymentLinkResponse(
            sessionId = json.optString("sessionId"),
            paymentUrl = paymentUrl,
            amountCents = json.optLong("amountCents", amountCents),
            currency = json.optString("currency", currency.uppercase()),
        )
    }

    suspend fun fetchSyncEvents(relayBaseUrl: String): List<PaymentSyncEvent> =
        withContext(Dispatchers.IO) {
            val base = requireRelayBase(relayBaseUrl)
            val creds = credentials.getOrCreate()
            val res = transport.execute("GET", "$base/v1/sync/events", authHeaders(creds), null)
            if (res.statusCode !in 200..299) {
                throw RelayException(res.statusCode, parseError(res.body, "Could not sync payments."))
            }
            val arr = JSONObject(res.body).optJSONArray("events") ?: JSONArray()
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PaymentSyncEvent(
                    eventId = o.optString("eventId"),
                    type = o.optString("type"),
                    docSyncId = o.optString("docSyncId"),
                    docNumber = o.optString("docNumber"),
                    amountCents = o.optLong("amountCents", 0L),
                    currency = o.optString("currency"),
                    providerRef = o.optString("providerRef"),
                    occurredEpochDay = o.optLong("occurredEpochDay", 0L),
                )
            }
        }

    suspend fun ackSyncEvents(relayBaseUrl: String, eventIds: List<String>) =
        withContext(Dispatchers.IO) {
            if (eventIds.isEmpty()) return@withContext
            val base = requireRelayBase(relayBaseUrl)
            val creds = credentials.getOrCreate()
            val body = JSONObject().apply {
                put("eventIds", JSONArray(eventIds))
            }.toString()
            val res = transport.execute("POST", "$base/v1/sync/ack", authHeaders(creds), body)
            if (res.statusCode !in 200..299) {
                throw RelayException(res.statusCode, parseError(res.body, "Could not acknowledge sync events."))
            }
        }

    private fun parseError(body: String, fallback: String): String = try {
        JSONObject(body).optString("error").ifBlank { fallback }
    } catch (_: Exception) {
        fallback
    }
}
