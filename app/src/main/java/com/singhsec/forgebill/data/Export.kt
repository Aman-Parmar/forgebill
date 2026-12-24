package com.singhsec.forgebill.data

import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.formatDayIso
import com.singhsec.forgebill.core.paidCents
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.core.totals
import org.json.JSONArray
import org.json.JSONObject

/** CSV for the accountant + full JSON backup. Always free, never gated. */
object Export {
    private fun csvCell(s: String): String {
        // Neutralize spreadsheet formula injection (=, +, -, @, tab, CR leads,
        // including after leading spaces). Plain numbers stay numbers so a
        // negative balance still sums in a spreadsheet.
        val isNumber = s.matches(Regex("-?\\d+(\\.\\d+)?"))
        val lead = s.trimStart().firstOrNull()
        val safe = if (!isNumber && lead != null && lead in "=+-@\t\r") "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            '"' + safe.replace("\"", "\"\"") + '"' else safe
    }

    fun invoicesCsv(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>): String {
        val sb = StringBuilder()
        sb.appendLine("Number,Kind,Client,Status,Issued,Due,Currency,Subtotal,Discount,Tax,Total,Paid,Balance,Job")
        val today = todayEpochDay()
        for (d in docs.sortedBy { it.issueEpochDay }) {
            val t = d.totals(lines)
            sb.appendLine(listOf(
                d.number, d.kind, d.clientName, d.effectiveStatus(lines, payments, today),
                formatDayIso(d.issueEpochDay), formatDayIso(d.dueEpochDay), d.currency,
                Money.formatPlain(t.subtotalCents), Money.formatPlain(t.discountCents),
                Money.formatPlain(t.taxCents), Money.formatPlain(t.totalCents),
                Money.formatPlain(d.paidCents(payments)),
                Money.formatPlain(d.balanceCents(lines, payments)), d.jobLabel,
            ).joinToString(",") { csvCell(it) })
        }
        return sb.toString()
    }

    fun expensesCsv(expenses: List<Expense>): String {
        val sb = StringBuilder("Date,Category,Vendor,Amount,Job,Notes\n")
        for (e in expenses.sortedBy { it.epochDay }) {
            sb.appendLine(listOf(formatDayIso(e.epochDay), e.category, e.vendor,
                Money.formatPlain(e.amountCents), e.jobLabel, e.notes)
                .joinToString(",") { csvCell(it) })
        }
        return sb.toString()
    }

    fun paymentsCsv(payments: List<Payment>, docs: List<Document>): String {
        val byId = docs.associateBy { it.id }
        val sb = StringBuilder("Date,Invoice,Client,Method,Amount,Note\n")
        for (p in payments.sortedBy { it.epochDay }) {
            val d = byId[p.docId]
            sb.appendLine(listOf(formatDayIso(p.epochDay), d?.number ?: "", d?.clientName ?: "",
                p.method, Money.formatPlain(p.amountCents), p.note)
                .joinToString(",") { csvCell(it) })
        }
        return sb.toString()
    }

    fun backupJson(
        profile: BusinessProfile, clients: List<Client>, catalog: List<CatalogItem>,
        docs: List<Document>, lines: List<LineItem>, payments: List<Payment>,
        time: List<TimeEntry>, expenses: List<Expense>, mileage: List<Mileage>,
        recurring: List<Recurring>, settings: AppSettings? = null,
    ): String {
        val root = JSONObject()
        root.put("app", "HammerBill"); root.put("version", 1)
        // Logo and receipt photos are files, not records: not in this backup.
        root.put("imagesIncluded", false)
        root.put("exportedMs", System.currentTimeMillis())
        root.put("profile", JSONObject().apply {
            put("name", profile.name); put("email", profile.email); put("phone", profile.phone)
            put("address", profile.address); put("taxId", profile.taxId)
            put("currency", profile.currency); put("invoicePrefix", profile.invoicePrefix)
            put("estimatePrefix", profile.estimatePrefix); put("numberPad", profile.numberPad)
            put("nextInvoiceNumber", profile.nextInvoiceNumber)
            put("nextEstimateNumber", profile.nextEstimateNumber)
            put("defaultTaxName", profile.defaultTaxName); put("defaultTaxBps", profile.defaultTaxBps)
            put("taxInclusive", profile.taxInclusive)
            put("paymentInstructions", profile.paymentInstructions)
            put("defaultTerms", profile.defaultTerms); put("defaultNotes", profile.defaultNotes)
            put("templateId", profile.templateId)
        })
        settings?.let { st -> root.put("settings", JSONObject().apply {
            put("themeMode", st.themeMode); put("timerIncrementMinutes", st.timerIncrementMinutes)
            put("hourlyRateCents", st.hourlyRateCents); put("mileageRateCents", st.mileageRateCents)
            put("reminderDaysBeforeDue", st.reminderDaysBeforeDue)
            put("remindersEnabled", st.remindersEnabled)
        }) }
        root.put("clients", JSONArray(clients.map { JSONObject().apply {
            put("id", it.id); put("name", it.name); put("email", it.email)
            put("phone", it.phone); put("address", it.address); put("notes", it.notes)
            put("createdMs", it.createdMs)
        } }))
        root.put("catalog", JSONArray(catalog.map { JSONObject().apply {
            put("id", it.id); put("name", it.name); put("description", it.description)
            put("rateCents", it.rateCents); put("unit", it.unit); put("taxBps", it.taxBps)
        } }))
        root.put("documents", JSONArray(docs.map { JSONObject().apply {
            put("id", it.id); put("kind", it.kind); put("number", it.number)
            put("clientId", it.clientId); put("clientName", it.clientName); put("status", it.status)
            put("issueEpochDay", it.issueEpochDay); put("dueEpochDay", it.dueEpochDay)
            put("currency", it.currency); put("discountBps", it.discountBps)
            put("depositBps", it.depositBps); put("notes", it.notes); put("terms", it.terms)
            put("templateId", it.templateId); put("jobLabel", it.jobLabel)
            put("recurringId", it.recurringId); put("createdMs", it.createdMs)
            put("updatedMs", it.updatedMs)
            if (it.syncUuid.isNotBlank()) put("syncUuid", it.syncUuid)
            if (it.paymentUrl.isNotBlank()) put("paymentUrl", it.paymentUrl)
            if (it.paymentSessionId.isNotBlank()) put("paymentSessionId", it.paymentSessionId)
            if (it.paymentLinkState.isNotBlank()) put("paymentLinkState", it.paymentLinkState)
            if (it.paymentLinkAmountCents > 0) put("paymentLinkAmountCents", it.paymentLinkAmountCents)
            if (it.paymentLinkCurrency.isNotBlank()) put("paymentLinkCurrency", it.paymentLinkCurrency)
            if (it.paymentSyncAlert.isNotBlank()) put("paymentSyncAlert", it.paymentSyncAlert)
        } }))
        root.put("lines", JSONArray(lines.map { JSONObject().apply {
            put("id", it.id); put("docId", it.docId); put("description", it.description)
            put("qtyMilli", it.qtyMilli); put("rateCents", it.rateCents)
            put("discountBps", it.discountBps); put("taxBps", it.taxBps)
            put("taxName", it.taxName); put("taxInclusive", it.taxInclusive)
            put("sortOrder", it.sortOrder)
        } }))
        root.put("payments", JSONArray(payments.map { JSONObject().apply {
            put("id", it.id); put("docId", it.docId); put("amountCents", it.amountCents)
            put("epochDay", it.epochDay); put("method", it.method); put("note", it.note)
            if (it.externalEventId.isNotBlank()) put("externalEventId", it.externalEventId)
            if (it.provider.isNotBlank()) put("provider", it.provider)
        } }))
        val exportNow = System.currentTimeMillis()
        root.put("timeEntries", JSONArray(time.map { JSONObject().apply {
            put("id", it.id); put("clientId", it.clientId); put("clientName", it.clientName)
            put("jobLabel", it.jobLabel); put("startMs", it.startMs)
            // Close an open timer at export time so the running segment is kept.
            put("endMs", if (it.endMs == 0L) exportNow else it.endMs)
            put("accumulatedSeconds", it.elapsedSeconds(exportNow))
            put("rateCents", it.rateCents)
            put("notes", it.notes); put("billedDocId", it.billedDocId)
        } }))
        root.put("expenses", JSONArray(expenses.map { JSONObject().apply {
            put("id", it.id); put("epochDay", it.epochDay); put("amountCents", it.amountCents)
            put("category", it.category); put("vendor", it.vendor); put("notes", it.notes)
            put("clientId", it.clientId); put("jobLabel", it.jobLabel)
        } }))
        root.put("mileage", JSONArray(mileage.map { JSONObject().apply {
            put("id", it.id); put("epochDay", it.epochDay); put("clientId", it.clientId)
            put("clientName", it.clientName); put("jobLabel", it.jobLabel)
            put("startOdoMilli", it.startOdoMilli); put("endOdoMilli", it.endOdoMilli)
            put("milesMilli", it.milesMilli); put("ratePerMileCents", it.ratePerMileCents)
            put("notes", it.notes); put("billedDocId", it.billedDocId)
        } }))
        root.put("recurring", JSONArray(recurring.map { JSONObject().apply {
            put("id", it.id); put("label", it.label); put("clientId", it.clientId)
            put("templateDocId", it.templateDocId); put("frequencyDays", it.frequencyDays)
            put("nextEpochDay", it.nextEpochDay); put("active", it.active)
        } }))
        return root.toString(2)
    }
}

data class ImportData(
    val profile: BusinessProfile?,
    val settings: AppSettings? = null,
    val clients: List<Client>, val catalog: List<CatalogItem>,
    val docs: List<Document>, val lines: List<LineItem>, val payments: List<Payment>,
    val time: List<TimeEntry>, val expenses: List<Expense>, val mileage: List<Mileage>,
    val recurring: List<Recurring>,
)

object Import {
    fun parse(json: String): ImportData {
        val root = JSONObject(json)
        require(root.optString("app") == "HammerBill") { "Not a HammerBill backup" }
        require(!root.has("version") || (root.opt("version") as? Number)?.toInt() == 1) {
            "Unsupported HammerBill backup version" }
        fun arr(key: String): List<JSONObject> {
            if (!root.has(key) || root.isNull(key)) return emptyList()
            val a = root.optJSONArray(key)
                ?: throw IllegalArgumentException("Backup field $key is not a list")
            return (0 until a.length()).map { a.getJSONObject(it) }
        }
        require(!root.has("profile") || root.optJSONObject("profile") != null) {
            "Backup profile is malformed" }
        require(!root.has("settings") || root.optJSONObject("settings") != null) {
            "Backup settings are malformed" }
        val p = root.optJSONObject("profile")
        val st = root.optJSONObject("settings")
        val data = ImportData(
            settings = st?.let { AppSettings(
                onboarded = true,
                themeMode = it.optString("themeMode", "system")
                    .takeIf { t -> t in setOf("system", "light", "dark") } ?: "system",
                timerIncrementMinutes = it.optInt("timerIncrementMinutes", 15).coerceIn(1, 240),
                hourlyRateCents = it.optLong("hourlyRateCents", 7500).coerceAtLeast(0),
                mileageRateCents = it.optLong("mileageRateCents", 70).coerceAtLeast(0),
                reminderDaysBeforeDue = it.optInt("reminderDaysBeforeDue", 3).coerceIn(0, 60),
                remindersEnabled = it.optBoolean("remindersEnabled", false),
            ) },
            profile = p?.let { BusinessProfile(
                name = it.optString("name"), email = it.optString("email"),
                phone = it.optString("phone"), address = it.optString("address"),
                taxId = it.optString("taxId"), currency = it.optString("currency", "USD"),
                invoicePrefix = it.optString("invoicePrefix", "INV-"),
                estimatePrefix = it.optString("estimatePrefix", "EST-"),
                numberPad = it.optInt("numberPad", 4),
                nextInvoiceNumber = it.optLong("nextInvoiceNumber", 1),
                nextEstimateNumber = it.optLong("nextEstimateNumber", 1),
                defaultTaxName = it.optString("defaultTaxName", "Tax"),
                defaultTaxBps = it.optInt("defaultTaxBps", 0),
                taxInclusive = it.optBoolean("taxInclusive", false),
                paymentInstructions = it.optString("paymentInstructions"),
                defaultTerms = it.optString("defaultTerms"), defaultNotes = it.optString("defaultNotes"),
                templateId = it.optInt("templateId", 0),
            ) },
            clients = arr("clients").map { Client(it.optLong("id"), it.optString("name"),
                it.optString("email"), it.optString("phone"), it.optString("address"),
                it.optString("notes"), it.optLong("createdMs")) },
            catalog = arr("catalog").map { CatalogItem(it.optLong("id"), it.optString("name"),
                it.optString("description"), it.optLong("rateCents"),
                it.optString("unit", "each"), it.optInt("taxBps")) },
            docs = arr("documents").map { Document(
                id = it.optLong("id"), kind = it.optString("kind", DocKind.INVOICE),
                number = it.optString("number"), clientId = it.optLong("clientId"),
                clientName = it.optString("clientName"), status = it.optString("status", DocStatus.DRAFT),
                issueEpochDay = it.optLong("issueEpochDay"), dueEpochDay = it.optLong("dueEpochDay"),
                currency = it.optString("currency", "USD"), discountBps = it.optInt("discountBps"),
                depositBps = it.optInt("depositBps"), notes = it.optString("notes"),
                terms = it.optString("terms"), templateId = it.optInt("templateId"),
                jobLabel = it.optString("jobLabel"), recurringId = it.optLong("recurringId"),
                createdMs = it.optLong("createdMs"), updatedMs = it.optLong("updatedMs"),
                syncUuid = it.optString("syncUuid"),
                paymentUrl = it.optString("paymentUrl"),
                paymentSessionId = it.optString("paymentSessionId"),
                paymentLinkState = it.optString("paymentLinkState"),
                paymentLinkAmountCents = it.optLong("paymentLinkAmountCents", 0L),
                paymentLinkCurrency = it.optString("paymentLinkCurrency"),
                paymentSyncAlert = it.optString("paymentSyncAlert")) },
            lines = arr("lines").map { LineItem(it.optLong("id"), it.optLong("docId"),
                it.optString("description"), it.optLong("qtyMilli", 1000), it.optLong("rateCents"),
                it.optInt("discountBps"), it.optInt("taxBps"), it.optString("taxName", "Tax"),
                it.optBoolean("taxInclusive"), it.optInt("sortOrder")) },
            payments = arr("payments").map { Payment(it.optLong("id"), it.optLong("docId"),
                it.optLong("amountCents"), it.optLong("epochDay"),
                it.optString("method", "Bank transfer"), it.optString("note"),
                externalEventId = it.optString("externalEventId"),
                provider = it.optString("provider")) },
            time = arr("timeEntries").map { TimeEntry(
                id = it.optLong("id"), clientId = it.optLong("clientId"),
                clientName = it.optString("clientName"), jobLabel = it.optString("jobLabel"),
                startMs = it.optLong("startMs"), endMs = it.optLong("endMs"),
                accumulatedSeconds = it.optLong("accumulatedSeconds"),
                rateCents = it.optLong("rateCents"), notes = it.optString("notes"),
                billedDocId = it.optLong("billedDocId")) },
            expenses = arr("expenses").map { Expense(it.optLong("id"), it.optLong("epochDay"),
                it.optLong("amountCents"), it.optString("category", "Materials"),
                it.optString("vendor"), it.optString("notes"), it.optLong("clientId"),
                it.optString("jobLabel")) },
            mileage = arr("mileage").map { Mileage(
                id = it.optLong("id"), epochDay = it.optLong("epochDay"),
                clientId = it.optLong("clientId"), clientName = it.optString("clientName"),
                jobLabel = it.optString("jobLabel"), startOdoMilli = it.optLong("startOdoMilli"),
                endOdoMilli = it.optLong("endOdoMilli"), milesMilli = it.optLong("milesMilli"),
                ratePerMileCents = it.optLong("ratePerMileCents", 70),
                notes = it.optString("notes"), billedDocId = it.optLong("billedDocId")) },
            recurring = arr("recurring").map { Recurring(it.optLong("id"), it.optString("label"),
                it.optLong("clientId"), it.optLong("templateDocId"),
                it.optInt("frequencyDays", 30), it.optLong("nextEpochDay"),
                it.optBoolean("active", true)) },
        )
        validate(data)
        return data
    }

    /** Reject malformed backups BEFORE anything is inserted (no partial import). */
    private fun validate(d: ImportData) {
        fun uniqueIds(name: String, ids: List<Long>) {
            require(ids.all { it > 0 }) { "Backup has invalid $name ids" }
            require(ids.distinct().size == ids.size) { "Backup has duplicate $name ids" }
        }
        uniqueIds("client", d.clients.map { it.id })
        uniqueIds("catalog", d.catalog.map { it.id })
        uniqueIds("document", d.docs.map { it.id })
        uniqueIds("line", d.lines.map { it.id })
        uniqueIds("payment", d.payments.map { it.id })
        uniqueIds("time entry", d.time.map { it.id })
        uniqueIds("expense", d.expenses.map { it.id })
        uniqueIds("mileage", d.mileage.map { it.id })
        uniqueIds("recurring", d.recurring.map { it.id })
        d.profile?.let { p ->
            require(p.currency.matches(Regex("[A-Z]{3}"))) { "Backup has an invalid currency" }
            require(p.numberPad in 0..10) { "Backup has an invalid number padding" }
            require(p.nextInvoiceNumber >= 1 && p.nextEstimateNumber >= 1) {
                "Backup has invalid document counters" }
            require(p.defaultTaxBps in 0..100000) { "Backup has an invalid tax rate" }
            require(p.templateId in 0..2) { "Backup has an invalid template" }
        }
        for (doc in d.docs) {
            require(doc.kind == DocKind.INVOICE || doc.kind == DocKind.ESTIMATE) {
                "Backup has an unknown document kind" }
            require(doc.status in setOf(DocStatus.DRAFT, DocStatus.SENT, DocStatus.PAID,
                DocStatus.PARTIAL, DocStatus.OVERDUE, DocStatus.VOID,
                DocStatus.ACCEPTED, DocStatus.DECLINED)) { "Backup has an unknown status" }
            require(doc.currency.matches(Regex("[A-Z]{3}"))) { "Backup has an invalid currency" }
            require(doc.discountBps in 0..10000 && doc.depositBps in 0..10000) {
                "Backup has an invalid discount or deposit" }
            require(doc.templateId in 0..2) { "Backup has an invalid template" }
            require(doc.syncUuid.isBlank() ||
                com.singhsec.forgebill.core.PaymentSecurity.isValidSyncUuid(doc.syncUuid)) {
                "Backup has an invalid syncUuid"
            }
            require(doc.paymentUrl.isBlank() ||
                com.singhsec.forgebill.core.PaymentSecurity.isValidPaymentUrl(doc.paymentUrl)) {
                "Backup has a disallowed paymentUrl"
            }
            require(doc.paymentLinkAmountCents >= 0) { "Backup has an invalid payment link amount" }
        }
        val externalEventIds = d.payments.map { it.externalEventId }.filter { it.isNotBlank() }
        require(externalEventIds.distinct().size == externalEventIds.size) {
            "Backup has duplicate external payment event ids"
        }
        for (l in d.lines) {
            require(l.qtyMilli >= 0 && l.rateCents >= 0) { "Backup has a negative line amount" }
            require(l.discountBps in 0..10000 && l.taxBps in 0..100000) {
                "Backup has an invalid line discount or tax" }
        }
        require(d.payments.all { it.amountCents > 0 }) { "Backup has an invalid payment" }
        require(d.expenses.all { it.amountCents >= 0 }) { "Backup has a negative expense" }
        require(d.mileage.all { it.milesMilli >= 0 && it.ratePerMileCents >= 0 }) {
            "Backup has invalid mileage" }
        require(d.time.all { it.accumulatedSeconds >= 0 && it.rateCents >= 0 }) {
            "Backup has an invalid time entry" }
        require(d.recurring.all { it.frequencyDays in 1..3660 }) {
            "Backup has an invalid recurring frequency" }
        require(d.catalog.all { it.rateCents >= 0 && it.taxBps in 0..100000 }) {
            "Backup has an invalid price-list item" }
        // Referential integrity + sane magnitudes: a backup that points at
        // records it does not contain, or carries values that would overflow
        // money math, is rejected whole rather than silently dropping rows.
        val clientIds = d.clients.map { it.id }.toSet()
        val docIds = d.docs.map { it.id }.toSet()
        val recurringIds = d.recurring.map { it.id }.toSet()
        require(d.clients.all { it.name.isNotBlank() }) { "Backup has a blank client" }
        require(d.catalog.all { it.name.isNotBlank() && it.rateCents <= 10_000_000_000L }) {
            "Backup has an invalid price-list item" }
        for (doc in d.docs) {
            require(doc.number.isNotBlank()) { "Backup has a document without a number" }
            require(doc.clientId == 0L || doc.clientId in clientIds) {
                "Backup document references a missing client" }
            require(doc.recurringId == 0L || doc.recurringId in recurringIds) {
                "Backup document references a missing recurring template" }
            require(doc.issueEpochDay in -200_000L..200_000L &&
                doc.dueEpochDay in -200_000L..200_000L &&
                (doc.dueEpochDay == 0L || doc.dueEpochDay >= doc.issueEpochDay)) {
                "Backup has invalid document dates" }
        }
        require(d.lines.all { it.docId in docIds &&
            it.qtyMilli <= 100_000_000L && it.rateCents <= 10_000_000_000L }) {
            "Backup has a line for a missing document or an oversized amount" }
        require(d.payments.all { it.docId in docIds && it.epochDay in -200_000L..200_000L &&
            it.amountCents <= 1_000_000_000_000_000L }) {
            "Backup has a payment for a missing document" }
        require(d.time.all { (it.clientId == 0L || it.clientId in clientIds) &&
            (it.billedDocId == 0L || it.billedDocId in docIds) &&
            it.startMs >= 0 && it.endMs >= 0 &&
            it.accumulatedSeconds <= 3_153_600_000L && it.rateCents <= 10_000_000_000L }) {
            "Backup has an invalid time entry" }
        require(d.expenses.all { it.epochDay in -200_000L..200_000L &&
            (it.clientId == 0L || it.clientId in clientIds) &&
            it.amountCents <= 1_000_000_000_000_000L }) {
            "Backup has an invalid expense" }
        require(d.mileage.all { it.epochDay in -200_000L..200_000L &&
            (it.clientId == 0L || it.clientId in clientIds) &&
            (it.billedDocId == 0L || it.billedDocId in docIds) &&
            it.milesMilli <= 1_000_000_000L && it.ratePerMileCents <= 1_000_000L }) {
            "Backup has invalid mileage" }
        require(d.recurring.all { it.label.isNotBlank() &&
            (it.clientId == 0L || it.clientId in clientIds) &&
            (it.templateDocId == 0L || it.templateDocId in docIds) &&
            it.nextEpochDay in -200_000L..200_000L }) {
            "Backup has an invalid recurring template" }
    }
}
