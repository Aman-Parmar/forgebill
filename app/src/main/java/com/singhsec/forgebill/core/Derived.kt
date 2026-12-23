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
    if (status == DocStatus.DRAFT || status == DocStatus.VOID || status == DocStatus.PAID) return status
    val bal = balanceCents(lines, payments)
    if (bal <= 0) return DocStatus.PAID
    if (dueEpochDay in 1 until today) return DocStatus.OVERDUE
    if (paidCents(payments) > 0) return DocStatus.PARTIAL
    return status
}

fun outstandingCents(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>, today: Long): Long =
    docs.filter { it.kind == DocKind.INVOICE }
        .filter { it.effectiveStatus(lines, payments, today) in
            setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE) }
        .sumOf { it.balanceCents(lines, payments).coerceAtLeast(0) }

fun overdueCents(docs: List<Document>, lines: List<LineItem>, payments: List<Payment>, today: Long): Long =
    docs.filter { it.effectiveStatus(lines, payments, today) == DocStatus.OVERDUE }
        .sumOf { it.balanceCents(lines, payments).coerceAtLeast(0) }

fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

fun qtyText(qtyMilli: Long): String {
    val whole = qtyMilli / 1000; val frac = qtyMilli % 1000
    return if (frac == 0L) whole.toString()
    else "$whole.${frac.toString().padStart(3, '0').trimEnd('0')}"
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
    val whole = bps / 100; val frac = bps % 100
    return if (frac == 0) "$whole" else "$whole.${frac.toString().padStart(2, '0').trimEnd('0')}"
}
