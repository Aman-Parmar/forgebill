package com.singhsec.forgebill

import com.singhsec.forgebill.core.bpsText
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Export
import com.singhsec.forgebill.data.Import
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Payment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QaCoreTest {

    @Test fun storedPaidWithBalanceDerivesBack() {
        val doc = Document(id = 1, kind = DocKind.INVOICE, status = DocStatus.PAID,
            issueEpochDay = 100, dueEpochDay = 200)
        val lines = listOf(LineItem(id = 1, docId = 1, description = "Work",
            qtyMilli = 1000, rateCents = 10000))
        // Payment deleted after marking paid: balance owing again.
        assertEquals(DocStatus.SENT, doc.effectiveStatus(lines, emptyList(), 150))
        assertEquals(DocStatus.OVERDUE, doc.effectiveStatus(lines, emptyList(), 201))
        val part = listOf(Payment(id = 1, docId = 1, amountCents = 4000, epochDay = 120))
        assertEquals(DocStatus.PARTIAL, doc.effectiveStatus(lines, part, 150))
        val full = listOf(Payment(id = 1, docId = 1, amountCents = 10000, epochDay = 120))
        assertEquals(DocStatus.PAID, doc.effectiveStatus(lines, full, 150))
        val over = listOf(Payment(id = 1, docId = 1, amountCents = 11000, epochDay = 120))
        assertEquals(DocStatus.PAID, doc.effectiveStatus(lines, over, 150))
    }

    @Test fun negativeQtyAndBpsText() {
        assertEquals("-1.5", qtyText(-1500))
        assertEquals("-0.25", qtyText(-250))
        assertEquals("-8.25", bpsText(-825))
    }

    @Test fun csvFormulaInjectionNeutralized() {
        val doc = Document(id = 1, kind = DocKind.INVOICE, number = "INV-1",
            clientName = "=cmd|calc", issueEpochDay = 20000, dueEpochDay = 20014)
        val csv = Export.invoicesCsv(listOf(doc), emptyList(), emptyList())
        assertTrue(csv.contains("'=cmd|calc"))
    }

    @Test fun importRejectsDuplicateIdsAndBadRanges() {
        fun expectFail(json: String) {
            try { Import.parse(json); fail("expected import to reject: $json") }
            catch (e: IllegalArgumentException) { /* expected */ }
        }
        expectFail("""{"app":"HammerBill","clients":[
            {"id":1,"name":"A"},{"id":1,"name":"B"}]}""")
        expectFail("""{"app":"HammerBill","documents":[
            {"id":1,"kind":"INVOICE","status":"SENT","currency":"USD",
             "discountBps":20000}]}""")
        expectFail("""{"app":"HammerBill","documents":[
            {"id":1,"kind":"INVOICE","status":"BOGUS","currency":"USD"}]}""")
        expectFail("""{"app":"HammerBill","payments":[
            {"id":1,"docId":1,"amountCents":-500,"epochDay":1}]}""")
        expectFail("""{"app":"HammerBill","recurring":[
            {"id":1,"label":"x","frequencyDays":0}]}""")
        // A minimal valid backup still parses.
        val ok = Import.parse("""{"app":"HammerBill","clients":[{"id":1,"name":"A"}],
            "settings":{"timerIncrementMinutes":6,"hourlyRateCents":9500}}""")
        assertEquals(1, ok.clients.size)
        assertEquals(6, ok.settings?.timerIncrementMinutes)
    }
}
