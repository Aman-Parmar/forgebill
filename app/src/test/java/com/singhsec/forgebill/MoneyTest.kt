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
        assertEquals(19000L, t.subtotalCents)
        // invoice discount 10% of 190 = 19; tax: 9.00 + 4.05 = 13.05
        assertEquals(1305L, t.taxCents)
        assertEquals(19000L - 1900L + 1305L, t.totalCents)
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

    @Test fun roundingHalfUp() {
        // 1 x $0.005 qty edge: 0.5 units at 1 cent = 0.5c -> 1c
        assertEquals(1L, Money.lineTotalCents(500, 1, 0))
        assertEquals(3L, Money.percentOf(25, 1000)) // 2.5c -> 3c
    }
}
