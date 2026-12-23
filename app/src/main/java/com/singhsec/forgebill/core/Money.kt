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
     * Per-line tax (each line may carry its own rate). Exclusive tax is added on
     * top of the discounted line amount; inclusive tax is extracted from it.
     * Invoice-level discount (bps) applies to the pre-tax subtotal and reduces
     * exclusive tax proportionally via recomputation on discounted lines.
     */
    fun totals(lines: List<LineInput>, invoiceDiscountBps: Int = 0): Totals {
        var subtotal = 0L
        var lineDiscounts = 0L
        var tax = 0L
        var exclusiveBase = 0L
        val byRate = mutableMapOf<Int, Long>()
        for (l in lines) {
            val gross = Money.lineTotalCents(l.qtyMilli, l.rateCents, 0)
            val net = Money.lineTotalCents(l.qtyMilli, l.rateCents, l.discountBps)
            lineDiscounts += gross - net
            if (l.taxInclusive) {
                val t = Money.taxInsideInclusive(net, l.taxBps)
                tax += t
                if (l.taxBps > 0) byRate[l.taxBps] = (byRate[l.taxBps] ?: 0) + t
                subtotal += net - t
                exclusiveBase += net // already includes its tax; total adds it as-is
            } else {
                subtotal += net
                exclusiveBase += net
                val t = Money.percentOf(net, l.taxBps)
                tax += t
                if (l.taxBps > 0) byRate[l.taxBps] = (byRate[l.taxBps] ?: 0) + t
            }
        }
        val invoiceDiscount = Money.percentOf(subtotal, invoiceDiscountBps)
        // Exclusive tax shrinks with invoice discount; inclusive tax is inside
        // amounts the client already agreed, so it does not.
        var taxReduction = 0L
        if (invoiceDiscountBps > 0) {
            for (l in lines) {
                if (!l.taxInclusive && l.taxBps > 0) {
                    val net = Money.lineTotalCents(l.qtyMilli, l.rateCents, l.discountBps)
                    val discounted = net - Money.percentOf(net, invoiceDiscountBps)
                    taxReduction += Money.percentOf(net, l.taxBps) - Money.percentOf(discounted, l.taxBps)
                }
            }
        }
        val finalTax = tax - taxReduction
        val total = exclusiveBase - invoiceDiscount + (finalTax - inclusiveTax(lines))
        return Totals(subtotal, lineDiscounts + invoiceDiscount, finalTax, total, byRate)
    }

    private fun inclusiveTax(lines: List<LineInput>): Long = lines
        .filter { it.taxInclusive }
        .sumOf { Money.taxInsideInclusive(Money.lineTotalCents(it.qtyMilli, it.rateCents, it.discountBps), it.taxBps) }

    fun balanceDue(totalCents: Long, paymentsCents: List<Long>): Long =
        totalCents - paymentsCents.sum()

    fun depositDue(totalCents: Long, depositBps: Int): Long = Money.percentOf(totalCents, depositBps)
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

    fun mileageCents(milesMilli: Long, ratePerMileCents: Long): Long =
        BigDecimal(milesMilli).multiply(BigDecimal(ratePerMileCents))
            .divide(BigDecimal(1000), 0, RoundingMode.HALF_UP).toLong()
}
