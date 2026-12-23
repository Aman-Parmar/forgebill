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
    private fun csvCell(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' }) '"' + s.replace("\"", "\"\"") + '"' else s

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
        recurring: List<Recurring>,
    ): String {
        val root = JSONObject()
        root.put("app", "HammerBill"); root.put("version", 1)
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
        root.put("clients", JSONArray(clients.map { JSONObject().apply {
            put("id", it.id); put("name", it.name); put("email", it.email)
            put("phone", it.phone); put("address", it.address); put("notes", it.notes)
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
        } }))
        root.put("timeEntries", JSONArray(time.map { JSONObject().apply {
            put("id", it.id); put("clientId", it.clientId); put("clientName", it.clientName)
            put("jobLabel", it.jobLabel); put("startMs", it.startMs); put("endMs", it.endMs)
            put("accumulatedSeconds", it.accumulatedSeconds); put("rateCents", it.rateCents)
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
    val clients: List<Client>, val catalog: List<CatalogItem>,
    val docs: List<Document>, val lines: List<LineItem>, val payments: List<Payment>,
    val time: List<TimeEntry>, val expenses: List<Expense>, val mileage: List<Mileage>,
    val recurring: List<Recurring>,
)

object Import {
    fun parse(json: String): ImportData {
        val root = JSONObject(json)
        require(root.optString("app") == "HammerBill") { "Not a HammerBill backup" }
        fun arr(key: String): List<JSONObject> {
            val a = root.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { a.getJSONObject(it) }
        }
        val p = root.optJSONObject("profile")
        return ImportData(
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
                it.optString("notes")) },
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
                jobLabel = it.optString("jobLabel")) },
            lines = arr("lines").map { LineItem(it.optLong("id"), it.optLong("docId"),
                it.optString("description"), it.optLong("qtyMilli", 1000), it.optLong("rateCents"),
                it.optInt("discountBps"), it.optInt("taxBps"), it.optString("taxName", "Tax"),
                it.optBoolean("taxInclusive"), it.optInt("sortOrder")) },
            payments = arr("payments").map { Payment(it.optLong("id"), it.optLong("docId"),
                it.optLong("amountCents"), it.optLong("epochDay"),
                it.optString("method", "Bank transfer"), it.optString("note")) },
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
    }
}
