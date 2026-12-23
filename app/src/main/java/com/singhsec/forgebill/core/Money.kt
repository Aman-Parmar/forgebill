package com.singhsec.forgebill.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** All money is integer minor units (cents). Never Float/Double for money. */
object Money {
    fun parseToCents(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("$", "").replace("£", "").replace("€", "")
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2).longValueExact()
        } catch (e: Exception) { null }
    }

    fun format(cents: Long, currencyCode: String = "USD", locale: Locale = Locale.US): String {
        val fmt = NumberFormat.getCurrencyInstance(locale)
        try { fmt.currency = Currency.getInstance(currencyCode) } catch (e: Exception) { }
        return fmt.format(BigDecimal(cents).movePointLeft(2))
    }

    fun formatPlain(cents: Long): String =
        BigDecimal(cents).movePointLeft(2).setScale(2).toPlainString()

    /** qty is milli-units (1000 = 1.0) so fractional quantities stay exact. */
    fun lineTotalCents(qtyMilli: Long, rateCents: Long, discountBps: Int): Long {
        val gross = BigDecimal(qtyMilli).multiply(BigDecimal(rateCents))
            .divide(BigDecimal(1000), 0, RoundingMode.HALF_UP)
        val discount = gross.multiply(BigDecimal(discountBps))
            .divide(BigDecimal(10000), 0, RoundingMode.HALF_UP)
        return gross.subtract(discount).toLong()
    }

    fun percentOf(cents: Long, bps: Int): Long =
        BigDecimal(cents).multiply(BigDecimal(bps))
            .divide(BigDecimal(10000), 0, RoundingMode.HALF_UP).toLong()

    /** Tax contained inside a tax-inclusive amount. */
    fun taxInsideInclusive(inclusiveCents: Long, bps: Int): Long {
        if (bps <= 0) return 0
        val net = BigDecimal(inclusiveCents).multiply(BigDecimal(10000))
            .divide(BigDecimal(10000 + bps), 0, RoundingMode.HALF_UP)
        return inclusiveCents - net.toLong()
    }
}

data class TaxRate(val name: String, val bps: Int, val inclusive: Boolean = false)

data class LineInput(
    val qtyMilli: Long,
    val rateCents: Long,
    val discountBps: Int = 0,
    val taxBps: Int = 0,
    val taxInclusive: Boolean = false,
)

data class Totals(
    val subtotalCents: Long,
    val discountCents: Long,
    val taxCents: Long,
    val totalCents: Long,
    val taxByRateBps: Map<Int, Long>,
)

object InvoiceMath {
    /**
     * Totals semantics (the rows always foot: subtotal - discount + tax = total):
     * - subtotal = pre-tax value of lines BEFORE any discount. For tax-inclusive
     *   lines that is the gross amount minus the tax contained in it.
     * - discount = line discounts + invoice-level discount, both expressed
     *   pre-tax. The invoice discount % applies to each line's pre-tax base
     *   after its line discount, so tax (exclusive or inclusive) shrinks with it.
     * - taxByRateBps sums exactly to taxCents.
     * Rounding is per line, HALF_UP to the cent.
     */
    fun totals(lines: List<LineInput>, invoiceDiscountBps: Int = 0): Totals {
        val invBps = invoiceDiscountBps.coerceIn(0, 10000)
        var subtotal = 0L
        var discounts = 0L
        var tax = 0L
        var total = 0L
        val byRate = mutableMapOf<Int, Long>()
        for (l in lines) {
            val lineDiscBps = l.discountBps.coerceIn(0, 10000)
            val taxBps = l.taxBps.coerceAtLeast(0)
            val gross = Money.lineTotalCents(l.qtyMilli, l.rateCents, 0)
            val net = Money.lineTotalCents(l.qtyMilli, l.rateCents, lineDiscBps)
            val grossBase = if (l.taxInclusive) gross - Money.taxInsideInclusive(gross, taxBps) else gross
            val base = if (l.taxInclusive) net - Money.taxInsideInclusive(net, taxBps) else net
            val invoiceDisc = Money.percentOf(base, invBps)
            val discountedBase = base - invoiceDisc
            val lineTax = when {
                taxBps <= 0 -> 0L
                l.taxInclusive && invBps == 0 -> net - base // exact extraction
                else -> Money.percentOf(discountedBase, taxBps)
            }
            subtotal += grossBase
            discounts += (grossBase - base) + invoiceDisc
            tax += lineTax
            total += discountedBase + lineTax
            if (taxBps > 0) byRate[taxBps] = (byRate[taxBps] ?: 0) + lineTax
        }
        return Totals(subtotal, discounts, tax, total, byRate)
    }

    fun balanceDue(totalCents: Long, paymentsCents: List<Long>): Long =
        totalCents - paymentsCents.sum()

    fun depositDue(totalCents: Long, depositBps: Int): Long =
        Money.percentOf(totalCents, depositBps.coerceIn(0, 10000))
}

object Numbering {
    /** e.g. format("INV-", 42, 4) = "INV-0042". Year token: "{YYYY}" in prefix. */
    fun format(prefix: String, number: Long, pad: Int, year: Int): String {
        val p = prefix.replace("{YYYY}", year.toString()).replace("{YY}", (year % 100).toString().padStart(2, '0'))
        return p + number.toString().padStart(pad.coerceIn(0, 10), '0')
    }
}

enum class AgingBucket { CURRENT, DAYS_1_30, DAYS_31_60, DAYS_61_90, OVER_90 }

object Aging {
    fun bucket(dueEpochDay: Long, todayEpochDay: Long): AgingBucket {
        if (dueEpochDay <= 0) return AgingBucket.CURRENT // no due date set
        val overdue = todayEpochDay - dueEpochDay
        return when {
            overdue <= 0 -> AgingBucket.CURRENT
            overdue <= 30 -> AgingBucket.DAYS_1_30
            overdue <= 60 -> AgingBucket.DAYS_31_60
            overdue <= 90 -> AgingBucket.DAYS_61_90
            else -> AgingBucket.OVER_90
        }
    }
}

object TimerMath {
    /** Round elapsed minutes up to the billable increment (e.g. 15). 0 stays 0. */
    fun billableMinutes(elapsedSeconds: Long, incrementMinutes: Int): Long {
        if (elapsedSeconds <= 0) return 0
        val inc = incrementMinutes.coerceAtLeast(1).toLong()
        val minutes = (elapsedSeconds + 59) / 60
        return ((minutes + inc - 1) / inc) * inc
    }

    fun amountCents(billableMinutes: Long, hourlyRateCents: Long): Long =
        BigDecimal(billableMinutes).multiply(BigDecimal(hourlyRateCents))
            .divide(BigDecimal(60), 0, RoundingMode.HALF_UP).toLong()

    /** "2.0", "1.25", "0.167" — never a raw Double like 0.16666666666666666. */
    fun billableHoursText(billableMinutes: Long): String {
        val bd = BigDecimal(billableMinutes).divide(BigDecimal(60), 3, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        val text = bd.toPlainString()
        return if (text.contains('.')) text else "$text.0"
    }

    /** "45m", "1h 15m", "2h" for invoice line descriptions. */
    fun durationText(billableMinutes: Long): String {
        val h = billableMinutes / 60; val m = billableMinutes % 60
        return when {
            h == 0L -> "${m}m"
            m == 0L -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    /** Odometer difference wins; direct miles otherwise. Never negative. */
    fun drivenMilesMilli(startOdoMilli: Long, endOdoMilli: Long, milesMilli: Long): Long {
        val start = startOdoMilli.coerceAtLeast(0)
        val end = endOdoMilli.coerceAtLeast(0)
        return if (end > start) end - start else milesMilli.coerceAtLeast(0)
    }

    fun mileageCents(milesMilli: Long, ratePerMileCents: Long): Long =
        BigDecimal(milesMilli).multiply(BigDecimal(ratePerMileCents))
            .divide(BigDecimal(1000), 0, RoundingMode.HALF_UP).toLong()
}
