package com.singhsec.forgebill.core

import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Payment
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun todayEpochDay(): Long = LocalDate.now().toEpochDay()
fun formatDay(epochDay: Long): String =
    if (epochDay <= 0) "—" else LocalDate.ofEpochDay(epochDay)
        .format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
fun formatDayIso(epochDay: Long): String =
    if (epochDay <= 0) "" else LocalDate.ofEpochDay(epochDay).toString()

fun Document.totals(lines: List<LineItem>): Totals = InvoiceMath.totals(
    lines.filter { it.docId == id }.sortedBy { it.sortOrder }.map {
        LineInput(it.qtyMilli, it.rateCents, it.discountBps, it.taxBps, it.taxInclusive)
    }, discountBps
)

fun Document.paidCents(payments: List<Payment>): Long =
    payments.filter { it.docId == id }.sumOf { it.amountCents }

fun Document.balanceCents(lines: List<LineItem>, payments: List<Payment>): Long =
    totals(lines).totalCents - paidCents(payments)

/** Effective status: overdue/partial derived from due date + payments. */
fun Document.effectiveStatus(lines: List<LineItem>, payments: List<Payment>, today: Long): String {
    if (kind != DocKind.INVOICE) return status
    if (status == DocStatus.DRAFT || status == DocStatus.VOID) return status
    val bal = balanceCents(lines, payments)
    if (bal <= 0) return DocStatus.PAID
    // Stored PAID with money still owing (e.g. the payment was deleted, or the
    // total was edited up) must derive back to partial/overdue/sent below.
    if (dueEpochDay in 1 until today) return DocStatus.OVERDUE
    if (paidCents(payments) > 0) return DocStatus.PARTIAL
    // Stored PAID/PARTIAL/OVERDUE are derived states; with nothing paid and
    // not overdue the document is simply sent.
    return if (status == DocStatus.SENT) status else DocStatus.SENT
}

/** Outstanding in ONE currency — never sum across currencies. */
fun outstandingCents(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>, today: Long,
                     currency: String? = null): Long =
    docs.filter { it.kind == DocKind.INVOICE && (currency == null || it.currency == currency) }
        .filter { it.effectiveStatus(lines, payments, today) in
            setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE) }
        .sumOf { it.balanceCents(lines, payments).coerceAtLeast(0) }

fun overdueCents(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>, today: Long,
                 currency: String? = null): Long =
    docs.filter { (currency == null || it.currency == currency) &&
        it.effectiveStatus(lines, payments, today) == DocStatus.OVERDUE }
        .sumOf { it.balanceCents(lines, payments).coerceAtLeast(0) }

fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

fun qtyText(qtyMilli: Long): String {
    val sign = if (qtyMilli < 0) "-" else ""
    val abs = kotlin.math.abs(qtyMilli)
    val whole = abs / 1000; val frac = abs % 1000
    return if (frac == 0L) "$sign$whole"
    else "$sign$whole.${frac.toString().padStart(3, '0').trimEnd('0')}"
}

fun parseQtyMilli(input: String): Long? = try {
    val bd = java.math.BigDecimal(input.trim())
    bd.movePointRight(3).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
} catch (e: Exception) { null }

fun parsePercentBps(input: String): Int? = try {
    java.math.BigDecimal(input.trim().removeSuffix("%"))
        .movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).intValueExact()
} catch (e: Exception) { null }

fun bpsText(bps: Int): String {
    val sign = if (bps < 0) "-" else ""
    val abs = kotlin.math.abs(bps)
    val whole = abs / 100; val frac = abs % 100
    return if (frac == 0) "$sign$whole"
    else "$sign$whole.${frac.toString().padStart(2, '0').trimEnd('0')}"
}

/** Owed by one client: open invoices only, one currency only. */
fun clientOwedCents(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>,
                    today: Long, clientId: Long, currency: String): Long =
    docs.filter { it.kind == DocKind.INVOICE && it.clientId == clientId && it.currency == currency &&
        it.effectiveStatus(lines, payments, today) in
            setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE) }
        .sumOf { it.balanceCents(lines, payments).coerceAtLeast(0) }

/** Payments received this month on real (non-draft, non-void) invoices, one currency. */
fun paidThisMonthCents(docs: List<Document>, payments: List<Payment>,
                       monthStart: Long, today: Long, currency: String): Long {
    val ids = docs.filter { it.kind == DocKind.INVOICE && it.currency == currency &&
        it.status != DocStatus.VOID && it.status != DocStatus.DRAFT }
        .map { it.id }.toSet()
    return payments.filter { it.docId in ids && it.epochDay in monthStart..today }
        .sumOf { it.amountCents }
}

/** Documents list search + filter. Outstanding/overdue/paid are invoice-only. */
fun matchesDocumentFilter(doc: Document, lines: List<LineItem>, payments: List<Payment>,
                          today: Long, filter: String, query: String): Boolean {
    val status = doc.effectiveStatus(lines, payments, today)
    val matchesFilter = when (filter) {
        "Invoices" -> doc.kind == DocKind.INVOICE
        "Estimates" -> doc.kind == DocKind.ESTIMATE
        "Outstanding" -> doc.kind == DocKind.INVOICE &&
            status in setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE)
        "Overdue" -> doc.kind == DocKind.INVOICE && status == DocStatus.OVERDUE
        "Paid" -> doc.kind == DocKind.INVOICE && status == DocStatus.PAID
        "Drafts" -> status == DocStatus.DRAFT
        else -> true
    }
    val q = query.trim().lowercase()
    return matchesFilter && (q.isEmpty() || doc.number.lowercase().contains(q) ||
        doc.clientName.lowercase().contains(q) || doc.jobLabel.lowercase().contains(q))
}

/** Reminder selection (worker + tests share this). */
fun overdueInvoices(docs: List<Document>, lines: List<LineItem>,
                    payments: List<Payment>, today: Long): List<Document> =
    docs.filter { it.kind == DocKind.INVOICE &&
        it.effectiveStatus(lines, payments, today) == DocStatus.OVERDUE }

fun dueSoonInvoices(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>,
                    today: Long, daysBeforeDue: Int): List<Document> =
    docs.filter {
        it.kind == DocKind.INVOICE &&
            it.dueEpochDay in today..(today + daysBeforeDue.coerceAtLeast(0)) &&
            it.effectiveStatus(lines, payments, today) in
                setOf(DocStatus.SENT, DocStatus.PARTIAL) &&
            it.balanceCents(lines, payments) > 0
    }
