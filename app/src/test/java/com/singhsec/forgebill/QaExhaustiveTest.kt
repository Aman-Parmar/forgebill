package com.singhsec.forgebill

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import com.singhsec.forgebill.core.Aging
import com.singhsec.forgebill.core.AgingBucket
import com.singhsec.forgebill.core.Entitlements
import com.singhsec.forgebill.core.InvoiceMath
import com.singhsec.forgebill.core.LineInput
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.Numbering
import com.singhsec.forgebill.core.Products
import com.singhsec.forgebill.core.TimerMath
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.bpsText
import com.singhsec.forgebill.core.clientOwedCents
import com.singhsec.forgebill.core.dueSoonInvoices
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.formatDayIso
import com.singhsec.forgebill.core.formatDuration
import com.singhsec.forgebill.core.matchesDocumentFilter
import com.singhsec.forgebill.core.outstandingCents
import com.singhsec.forgebill.core.overdueCents
import com.singhsec.forgebill.core.overdueInvoices
import com.singhsec.forgebill.core.paidThisMonthCents
import com.singhsec.forgebill.core.parsePercentBps
import com.singhsec.forgebill.core.parseQtyMilli
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.core.totals
import com.singhsec.forgebill.data.AppSettings
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.CatalogItem
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Expense
import com.singhsec.forgebill.data.Export
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.Import
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Mileage
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.Recurring
import com.singhsec.forgebill.data.SettingsStore
import com.singhsec.forgebill.data.TimeEntry
import com.singhsec.forgebill.pdf.PdfGenerator
import com.singhsec.forgebill.ui.AppState
import com.singhsec.forgebill.ui.AppViewModel
import com.singhsec.forgebill.ui.pdfShareIntent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate

/**
 * Exhaustive functional QA: every money/status/timer/export/import path that
 * can run on the JVM, plus Room and ViewModel behaviour. Hardware-only paths
 * (watch pairing, Play purchase, notifications, share sheet, printing) are
 * listed in the internal QA matrix, not claimed here.
 */
@RunWith(RobolectricTestRunner::class)
class QaExhaustiveTest {

    private fun doc(id: Long, kind: String = DocKind.INVOICE, status: String = DocStatus.SENT,
                    currency: String = "USD", issue: Long = 20000, due: Long = 20014,
                    clientId: Long = 1, clientName: String = "Client",
                    discountBps: Int = 0, depositBps: Int = 0) =
        Document(id = id, kind = kind, number = "INV-$id", clientId = clientId,
            clientName = clientName, status = status, issueEpochDay = issue,
            dueEpochDay = due, currency = currency, discountBps = discountBps,
            depositBps = depositBps)
    private fun line(docId: Long, cents: Long, id: Long = docId * 10) =
        LineItem(id = id, docId = docId, description = "Work", qtyMilli = 1000, rateCents = cents)

    // ---------- money parsing / formatting ----------
    @Test fun moneyParseEdges() {
        assertEquals(0L, Money.parseToCents("0"))
        assertEquals(0L, Money.parseToCents("0.004"))          // rounds down
        assertEquals(1L, Money.parseToCents("0.005"))          // HALF_UP
        assertEquals(1230L, Money.parseToCents(" 12.3 "))
        assertEquals(123456L, Money.parseToCents("£1,234.56"))
        assertEquals(100L, Money.parseToCents("€1"))
        assertEquals(-1L, Money.parseToCents("-0.005"))
        assertNull(Money.parseToCents(""))
        assertNull(Money.parseToCents("   "))
        assertNull(Money.parseToCents("12.34.56"))
        assertNull(Money.parseToCents("999999999999999999999")) // overflow -> null, no crash
        assertEquals("-12.30", Money.formatPlain(-1230))
        assertEquals("0.00", Money.formatPlain(0))
        assertTrue(Money.format(123456, "USD").contains("1,234.56"))
        assertTrue(Money.format(100, "ZZZ").contains("1"))     // bad currency falls back
        assertTrue(Money.format(-500, "EUR").contains("5"))
    }

    @Test fun qtyAndPercentParsing() {
        assertEquals(2500L, parseQtyMilli("2.5"))
        assertEquals(1L, parseQtyMilli("0.0005"))
        assertEquals(0L, parseQtyMilli("0.0004"))
        assertEquals(-1500L, parseQtyMilli("-1.5"))
        assertNull(parseQtyMilli("abc")); assertNull(parseQtyMilli(""))
        assertEquals(825, parsePercentBps("8.25"))
        assertEquals(825, parsePercentBps("8.25%"))
        assertEquals(0, parsePercentBps("0"))
        assertEquals(-500, parsePercentBps("-5"))
        assertNull(parsePercentBps("x"))
        assertEquals("2.5", qtyText(2500)); assertEquals("2", qtyText(2000))
        assertEquals("0.001", qtyText(1)); assertEquals("0", qtyText(0))
        assertEquals("8.25", bpsText(825)); assertEquals("8", bpsText(800))
        assertEquals("0.5", bpsText(50))
    }

    // ---------- invoice math ----------
    @Test fun totalsZeroAndEmpty() {
        val t = InvoiceMath.totals(emptyList())
        assertEquals(0L, t.totalCents); assertTrue(t.taxByRateBps.isEmpty())
        val z = InvoiceMath.totals(listOf(LineInput(0, 10000, taxBps = 1000)))
        assertEquals(0L, z.totalCents)
        val free = InvoiceMath.totals(listOf(LineInput(1000, 0, taxBps = 1000)))
        assertEquals(0L, free.totalCents)
    }

    @Test fun totalsFullDiscountAndClamps() {
        val full = InvoiceMath.totals(listOf(LineInput(1000, 10000, taxBps = 1000)), 10000)
        assertEquals(0L, full.totalCents); assertEquals(0L, full.taxCents)
        assertEquals(10000L, full.discountCents)
        // Out-of-range bps are clamped, never negative totals.
        val over = InvoiceMath.totals(listOf(LineInput(1000, 10000, discountBps = 99999)), 99999)
        assertEquals(0L, over.totalCents)
        val neg = InvoiceMath.totals(listOf(LineInput(1000, 10000, discountBps = -500, taxBps = -100)), -500)
        assertEquals(10000L, neg.totalCents); assertEquals(0L, neg.taxCents)
        assertEquals(0L, InvoiceMath.depositDue(10000, -100))
        assertEquals(10000L, InvoiceMath.depositDue(10000, 99999))
    }

    @Test fun totalsTaxByRateGrouping() {
        val lines = listOf(
            LineInput(1000, 10000, taxBps = 825),
            LineInput(1000, 10000, taxBps = 825),
            LineInput(1000, 10000, taxBps = 2000, taxInclusive = true),
            LineInput(1000, 10000), // no tax: no by-rate entry
        )
        val t = InvoiceMath.totals(lines)
        assertEquals(t.taxCents, t.taxByRateBps.values.sum())
        assertEquals(1650L, t.taxByRateBps[825])
        assertEquals(t.totalCents, t.subtotalCents - t.discountCents + t.taxCents)
    }

    @Test fun totalsHugeValuesNoOverflow() {
        // 100,000 units at $100,000,000 with 100% tax: exact, no wrap.
        val t = InvoiceMath.totals(listOf(
            LineInput(100_000_000, 10_000_000_000, taxBps = 10000)))
        assertEquals(1_000_000_000_000_000L, t.subtotalCents)
        assertEquals(2_000_000_000_000_000L, t.totalCents)
    }

    @Test fun totalsFootingSweep() {
        val lines = listOf(
            LineInput(333, 9999, discountBps = 333, taxBps = 825),
            LineInput(7777, 12345, discountBps = 1, taxBps = 2000, taxInclusive = true),
            LineInput(1, 1, taxBps = 500),
            LineInput(1000, 33333, discountBps = 9999, taxBps = 1),
        )
        for (inv in 0..10000 step 137) {
            val t = InvoiceMath.totals(lines, inv)
            assertEquals("footing $inv", t.totalCents,
                t.subtotalCents - t.discountCents + t.taxCents)
            assertEquals("byRate $inv", t.taxCents, t.taxByRateBps.values.sum())
            assertTrue(t.totalCents >= 0)
        }
    }

    @Test fun numberingEdges() {
        assertEquals("INV-1", Numbering.format("INV-", 1, 0, 2026))
        assertEquals("INV-12345", Numbering.format("INV-", 12345, 4, 2026)) // exceeds pad
        assertEquals("2026/26-001", Numbering.format("{YYYY}/{YY}-", 1, 3, 2026))
        assertEquals("INV-0000000001", Numbering.format("INV-", 1, 99, 2026)) // pad clamped
        assertEquals("INV-1", Numbering.format("INV-", 1, -3, 2026))
    }

    @Test fun agingBoundaries() {
        assertEquals(AgingBucket.CURRENT, Aging.bucket(100, 99))
        assertEquals(AgingBucket.DAYS_1_30, Aging.bucket(100, 101))
        assertEquals(AgingBucket.DAYS_31_60, Aging.bucket(100, 160))
        assertEquals(AgingBucket.DAYS_61_90, Aging.bucket(100, 161))
        assertEquals(AgingBucket.OVER_90, Aging.bucket(100, 10000))
        assertEquals(AgingBucket.CURRENT, Aging.bucket(-5, 20000))
    }

    // ---------- status derivation ----------
    @Test fun effectiveStatusMatrix() {
        val lines = listOf(line(1, 10000))
        fun st(status: String, paid: Long = 0, due: Long = 20014, today: Long = 20010,
               kind: String = DocKind.INVOICE) = doc(1, kind, status, due = due)
            .effectiveStatus(lines,
                if (paid == 0L) emptyList()
                else listOf(Payment(1, 1, paid, 20005)), today)
        assertEquals(DocStatus.DRAFT, st(DocStatus.DRAFT, due = 19999)) // draft never overdue
        assertEquals(DocStatus.VOID, st(DocStatus.VOID, paid = 10000))
        assertEquals(DocStatus.SENT, st(DocStatus.SENT))
        assertEquals(DocStatus.SENT, st(DocStatus.SENT, due = 20010, today = 20010)) // due today
        assertEquals(DocStatus.OVERDUE, st(DocStatus.SENT, due = 20009, today = 20010))
        assertEquals(DocStatus.PARTIAL, st(DocStatus.SENT, paid = 1))
        assertEquals(DocStatus.OVERDUE, st(DocStatus.SENT, paid = 1, due = 20009))
        assertEquals(DocStatus.PAID, st(DocStatus.SENT, paid = 10000))
        assertEquals(DocStatus.PAID, st(DocStatus.SENT, paid = 99999)) // overpay
        assertEquals(DocStatus.PAID, st(DocStatus.PAID, paid = 10000))
        assertEquals(DocStatus.PARTIAL, st(DocStatus.PAID, paid = 5000)) // PAID w/ balance
        assertEquals(DocStatus.SENT, st(DocStatus.PARTIAL))              // payment deleted
        assertEquals(DocStatus.SENT, st(DocStatus.OVERDUE))              // due moved out
        // Estimates keep their stored status verbatim.
        assertEquals(DocStatus.ACCEPTED, st(DocStatus.ACCEPTED, kind = DocKind.ESTIMATE))
        assertEquals(DocStatus.DECLINED, st(DocStatus.DECLINED, kind = DocKind.ESTIMATE))
        assertEquals(DocStatus.SENT, st(DocStatus.SENT, due = 19999, kind = DocKind.ESTIMATE))
        // Zero-total sent invoice derives PAID (nothing owing).
        assertEquals(DocStatus.PAID, doc(2).effectiveStatus(listOf(line(2, 0)), emptyList(), 20010))
    }

    @Test fun outstandingCrossCurrencyAndStatuses() {
        val docs = listOf(
            doc(1), doc(2, currency = "EUR"), doc(3, status = DocStatus.DRAFT),
            doc(4, status = DocStatus.VOID), doc(5, kind = DocKind.ESTIMATE),
            doc(6, due = 19999), doc(7, status = DocStatus.PAID),
        )
        val lines = docs.map { line(it.id, 10000) }
        val pays = listOf(Payment(1, 7, 4000, 20005)) // stored PAID, balance reappeared
        assertEquals(10000L + 10000L + 6000L,
            outstandingCents(docs, lines, pays, 20010, "USD"))
        assertEquals(10000L, outstandingCents(docs, lines, pays, 20010, "EUR"))
        assertEquals(10000L, overdueCents(docs, lines, pays, 20010, "USD"))
        assertEquals(0L, overdueCents(docs, lines, pays, 20010, "EUR"))
        // Overpaid invoice never contributes negative outstanding.
        val over = listOf(Payment(2, 1, 15000, 20005))
        assertEquals(20000L, outstandingCents(docs, lines, over, 20010, "USD")) // doc6 + doc7
    }

    @Test fun clientOwedAndPaidThisMonth() {
        val docs = listOf(
            doc(1), doc(2, status = DocStatus.DRAFT), doc(3, status = DocStatus.VOID),
            doc(4, currency = "EUR"), doc(5, clientId = 2), doc(6, kind = DocKind.ESTIMATE),
        )
        val lines = docs.map { line(it.id, 10000) }
        assertEquals(10000L, clientOwedCents(docs, lines, emptyList(), 20010, 1, "USD"))
        assertEquals(10000L, clientOwedCents(docs, lines, emptyList(), 20010, 1, "EUR"))
        val pays = listOf(
            Payment(1, 1, 5000, 20005), Payment(2, 2, 5000, 20005), // draft: excluded
            Payment(3, 3, 5000, 20005),                              // void: excluded
            Payment(4, 4, 5000, 20005),                              // EUR: excluded
            Payment(5, 1, 5000, 19900),                              // last month
            Payment(6, 1, 5000, 20020),                              // future
            Payment(7, 6, 5000, 20005),                              // estimate
        )
        assertEquals(5000L, paidThisMonthCents(docs, pays, 20000, 20010, "USD"))
    }

    @Test fun documentFilterAndSearch() {
        val inv = doc(1); val est = doc(2, kind = DocKind.ESTIMATE)
        val paid = doc(3); val draft = doc(4, status = DocStatus.DRAFT)
        val lines = listOf(line(1, 10000), line(2, 10000), line(3, 10000), line(4, 10000))
        val pays = listOf(Payment(1, 3, 10000, 20005))
        fun m(d: Document, f: String, q: String = "") =
            matchesDocumentFilter(d, lines, pays, 20010, f, q)
        assertTrue(m(inv, "All")); assertTrue(m(est, "Estimates")); assertFalse(m(est, "Invoices"))
        assertTrue(m(inv, "Outstanding")); assertFalse(m(est, "Outstanding")) // sent estimate
        assertFalse(m(paid, "Outstanding")); assertTrue(m(paid, "Paid"))
        assertTrue(m(draft, "Drafts")); assertFalse(m(inv, "Overdue"))
        assertTrue(m(inv, "All", "inv-1")); assertTrue(m(inv, "All", " CLIENT "))
        assertFalse(m(inv, "All", "nope"))
    }

    @Test fun reminderSelection() {
        val docs = listOf(
            doc(1, due = 20009),                       // overdue
            doc(2, status = DocStatus.PAID, due = 20009), // stored PAID w/ balance: overdue
            doc(3, due = 20010),                       // due today
            doc(4, due = 20013),                       // due in 3
            doc(5, due = 20014),                       // due in 4
            doc(6, status = DocStatus.DRAFT, due = 20009),
            doc(7, kind = DocKind.ESTIMATE, due = 20009),
        )
        val lines = docs.map { line(it.id, 10000) }
        assertEquals(listOf(1L, 2L),
            overdueInvoices(docs, lines, emptyList(), 20010).map { it.id })
        assertEquals(listOf(3L, 4L),
            dueSoonInvoices(docs, lines, emptyList(), 20010, 3).map { it.id })
        assertEquals(listOf(3L),
            dueSoonInvoices(docs, lines, emptyList(), 20010, 0).map { it.id })
        // Fully paid due-soon invoice is not reminded.
        val pays = listOf(Payment(1, 3, 10000, 20005))
        assertEquals(listOf(4L),
            dueSoonInvoices(docs, lines, pays, 20010, 3).map { it.id })
    }

    @Test fun dateAndDurationFormatting() {
        assertEquals("—", formatDay(0)); assertEquals("", formatDayIso(0))
        assertEquals("2026-12-23", formatDayIso(LocalDate.of(2026, 12, 23).toEpochDay()))
        assertEquals("00:00", formatDuration(0)); assertEquals("00:00", formatDuration(-5))
        assertEquals("01:05", formatDuration(65)); assertEquals("25:00:00", formatDuration(90000))
    }

    // ---------- timer ----------
    @Test fun timerMathEdges() {
        assertEquals(0L, TimerMath.billableMinutes(-100, 15))
        assertEquals(1L, TimerMath.billableMinutes(1, 1))
        assertEquals(6L, TimerMath.billableMinutes(61, 6))
        assertEquals(15L, TimerMath.billableMinutes(900, 15))
        assertEquals(30L, TimerMath.billableMinutes(901, 15))
        assertEquals(60L, TimerMath.billableMinutes(3600, 0)) // increment clamped to 1
        assertEquals(1250L, TimerMath.amountCents(10, 7500))
        assertEquals(0L, TimerMath.amountCents(0, 7500))
        assertEquals("0m", TimerMath.durationText(0))
        assertEquals(70L, TimerMath.mileageCents(1000, 70))
        assertEquals(18400L, TimerMath.drivenMilesMilli(1000000, 1018400, 0))
        assertEquals(5000L, TimerMath.drivenMilesMilli(1000, 1000, 5000))
        assertEquals(0L, TimerMath.drivenMilesMilli(-100, 0, -5))
        assertEquals(0L, TimerMath.drivenMilesMilli(2000, 1000, 0))
        assertEquals(0L, TimerMath.mileageCents(0, 70))
    }

    @Test fun timerTransitionsOvernightAndProcessDeath() {
        val start = 1_700_000_000_000L
        var e = TimeEntry(id = 1, startMs = start, runningSinceMs = start, rateCents = 7500)
        // Overnight: 26h later still exact (epoch math, no DST issues).
        assertEquals(26 * 3600L, e.elapsedSeconds(start + 26 * 3600_000L))
        // Process death: only the persisted fields survive; copy = reloaded row.
        val reloaded = e.copy()
        assertEquals(3600L, reloaded.elapsedSeconds(start + 3600_000L))
        // Pause, double-pause, resume, double-resume (watch bug), stop.
        e = e.paused(start + 3600_000L)
        assertEquals(3600L, e.accumulatedSeconds); assertFalse(e.isRunning)
        assertEquals(e, e.paused(start + 7200_000L))
        e = e.resumed(start + 7200_000L)
        val again = e.resumed(start + 7300_000L)
        assertEquals(e.runningSinceMs, again.runningSinceMs) // segment not reset
        assertEquals(3700L, again.elapsedSeconds(start + 7300_000L))
        e = again.stopped(start + 10800_000L)
        assertEquals(7200L, e.accumulatedSeconds); assertFalse(e.isOpen)
        assertEquals(e, e.stopped(start + 20000_000L))       // double stop no-op
        assertEquals(e, e.resumed(start + 20000_000L))       // closed stays closed
        // Clock moved backwards: segment clamps to 0, accumulated kept.
        val back = TimeEntry(id = 2, startMs = start, runningSinceMs = start,
            accumulatedSeconds = 600)
        assertEquals(600L, back.elapsedSeconds(start - 3600_000L))
    }

    @Test fun timeToInvoiceAmountExactness() {
        // 10 billable minutes at $75/hr = $12.50 exactly (qty 1 x amount line).
        val billable = TimerMath.billableMinutes(9 * 60 + 30, 1)
        assertEquals(10L, billable)
        assertEquals(1250L, TimerMath.amountCents(billable, 7500))
        val t = InvoiceMath.totals(listOf(LineInput(1000, 1250)))
        assertEquals(1250L, t.totalCents)
    }

    // ---------- entitlements ----------
    @Test fun entitlementBoundariesAndProducts() {
        assertTrue(Entitlements.canCreateInvoice(false, 0))
        assertTrue(Entitlements.canCreateInvoice(false, 2))
        assertFalse(Entitlements.canCreateInvoice(false, 3))
        assertFalse(Entitlements.canCreateInvoice(false, 99))
        assertTrue(Entitlements.canAddClient(false, 4))
        assertFalse(Entitlements.canAddClient(false, 5))
        assertFalse(Entitlements.canUseTemplate(false, 2))
        assertFalse(Entitlements.canUseTemplate(false, -1))
        assertFalse(Entitlements.canUseProFeature(false))
        assertTrue(Entitlements.canUseProFeature(true))
        assertEquals(listOf("hammerbill_pro_monthly", "hammerbill_pro_annual"),
            Products.SUBSCRIPTIONS)
        assertEquals(3, Products.ALL.size)
        assertTrue(Products.LIFETIME in Products.ALL)
    }

    @Test fun freeLimitCountsIssueMonth() {
        val jan = LocalDate.of(2026, 1, 15).toEpochDay()
        val feb = LocalDate.of(2026, 2, 15).toEpochDay()
        val docs = (1L..3L).map { doc(it, issue = jan + it) } +
            listOf(doc(4, issue = feb), doc(5, kind = DocKind.ESTIMATE, issue = jan),
                doc(6, status = DocStatus.VOID, issue = jan))
        val state = AppState(documents = docs)
        assertEquals(3, state.invoicesInMonthOf(jan))
        assertEquals(1, state.invoicesInMonthOf(feb))
        assertFalse(Entitlements.canCreateInvoice(false, state.invoicesInMonthOf(jan)))
        assertTrue(Entitlements.canCreateInvoice(false, state.invoicesInMonthOf(feb)))
    }

    // ---------- CSV ----------
    @Test fun csvAllExports() {
        val d = doc(1, clientName = "=2+5, \"quoted\"\nline")
        val lines = listOf(line(1, 10000))
        val pays = listOf(Payment(1, 1, 15000, 20005, method = "@SUM(A1)", note = " +cmd"))
        val csv = Export.invoicesCsv(listOf(d), lines, pays)
        assertTrue(csv.startsWith("Number,Kind,Client,Status"))
        assertTrue(csv.contains("'=2+5"))                    // formula neutralized
        assertTrue(csv.contains("\"\"quoted\"\""))            // quotes doubled
        assertTrue(csv.contains(",-50.00,"))                 // negative balance stays numeric
        assertFalse(csv.contains("'-50.00"))
        val pcsv = Export.paymentsCsv(pays, listOf(d))
        assertTrue(pcsv.contains("'@SUM(A1)"))
        assertTrue(pcsv.contains("' +cmd"))                  // leading-space formula
        assertTrue(pcsv.contains("150.00"))
        val ecsv = Export.expensesCsv(listOf(
            Expense(1, 20005, 1234, "Fuel", "-vendor", notes = "a\rb")))
        assertTrue(ecsv.contains("'-vendor"))
        assertTrue(ecsv.contains("\"a\rb\""))                // CR quoted, row intact
        assertEquals(2, ecsv.count { it == '\n' }) // header + one row
        // Empty exports are header-only.
        assertEquals(1, Export.invoicesCsv(emptyList(), emptyList(), emptyList())
            .trim().lines().size)
        assertEquals(1, Export.expensesCsv(emptyList()).trim().lines().size)
        assertEquals(1, Export.paymentsCsv(emptyList(), emptyList()).trim().lines().size)
        // Orphan payment exports with blank invoice/client, amount kept.
        val orphan = Export.paymentsCsv(listOf(Payment(9, 99, 100, 20005)), emptyList())
        assertTrue(orphan.contains("1.00"))
    }

    // ---------- backup round-trip + import validation ----------
    private fun fullBackup(): String {
        val profile = BusinessProfile(name = "Biz", currency = "GBP",
            nextInvoiceNumber = 42, nextEstimateNumber = 7, defaultTaxBps = 2000)
        val clients = listOf(Client(1, "Acme", "a@b.example"))
        val catalog = listOf(CatalogItem(1, "Call-out", rateCents = 12500, taxBps = 2000))
        val docs = listOf(doc(1), doc(2, kind = DocKind.ESTIMATE, status = DocStatus.SENT))
        val lines = listOf(line(1, 10000), line(2, 5000))
        val pays = listOf(Payment(1, 1, 4000, 20005))
        val time = listOf(
            TimeEntry(1, 1, "Acme", "Job", startMs = 1000, endMs = 2000,
                accumulatedSeconds = 3600, rateCents = 7500, billedDocId = 1),
            TimeEntry(2, 1, "Acme", "Open", startMs = System.currentTimeMillis() - 600_000,
                runningSinceMs = System.currentTimeMillis() - 600_000, rateCents = 7500),
        )
        val expenses = listOf(Expense(1, 20005, 1234, "Fuel", "Garage", clientId = 1))
        val mileage = listOf(Mileage(1, 20005, 1, "Acme", "Job", milesMilli = 18400,
            ratePerMileCents = 70, billedDocId = 1))
        val recurring = listOf(Recurring(1, "Retainer", 1, 1, 30, 20030, true))
        val settings = AppSettings(onboarded = true, themeMode = "dark",
            timerIncrementMinutes = 6, hourlyRateCents = 9500, mileageRateCents = 65,
            reminderDaysBeforeDue = 5, remindersEnabled = true)
        return Export.backupJson(profile, clients, catalog, docs, lines, pays, time,
            expenses, mileage, recurring, settings)
    }

    @Test fun backupRoundTrip() {
        val data = Import.parse(fullBackup())
        assertEquals("Biz", data.profile?.name)
        assertEquals("GBP", data.profile?.currency)
        assertEquals(42L, data.profile?.nextInvoiceNumber)
        assertEquals(1, data.clients.size); assertEquals(1, data.catalog.size)
        assertEquals(2, data.docs.size); assertEquals(2, data.lines.size)
        assertEquals(1, data.payments.size); assertEquals(2, data.time.size)
        assertEquals(1, data.expenses.size); assertEquals(1, data.mileage.size)
        assertEquals(1, data.recurring.size)
        assertEquals("dark", data.settings?.themeMode)
        assertEquals(6, data.settings?.timerIncrementMinutes)
        assertTrue(data.settings?.remindersEnabled == true)
        assertTrue(data.settings?.onboarded == true)
        // Open timer is closed at export with its running segment kept.
        val open = data.time.first { it.id == 2L }
        assertTrue(open.endMs > 0); assertTrue(open.accumulatedSeconds >= 590)
        assertEquals(0L, open.runningSinceMs)
    }

    @Test fun importRejectsCorruptAndWrongSchema() {
        fun bad(json: String) {
            try { Import.parse(json); fail("should reject: $json") }
            catch (e: Exception) { /* rejected whole */ }
        }
        bad(""); bad("not json"); bad("{"); bad("[]"); bad("{}")
        bad("""{"app":"Other"}""")
        bad("""{"app":"HammerBill","version":2}""")
        bad("""{"app":"HammerBill","version":"1"}""")
        bad("""{"app":"HammerBill","clients":"nope"}""")        // wrong type, not empty import
        bad("""{"app":"HammerBill","profile":"nope"}""")
        bad("""{"app":"HammerBill","settings":[1]}""")
        bad("""{"app":"HammerBill","clients":[42]}""")
        bad(fullBackup().dropLast(50))                          // truncated
        // Referential integrity.
        bad("""{"app":"HammerBill","lines":[{"id":1,"docId":99,"description":"x"}]}""")
        bad("""{"app":"HammerBill","payments":[{"id":1,"docId":99,"amountCents":100,"epochDay":1}]}""")
        bad("""{"app":"HammerBill","documents":[{"id":1,"number":"INV-1","clientId":99,
            "kind":"INVOICE","status":"SENT","currency":"USD"}]}""")
        bad("""{"app":"HammerBill","recurring":[{"id":1,"label":"x","templateDocId":99,
            "frequencyDays":30}]}""")
        bad("""{"app":"HammerBill","timeEntries":[{"id":1,"billedDocId":99}]}""")
        // Oversized / invalid values.
        bad("""{"app":"HammerBill","documents":[{"id":1,"number":"INV-1","kind":"INVOICE",
            "status":"SENT","currency":"USD"}],
            "lines":[{"id":1,"docId":1,"description":"x","qtyMilli":999999999999,
            "rateCents":999999999999}]}""")
        bad("""{"app":"HammerBill","clients":[{"id":1,"name":"  "}]}""")
        bad("""{"app":"HammerBill","documents":[{"id":1,"number":"","kind":"INVOICE",
            "status":"SENT","currency":"USD"}]}""")
        bad("""{"app":"HammerBill","documents":[{"id":1,"number":"INV-1","kind":"INVOICE",
            "status":"SENT","currency":"usd"}]}""")
        bad("""{"app":"HammerBill","documents":[{"id":1,"number":"INV-1","kind":"INVOICE",
            "status":"SENT","currency":"USD","issueEpochDay":20010,"dueEpochDay":20000}]}""")
        bad("""{"app":"HammerBill","expenses":[{"id":1,"epochDay":1,"amountCents":-1}]}""")
        bad("""{"app":"HammerBill","mileage":[{"id":1,"epochDay":1,"milesMilli":-5}]}""")
        // Minimal + settings defaults: reminders NOT silently enabled.
        val ok = Import.parse("""{"app":"HammerBill","settings":{}}""")
        assertEquals(false, ok.settings?.remindersEnabled)
        assertEquals("system", ok.settings?.themeMode)
        val clamped = Import.parse("""{"app":"HammerBill","settings":
            {"themeMode":"neon","timerIncrementMinutes":9999,"hourlyRateCents":-5,
             "reminderDaysBeforeDue":999}}""")
        assertEquals("system", clamped.settings?.themeMode)
        assertEquals(240, clamped.settings?.timerIncrementMinutes)
        assertEquals(0L, clamped.settings?.hourlyRateCents)
        assertEquals(60, clamped.settings?.reminderDaysBeforeDue)
    }

    // ---------- Room DAO ----------
    @Test fun roomCrudAndQueries() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(ctx, HammerBillDatabase::class.java)
            .allowMainThreadQueries().build()
        val dao = db.dao()
        assertNull(dao.profileOnce())
        dao.saveProfile(BusinessProfile(name = "Biz"))
        assertEquals("Biz", dao.profileOnce()?.name)
        val c1 = dao.insertClient(Client(name = "Zeta"))
        val c2 = dao.insertClient(Client(name = "Alpha"))
        assertEquals(listOf("Alpha", "Zeta"), dao.clients().first().map { it.name })
        dao.updateClient(Client(id = c1, name = "Zeta 2"))
        assertEquals("Zeta 2", dao.clients().first().first { it.id == c1 }.name)
        val cat = dao.insertCatalog(CatalogItem(name = "Fee", rateCents = 100))
        dao.updateCatalog(CatalogItem(id = cat, name = "Fee 2", rateCents = 200))
        assertEquals(200L, dao.catalog().first().single().rateCents)
        val d1 = dao.insertDocument(doc(0, issue = 20005))
        val d2 = dao.insertDocument(doc(0, kind = DocKind.ESTIMATE, issue = 20006))
        dao.insertLine(line(d1, 10000, id = 0))
        assertEquals(1, dao.linesFor(d1).size)
        assertEquals(1, dao.invoiceCountBetween(20000, 20010))
        assertEquals(listOf(d1), dao.openInvoices().map { it.id })
        // Stored PAID with balance must reach the reminder worker.
        dao.updateDocument(dao.document(d1)!!.copy(status = DocStatus.PAID))
        assertEquals(listOf(d1), dao.openInvoices().map { it.id })
        val p1 = dao.insertPayment(Payment(docId = d1, amountCents = 100, epochDay = 20006))
        assertEquals(1, dao.payments().first().size)
        dao.deletePayment(Payment(id = p1, docId = d1, amountCents = 100, epochDay = 20006))
        assertTrue(dao.payments().first().isEmpty())
        val t1 = dao.insertTime(TimeEntry(clientId = c2, startMs = 1000, runningSinceMs = 1000))
        assertEquals(t1, dao.openTimeEntry()?.id)
        dao.updateTime(dao.openTimeEntry()!!.stopped(2000))
        assertNull(dao.openTimeEntry())
        val e1 = dao.insertExpense(Expense(epochDay = 20005, amountCents = 500))
        dao.updateExpense(Expense(id = e1, epochDay = 20005, amountCents = 600))
        assertEquals(600L, dao.expenses().first().single().amountCents)
        val m1 = dao.insertMileage(Mileage(epochDay = 20005, milesMilli = 1000, billedDocId = d1))
        val r1 = dao.insertRecurring(Recurring(label = "R", templateDocId = d1,
            frequencyDays = 30, nextEpochDay = 20010, active = true))
        assertEquals(listOf(r1), dao.dueRecurring(20010).map { it.id })
        assertTrue(dao.dueRecurring(20009).isEmpty())
        dao.clearBilledMileage(d1); dao.clearRecurringTemplate(d1)
        assertEquals(0L, dao.mileage().first().single().billedDocId)
        assertEquals(0L, dao.recurring().first().single().templateDocId)
        dao.deleteExpense(dao.expenses().first().single())
        dao.deleteMileage(dao.mileage().first().single())
        dao.deleteRecurring(dao.recurring().first().single())
        dao.deleteCatalog(dao.catalog().first().single())
        dao.deleteClient(Client(id = c2, name = "Alpha"))
        dao.deleteLines(d1); dao.deleteDocument(dao.document(d1)!!)
        assertEquals(listOf(d2), dao.documents().first().map { it.id })
        db.close()
    }

    @Test fun settingsStoreRoundTrip() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val store = SettingsStore(ctx)
        store.update(AppSettings(onboarded = true, themeMode = "dark",
            timerIncrementMinutes = 6, hourlyRateCents = 12345, mileageRateCents = 65,
            reminderDaysBeforeDue = 5, remindersEnabled = true))
        val s = store.settings.first()
        assertTrue(s.onboarded); assertEquals("dark", s.themeMode)
        assertEquals(6, s.timerIncrementMinutes); assertEquals(12345L, s.hourlyRateCents)
        assertEquals(65L, s.mileageRateCents); assertEquals(5, s.reminderDaysBeforeDue)
        assertTrue(s.remindersEnabled)
    }

    // ---------- PDF + share intent ----------
    @Test fun pdfLogicPaginationFooterAndSafeFilename() {
        // PdfDocument itself cannot render under Robolectric (shadow is
        // closed); byte-level PDF output is device-only in the matrix.
        assertEquals("INV-1.pdf", PdfGenerator.safeFileName("../../INV-1"))
        assertEquals("document.pdf", PdfGenerator.safeFileName("..."))
        assertEquals("document.pdf", PdfGenerator.safeFileName(""))
        assertEquals("INV-2026-001.pdf", PdfGenerator.safeFileName("INV-2026-001"))
        assertFalse(PdfGenerator.safeFileName("a/b\\c").contains("/"))
        // Pagination: empty -> one page; every line exactly once, in order.
        assertEquals(listOf(emptyList<LineItem>()), PdfGenerator.paginate(emptyList()))
        val many = (1..60).map { LineItem(id = it.toLong(), docId = 1,
            description = "Line $it " + "long description ".repeat(6),
            qtyMilli = 1000, rateCents = 1000, taxBps = 825, sortOrder = it) }
        val pages = PdfGenerator.paginate(many)
        assertTrue(pages.size > 1)
        assertEquals(many, pages.flatten())
        assertTrue(pages.all { it.isNotEmpty() })
        val one = PdfGenerator.paginate(many.take(1))
        assertEquals(1, one.size)
        // Footer: payment/notes/terms all present, long text wrapped.
        val profile = BusinessProfile(name = "Biz",
            paymentInstructions = (1..200).joinToString(" ") { "pay" })
        val footer = PdfGenerator.footerLines(profile,
            doc(1).copy(notes = "a note", terms = "some terms"))
        assertTrue(footer.any { it.text == "PAYMENT" })
        assertTrue(footer.any { it.text == "a note" })
        assertTrue(footer.any { it.text == "TERMS" })
        assertTrue(footer.size > 10) // flows to extra pages in generate()
        assertTrue(PdfGenerator.footerLines(BusinessProfile(), doc(1)).isEmpty())
    }

    @Test fun shareIntentShape() {
        val uri = Uri.parse("content://com.singhsec.forgebill.fileprovider/shared/INV-1.pdf")
        val inv = pdfShareIntent(uri, false, "INV-1", "Acme", "Biz", "$100.00", "Jan 1, 2027")
        assertEquals(Intent.ACTION_SEND, inv.action)
        assertEquals("application/pdf", inv.type)
        assertEquals(uri, inv.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertTrue(inv.getStringExtra(Intent.EXTRA_SUBJECT)!!.contains("Invoice INV-1"))
        assertTrue(inv.getStringExtra(Intent.EXTRA_TEXT)!!.contains("due Jan 1, 2027"))
        assertTrue(inv.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val est = pdfShareIntent(uri, true, "EST-1", "Acme", "", "$50.00", "Jan 1, 2027")
        assertTrue(est.getStringExtra(Intent.EXTRA_SUBJECT)!!.contains("from HammerBill"))
        assertFalse(est.getStringExtra(Intent.EXTRA_TEXT)!!.contains("due"))
    }

    // ---------- ViewModel end-to-end (in-memory state over real Room file) ----------
    private fun waitFor(what: String, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (cond()) return
            Thread.sleep(25)
        }
        fail("timed out waiting for $what")
    }

    private fun freshViewModel(): AppViewModel {
        val app = RuntimeEnvironment.getApplication() as Application
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            HammerBillDatabase.get(app).clearAllTables()
            SettingsStore(app).update(AppSettings())
        }
        app.getSharedPreferences("hammerbill_billing", 0).edit()
            .putBoolean("is_pro", false).commit()
        return AppViewModel(app)
    }

    @Test fun viewModelDocumentLifecycle() {
        val vm = freshViewModel()
        waitFor("loaded") { vm.state.value.loaded && vm.state.value.settingsLoaded }
        val actions = vm.actions(null)
        var savedId = 0L
        actions.saveDocument(doc(0, status = DocStatus.DRAFT).copy(number = ""),
            listOf(line(0, 10000, id = 0))) { savedId = it }
        waitFor("invoice saved") { savedId != 0L && vm.state.value.documents.size == 1 }
        val first = vm.state.value.documents.single()
        assertEquals("INV-0001", first.number)
        assertEquals(10000L, first.totals(vm.state.value.lines).totalCents)
        // Estimate numbering is its own counter.
        var estId = 0L
        actions.saveDocument(doc(0, kind = DocKind.ESTIMATE, status = DocStatus.DRAFT).copy(number = ""),
            listOf(line(0, 5000, id = 0))) { estId = it }
        waitFor("estimate saved") { estId != 0L &&
            vm.state.value.documents.any { it.id == estId } }
        assertEquals("EST-0001",
            vm.state.value.documents.first { it.id == estId }.number)
        // Duplicate: new number, draft, lines copied, payments not copied.
        actions.recordPayment(Payment(docId = first.id, amountCents = 4000, epochDay = 20005))
        waitFor("payment") { vm.state.value.payments.size == 1 }
        var dupId = 0L
        actions.duplicateDocument(first) { dupId = it }
        waitFor("duplicate") { dupId != 0L &&
            vm.state.value.documents.any { it.id == dupId } }
        val dup = vm.state.value.documents.first { it.id == dupId }
        assertEquals("INV-0002", dup.number)
        assertEquals(DocStatus.DRAFT, dup.status)
        assertEquals(10000L, dup.balanceCents(vm.state.value.lines, vm.state.value.payments))
        // Convert estimate: invoice created, estimate marked accepted.
        var convId = 0L
        val est = vm.state.value.documents.first { it.id == estId }
        actions.convertEstimate(est) { convId = it }
        waitFor("converted") { convId != 0L &&
            vm.state.value.documents.any { it.id == convId } &&
            vm.state.value.documents.first { it.id == estId }.status == DocStatus.ACCEPTED }
        val conv = vm.state.value.documents.first { it.id == convId }
        assertEquals(DocKind.INVOICE, conv.kind); assertEquals("INV-0003", conv.number)
        assertEquals(DocStatus.ACCEPTED,
            vm.state.value.documents.first { it.id == estId }.status)
        // Converting an invoice is a no-op.
        var bogus = 0L
        actions.convertEstimate(conv) { bogus = it }
        Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0L, bogus)
        // Status + payment delete re-derives.
        actions.setDocStatus(first, DocStatus.PAID)
        waitFor("paid status") {
            vm.state.value.documents.first { it.id == first.id }.status == DocStatus.PAID }
        assertEquals(DocStatus.PARTIAL, vm.state.value.documents
            .first { it.id == first.id }
            .effectiveStatus(vm.state.value.lines, vm.state.value.payments, 20010))
        // Delete cascades lines+payments.
        actions.deleteDocument(first)
        waitFor("deleted") { vm.state.value.documents.none { it.id == first.id } }
        assertTrue(vm.state.value.lines.none { it.docId == first.id })
        assertTrue(vm.state.value.payments.none { it.docId == first.id })
    }

    @Test fun viewModelTimerTimeAndMileageBilling() {
        val vm = freshViewModel()
        waitFor("loaded") { vm.state.value.loaded }
        val actions = vm.actions(null)
        actions.startTimer(0, "Acme", "Job")
        waitFor("timer open") { vm.state.value.openEntry != null }
        actions.startTimer(0, "Other", "Second") // already open: no-op
        Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, vm.state.value.timeEntries.count { it.isOpen })
        val open = vm.state.value.openEntry!!
        actions.pauseTimer(open)
        waitFor("paused") { vm.state.value.openEntry?.isRunning == false }
        actions.resumeTimer(vm.state.value.openEntry!!)
        waitFor("resumed") { vm.state.value.openEntry?.isRunning == true }
        actions.stopTimer(vm.state.value.openEntry!!)
        waitFor("stopped") { vm.state.value.openEntry == null }
        // Manual finished entry -> invoice, exact amount, marked billed.
        actions.saveTimeEntry(TimeEntry(clientName = "Acme", jobLabel = "Survey",
            startMs = 1000, endMs = 2000, accumulatedSeconds = 47 * 60, rateCents = 9500))
        waitFor("entry saved") { vm.state.value.timeEntries.size == 2 }
        val entry = vm.state.value.timeEntries.first { it.jobLabel == "Survey" }
        var invId = 0L
        // Empty / already-billed / open selections mint nothing.
        actions.addTimeToInvoice(emptyList()) { invId = -1 }
        actions.addTimeToInvoice(listOf(entry.copy(billedDocId = 99))) { invId = -2 }
        Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0L, invId); assertTrue(vm.state.value.documents.isEmpty())
        actions.addTimeToInvoice(listOf(entry, entry)) { invId = it } // dupes deduped
        waitFor("time invoiced") { invId > 0 &&
            vm.state.value.documents.any { it.id == invId } &&
            vm.state.value.linesFor(invId).isNotEmpty() }
        val inv = vm.state.value.documents.single()
        // 47 min at 15-min increment = 60 billable min at $95 = $95.00.
        assertEquals(9500L, inv.totals(vm.state.value.lines).totalCents)
        waitFor("entry billed") { vm.state.value.timeEntries
            .first { it.id == entry.id }.billedDocId == inv.id }
        // Mileage -> invoice: 18.4 mi at $0.70 = $12.88.
        actions.saveMileage(Mileage(epochDay = 20005, clientName = "Acme",
            jobLabel = "Trip", milesMilli = 18400, ratePerMileCents = 70))
        waitFor("mileage saved") { vm.state.value.mileage.size == 1 }
        var mInvId = 0L
        actions.addMileageToInvoice(vm.state.value.mileage) { mInvId = it }
        waitFor("mileage invoiced") { mInvId > 0 &&
            vm.state.value.documents.any { it.id == mInvId } &&
            vm.state.value.linesFor(mInvId).isNotEmpty() }
        assertEquals(1288L, vm.state.value.documents.first { it.id == mInvId }
            .totals(vm.state.value.lines).totalCents)
        // Deleting that invoice unbills the trip again.
        actions.deleteDocument(vm.state.value.documents.first { it.id == mInvId })
        waitFor("unbilled") { vm.state.value.mileage.single().billedDocId == 0L }
    }

    @Test fun viewModelRecurringAndImportAtomicity() {
        val vm = freshViewModel()
        waitFor("loaded") { vm.state.value.loaded }
        val actions = vm.actions(null)
        var tplId = 0L
        actions.saveDocument(doc(0, status = DocStatus.SENT).copy(number = ""),
            listOf(line(0, 30000, id = 0))) { tplId = it }
        waitFor("template") { tplId != 0L }
        actions.saveRecurring(Recurring(label = "Retainer", templateDocId = tplId,
            frequencyDays = 30, nextEpochDay = 20010))
        waitFor("recurring") { vm.state.value.recurring.size == 1 }
        var issuedId = 0L
        actions.issueRecurring(vm.state.value.recurring.single()) { issuedId = it }
        waitFor("issued") { issuedId != 0L &&
            vm.state.value.documents.any { it.id == issuedId } }
        val issued = vm.state.value.documents.first { it.id == issuedId }
        assertEquals(DocStatus.DRAFT, issued.status)
        assertEquals(30000L, issued.totals(vm.state.value.lines).totalCents)
        waitFor("recurring advanced") {
            vm.state.value.recurring.single().nextEpochDay > 20010 }
        // Corrupt import changes nothing.
        val before = vm.state.value.documents.size
        var msg = ""
        actions.importBackup("{not json") { msg = it }
        waitFor("import failed msg") { msg.startsWith("Import failed") }
        assertEquals(before, vm.state.value.documents.size)
        // Orphan-referencing import is rejected whole (atomicity).
        msg = ""
        actions.importBackup(
            """{"app":"HammerBill","version":1,
               "documents":[{"id":5,"number":"INV-9","kind":"INVOICE","status":"SENT",
                 "currency":"USD","issueEpochDay":20000,"dueEpochDay":20014}],
               "lines":[{"id":5,"docId":99,"description":"x","qtyMilli":1000,
                 "rateCents":100}]}""") { msg = it }
        waitFor("orphan rejected") { msg.startsWith("Import failed") }
        assertEquals(before, vm.state.value.documents.size)
        // Valid backup imports with remapped ids; existing records untouched.
        msg = ""
        actions.importBackup(fullBackup()) { msg = it }
        waitFor("import ok") { msg.startsWith("Backup imported") }
        assertEquals(before + 2, vm.state.value.documents.size)
        assertEquals(1, vm.state.value.clients.size)
assertTrue(vm.state.value.profile.nextInvoiceNumber >= 42L)
        // Pro lapse never locks records: free user edits a Pro-template doc,
        // template falls back to Classic but data + export stay available.
        val proDoc = vm.state.value.documents.first().copy(templateId = 2)
        var editedId = 0L
        actions.saveDocument(proDoc, vm.state.value.linesFor(proDoc.id)) { editedId = it }
        waitFor("edited") { editedId != 0L &&
            vm.state.value.documents.firstOrNull { it.id == proDoc.id }?.templateId == 0 }
        assertFalse(vm.state.value.isPro)
        assertEquals(0, vm.state.value.documents.first { it.id == proDoc.id }.templateId)
        val csv = Export.invoicesCsv(vm.state.value.documents, vm.state.value.lines,
            vm.state.value.payments)
        assertTrue(csv.contains(proDoc.number))
        assertNotNull(Export.backupJson(vm.state.value.profile, vm.state.value.clients,
            vm.state.value.catalog, vm.state.value.documents, vm.state.value.lines,
            vm.state.value.payments, vm.state.value.timeEntries, vm.state.value.expenses,
            vm.state.value.mileage, vm.state.value.recurring, vm.state.value.settings))
    }

    @Test fun viewModelClientsCatalogExpensesCrud() {
        val vm = freshViewModel()
        waitFor("loaded") { vm.state.value.loaded }
        val actions = vm.actions(null)
        actions.saveClient(Client(name = "Acme", email = "a@b.example"))
        actions.saveCatalog(CatalogItem(name = "Fee", rateCents = 12500))
        actions.saveExpense(Expense(epochDay = 20005, amountCents = 500, vendor = "Garage"))
        waitFor("crud saved") { vm.state.value.clients.size == 1 &&
            vm.state.value.catalog.size == 1 && vm.state.value.expenses.size == 1 }
        actions.saveClient(vm.state.value.clients.single().copy(name = "Acme 2"))
        actions.saveCatalog(vm.state.value.catalog.single().copy(rateCents = 15000))
        actions.saveExpense(vm.state.value.expenses.single().copy(amountCents = 700))
        waitFor("crud edited") { vm.state.value.clients.single().name == "Acme 2" &&
            vm.state.value.catalog.single().rateCents == 15000L &&
            vm.state.value.expenses.single().amountCents == 700L }
        actions.deleteClient(vm.state.value.clients.single())
        actions.deleteCatalog(vm.state.value.catalog.single())
        actions.deleteExpense(vm.state.value.expenses.single())
        waitFor("crud deleted") { vm.state.value.clients.isEmpty() &&
            vm.state.value.catalog.isEmpty() && vm.state.value.expenses.isEmpty() }
        // Profile + settings persist through actions.
        actions.saveProfile(vm.state.value.profile.copy(name = "Biz", currency = "EUR"))
        actions.saveSettings(vm.state.value.settings.copy(themeMode = "dark",
            onboarded = true))
        waitFor("profile/settings") { vm.state.value.profile.currency == "EUR" &&
            vm.state.value.settings.themeMode == "dark" && vm.state.value.settings.onboarded }
    }
}
