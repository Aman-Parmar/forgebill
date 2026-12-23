package com.singhsec.forgebill

import com.singhsec.forgebill.core.Aging
import com.singhsec.forgebill.core.AgingBucket
import com.singhsec.forgebill.core.InvoiceMath
import com.singhsec.forgebill.core.LineInput
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.Numbering
import com.singhsec.forgebill.core.TimerMath
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test fun parseAndFormat() {
        assertEquals(123456L, Money.parseToCents("1,234.56"))
        assertEquals(100L, Money.parseToCents("$1"))
        assertEquals(-250L, Money.parseToCents("-2.50"))
        assertEquals(null, Money.parseToCents("abc"))
        assertEquals("12.30", Money.formatPlain(1230))
    }

    @Test fun lineDiscount() {
        // 2.5 hrs at $80 = $200, 10% off = $180
        assertEquals(18000L, Money.lineTotalCents(2500, 8000, 1000))
    }

    @Test fun exclusiveTax() {
        val t = InvoiceMath.totals(listOf(LineInput(1000, 10000, taxBps = 825))) // $100 + 8.25%
        assertEquals(10000L, t.subtotalCents)
        assertEquals(825L, t.taxCents)
        assertEquals(10825L, t.totalCents)
    }

    @Test fun inclusiveTax() {
        val t = InvoiceMath.totals(listOf(LineInput(1000, 11000, taxBps = 1000, taxInclusive = true)))
        assertEquals(10000L, t.subtotalCents)
        assertEquals(1000L, t.taxCents)
        assertEquals(11000L, t.totalCents)
    }

    @Test fun multipleTaxRatesAndInvoiceDiscount() {
        val lines = listOf(
            LineInput(1000, 10000, taxBps = 1000),          // $100 @10%
            LineInput(2000, 5000, discountBps = 1000, taxBps = 500), // 2x$50 -10% = $90 @5%
        )
        val t = InvoiceMath.totals(lines, invoiceDiscountBps = 1000)
        // subtotal is pre-discount: 100 + 100; discount = 10 line + 19 invoice
        assertEquals(20000L, t.subtotalCents)
        assertEquals(2900L, t.discountCents)
        // tax on discounted bases: 9.00 + 4.05 = 13.05
        assertEquals(1305L, t.taxCents)
        assertEquals(18405L, t.totalCents)
        // rows foot, and tax-by-rate sums to total tax
        assertEquals(t.totalCents, t.subtotalCents - t.discountCents + t.taxCents)
        assertEquals(t.taxCents, t.taxByRateBps.values.sum())
    }

    @Test fun depositAndBalance() {
        assertEquals(2500L, InvoiceMath.depositDue(10000, 2500))
        assertEquals(6000L, InvoiceMath.balanceDue(10000, listOf(2500, 1500)))
        assertEquals(-500L, InvoiceMath.balanceDue(10000, listOf(10500)))
    }

    @Test fun numbering() {
        assertEquals("INV-0042", Numbering.format("INV-", 42, 4, 2026))
        assertEquals("2026-007", Numbering.format("{YYYY}-", 7, 3, 2026))
        assertEquals("EST-26-1", Numbering.format("EST-{YY}-", 1, 0, 2026))
    }

    @Test fun aging() {
        assertEquals(AgingBucket.CURRENT, Aging.bucket(100, 100))
        assertEquals(AgingBucket.DAYS_1_30, Aging.bucket(100, 130))
        assertEquals(AgingBucket.DAYS_31_60, Aging.bucket(100, 131))
        assertEquals(AgingBucket.DAYS_61_90, Aging.bucket(100, 190))
        assertEquals(AgingBucket.OVER_90, Aging.bucket(100, 191))
    }

    @Test fun timerRounding() {
        assertEquals(0L, TimerMath.billableMinutes(0, 15))
        assertEquals(15L, TimerMath.billableMinutes(60, 15))
        assertEquals(15L, TimerMath.billableMinutes(14 * 60, 15))
        assertEquals(30L, TimerMath.billableMinutes(16 * 60, 15))
        assertEquals(2000L, TimerMath.amountCents(15, 8000)) // 15min @ $80/hr
        assertEquals(3500L, TimerMath.mileageCents(50000, 70)) // 50mi @ $0.70
    }

    @Test fun inclusiveTaxWithInvoiceDiscount() {
        // $110 incl. 10% tax, then 10% invoice discount: base 100 -> 90,
        // tax 9, total 99. Rows foot.
        val t = InvoiceMath.totals(
            listOf(LineInput(1000, 11000, taxBps = 1000, taxInclusive = true)),
            invoiceDiscountBps = 1000)
        assertEquals(10000L, t.subtotalCents)
        assertEquals(1000L, t.discountCents)
        assertEquals(900L, t.taxCents)
        assertEquals(9900L, t.totalCents)
        assertEquals(t.taxCents, t.taxByRateBps.values.sum())
    }

    @Test fun mixedInclusiveExclusiveFooting() {
        val lines = listOf(
            LineInput(2500, 9500, discountBps = 500, taxBps = 825),
            LineInput(1000, 61240, taxBps = 825, taxInclusive = true),
            LineInput(3000, 3333, discountBps = 333, taxBps = 2000),
            LineInput(1000, 5000),
        )
        for (inv in listOf(0, 250, 1000, 10000)) {
            val t = InvoiceMath.totals(lines, inv)
            assertEquals("footing at $inv", t.totalCents,
                t.subtotalCents - t.discountCents + t.taxCents)
            assertEquals("byRate at $inv", t.taxCents, t.taxByRateBps.values.sum())
        }
    }

    @Test fun agingNoDueDate() {
        assertEquals(AgingBucket.CURRENT, Aging.bucket(0, 20000))
    }

    @Test fun billableText() {
        assertEquals("2.0", TimerMath.billableHoursText(120))
        assertEquals("1.25", TimerMath.billableHoursText(75))
        assertEquals("0.167", TimerMath.billableHoursText(10))
        assertEquals("0.1", TimerMath.billableHoursText(6))
        assertEquals("45m", TimerMath.durationText(45))
        assertEquals("1h 15m", TimerMath.durationText(75))
        assertEquals("2h", TimerMath.durationText(120))
    }

    @Test fun roundingHalfUp() {
        // 1 x $0.005 qty edge: 0.5 units at 1 cent = 0.5c -> 1c
        assertEquals(1L, Money.lineTotalCents(500, 1, 0))
        assertEquals(3L, Money.percentOf(25, 1000)) // 2.5c -> 3c
    }
}
