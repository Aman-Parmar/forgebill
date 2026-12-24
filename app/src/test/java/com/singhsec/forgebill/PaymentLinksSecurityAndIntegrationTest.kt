package com.singhsec.forgebill

import android.app.Application
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.singhsec.forgebill.core.Entitlements
import com.singhsec.forgebill.core.PaymentSecurity
import com.singhsec.forgebill.core.QrCodeGenerator
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.CredentialStore
import com.singhsec.forgebill.data.DeviceCredentials
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Export
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.Import
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.PaymentCredentialStore
import com.singhsec.forgebill.data.PaymentLinkState
import com.singhsec.forgebill.payments.HttpTransport
import com.singhsec.forgebill.payments.HttpTransportResponse
import com.singhsec.forgebill.payments.PaymentReconciler
import com.singhsec.forgebill.payments.PaymentRelayClient
import com.singhsec.forgebill.payments.PaymentSyncEvent
import com.singhsec.forgebill.payments.PaymentSyncWorker
import com.singhsec.forgebill.payments.ReconcileOutcome
import com.singhsec.forgebill.payments.RelayException
import com.singhsec.forgebill.pdf.PdfGenerator
import com.singhsec.forgebill.ui.pdfShareIntent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class PaymentLinksSecurityAndIntegrationTest {

    private fun newDb(): HammerBillDatabase = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        HammerBillDatabase::class.java,
    ).allowMainThreadQueries().build()

    private class FakeCredStore(
        private var creds: DeviceCredentials = DeviceCredentials(
            deviceId = "11111111-1111-4111-8111-111111111111",
            deviceToken = "a".repeat(64),
        ),
    ) : CredentialStore {
        override fun getOrCreate(): DeviceCredentials = creds
        override fun reset(): DeviceCredentials = creds
    }

    // ---------- Entitlements & URL / Input Security ----------

    @Test fun proGatingRulesForOnlinePayments() {
        assertFalse(Entitlements.canUseOnlinePayments(false, isDebugBuild = false))
        assertTrue(Entitlements.canUseOnlinePayments(true, isDebugBuild = false))
        assertTrue(Entitlements.canUseOnlinePayments(false, isDebugBuild = true))
        assertFalse(Entitlements.canCreatePaymentLink(false, DocKind.INVOICE, DocStatus.SENT, 1000, isDebugBuild = false))
        assertTrue(Entitlements.canCreatePaymentLink(false, DocKind.INVOICE, DocStatus.SENT, 1000, isDebugBuild = true))
        assertFalse(Entitlements.canCreatePaymentLink(false, DocKind.ESTIMATE, DocStatus.SENT, 1000, isDebugBuild = true))
        assertFalse(Entitlements.canCreatePaymentLink(true, DocKind.ESTIMATE, DocStatus.SENT, 1000), isDebugBuild = false))
        assertFalse(Entitlements.canCreatePaymentLink(true, DocKind.INVOICE, DocStatus.VOID, 1000), isDebugBuild = false))
        assertFalse(Entitlements.canCreatePaymentLink(true, DocKind.INVOICE, DocStatus.SENT, 0), isDebugBuild = false))
        assertTrue(Entitlements.canCreatePaymentLink(true, DocKind.INVOICE, DocStatus.SENT, 1000), isDebugBuild = false))
    }

    @Test fun paymentUrlAndRelayValidationRejectsAttacks() {
        assertTrue(PaymentSecurity.isValidPaymentUrl("https://checkout.stripe.com/c/pay/cs_123"))
        assertTrue(PaymentSecurity.isValidPaymentUrl("https://buy.stripe.com/test_abc"))
        assertFalse(PaymentSecurity.isValidPaymentUrl("http://checkout.stripe.com/c/pay/cs_123"))
        assertFalse(PaymentSecurity.isValidPaymentUrl("javascript:alert(1)"))
        assertFalse(PaymentSecurity.isValidPaymentUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(PaymentSecurity.isValidPaymentUrl("https://checkout.stripe.com.evil.com/pay"))
        assertFalse(PaymentSecurity.isValidPaymentUrl("https://user:pass@checkout.stripe.com/pay"))
        assertFalse(PaymentSecurity.isValidPaymentUrl("https://checkout.stripe.com/pay\nInjected"))

        assertTrue(PaymentSecurity.isValidRelayBaseUrl("https://relay.forgebill.singhsec.com"))
        assertFalse(PaymentSecurity.isValidRelayBaseUrl("http://relay.forgebill.singhsec.com"))
        assertFalse(PaymentSecurity.isValidRelayBaseUrl("https://user@relay.example.com"))
        assertFalse(PaymentSecurity.isValidRelayBaseUrl("https://relay.example.com?foo=bar"))
        assertFalse(PaymentSecurity.isValidRelayBaseUrl("ftp://relay.example.com"))

        assertEquals("Invoice INV 1042", PaymentSecurity.sanitizeCheckoutDescription("INV\r\n1042"))
    }

    @Test fun importRejectsTamperedPaymentUrlsAndDuplicateExternalEvents() {
        fun expectRejected(json: String) {
            try {
                Import.parse(json)
                fail("Expected Import.parse to reject: $json")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
        expectRejected(
            """{"app":"HammerBill","documents":[{"id":1,"kind":"INVOICE","number":"INV-1",
               "status":"SENT","currency":"USD","paymentUrl":"https://evil.example/pay"}]}"""
        )
        expectRejected(
            """{"app":"HammerBill","documents":[{"id":1,"kind":"INVOICE","number":"INV-1",
               "status":"SENT","currency":"USD","syncUuid":"not-a-uuid"}]}"""
        )
        expectRejected(
            """{"app":"HammerBill","documents":[{"id":1,"kind":"INVOICE","number":"INV-1",
               "status":"SENT","currency":"USD"}],
               "payments":[
                 {"id":1,"docId":1,"amountCents":100,"epochDay":1,"externalEventId":"evt_dup"},
                 {"id":2,"docId":1,"amountCents":100,"epochDay":1,"externalEventId":"evt_dup"}
               ]}"""
        )

        val valid = Import.parse(
            """{"app":"HammerBill","documents":[{"id":1,"kind":"INVOICE","number":"INV-1",
               "status":"SENT","currency":"USD",
               "syncUuid":"11111111-1111-4111-8111-111111111111",
               "paymentUrl":"https://checkout.stripe.com/c/pay/cs_ok",
               "paymentLinkState":"ACTIVE","paymentLinkAmountCents":5000,
               "paymentLinkCurrency":"USD"}],
               "payments":[{"id":1,"docId":1,"amountCents":5000,"epochDay":20000,
               "method":"Stripe","externalEventId":"evt_ok_1","provider":"stripe"}]}"""
        )
        assertEquals("https://checkout.stripe.com/c/pay/cs_ok", valid.docs.single().paymentUrl)
        assertEquals("evt_ok_1", valid.payments.single().externalEventId)
    }

    @Test fun credentialStoreGeneratesHighEntropyAndNeverAppearsInBackup() {
        val app = RuntimeEnvironment.getApplication()
        val store = PaymentCredentialStore(app)
        val creds = store.getOrCreate()
        assertTrue(PaymentSecurity.isValidSyncUuid(creds.deviceId))
        assertTrue(creds.deviceToken.length >= 64)
        assertEquals(creds, store.getOrCreate())

        val backup = Export.backupJson(
            BusinessProfile(name = "Test"),
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), null,
        )
        assertFalse(backup.contains(creds.deviceToken))
        assertFalse(backup.contains(creds.deviceId))
    }

    @Test fun relayClientRejectsDisallowedUrlsFromMaliciousRelay() = runBlocking {
        val maliciousTransport = HttpTransport { _, url, _, _ ->
            when {
                url.endsWith("/v1/devices/register") -> HttpTransportResponse(201, """{"registered":true}""")
                url.endsWith("/v1/payment-links") -> HttpTransportResponse(
                    200,
                    """{"sessionId":"cs_1","paymentUrl":"https://evil-phish.example/pay","amountCents":1000,"currency":"USD"}""",
                )
                url.endsWith("/v1/connect/start") -> HttpTransportResponse(
                    200,
                    """{"authorizeUrl":"javascript:alert(1)"}""",
                )
                else -> HttpTransportResponse(404, "{}")
            }
        }
        val client = PaymentRelayClient(FakeCredStore(), maliciousTransport)
        try {
            client.createPaymentLink(
                "https://relay.example.com",
                "11111111-1111-4111-8111-111111111111",
                "INV-1",
                "USD",
                1000,
                "k1",
            )
            fail("Expected RelayException for disallowed payment URL")
        } catch (e: RelayException) {
            assertEquals(502, e.statusCode)
        }
        try {
            client.startStripeConnect("https://relay.example.com")
            fail("Expected RelayException for disallowed OAuth URL")
        } catch (e: RelayException) {
            assertEquals(502, e.statusCode)
        }
    }

    // ---------- Reconciliation Edge Cases & Room Migration ----------

    @Test fun fullPaymentPartialPaymentIdempotencyAndStaleLink() = runBlocking {
        val db = newDb()
        try {
            val dao = db.dao()
            val syncUuid = UUID.randomUUID().toString()
            val docId = dao.insertDocument(
                Document(
                    kind = DocKind.INVOICE,
                    number = "INV-100",
                    status = DocStatus.SENT,
                    issueEpochDay = 20000,
                    dueEpochDay = 20014,
                    currency = "USD",
                    syncUuid = syncUuid,
                    paymentUrl = "https://checkout.stripe.com/c/pay/cs_100",
                    paymentSessionId = "cs_100",
                    paymentLinkState = PaymentLinkState.ACTIVE,
                    paymentLinkAmountCents = 10000,
                    paymentLinkCurrency = "USD",
                )
            )
            dao.insertLine(LineItem(docId = docId, description = "Service", qtyMilli = 1000, rateCents = 10000))

            // 1. Partial payment ($40 on $100 invoice) -> PARTIAL, old $100 link invalidated as STALE.
            val partial = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_part_1", "payment_succeeded", syncUuid, "INV-100", 4000, "USD", "pi_1", 20002),
                todayEpochDay = 20002,
            )
            assertTrue(partial is ReconcileOutcome.AppliedPayment)
            val afterPartial = dao.document(docId)!!
            assertEquals(DocStatus.PARTIAL, afterPartial.status)
            assertEquals(PaymentLinkState.STALE, afterPartial.paymentLinkState)
            assertEquals("", afterPartial.paymentUrl)

            // 2. Duplicate delivery of same eventId -> Duplicate, no double credit.
            val dup = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_part_1", "payment_succeeded", syncUuid, "INV-100", 4000, "USD", "pi_1", 20002),
                todayEpochDay = 20002,
            )
            assertEquals(ReconcileOutcome.Duplicate, dup)
            assertEquals(1, dao.paymentsForDoc(docId).size)

            // 3. Remaining $60 paid -> PAID and paymentLinkState = PAID.
            val full = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_rest_2", "payment_succeeded", syncUuid, "INV-100", 6000, "USD", "pi_2", 20003),
                todayEpochDay = 20003,
            )
            assertTrue(full is ReconcileOutcome.AppliedPayment)
            val afterFull = dao.document(docId)!!
            assertEquals(DocStatus.PAID, afterFull.status)
            assertEquals(PaymentLinkState.PAID, afterFull.paymentLinkState)
            assertEquals(0L, afterFull.balanceCents(dao.linesFor(docId), dao.paymentsForDoc(docId)))
        } finally {
            db.close()
        }
    }

    @Test fun currencyMismatchVoidedInvoiceRefundAndSessionExpiryEdgeCases() = runBlocking {
        val db = newDb()
        try {
            val dao = db.dao()
            val usdUuid = UUID.randomUUID().toString()
            val usdDocId = dao.insertDocument(
                Document(
                    kind = DocKind.INVOICE, number = "INV-201", status = DocStatus.SENT,
                    issueEpochDay = 20000, dueEpochDay = 20014, currency = "USD",
                    syncUuid = usdUuid, paymentUrl = "https://checkout.stripe.com/c/pay/cs_201",
                    paymentSessionId = "cs_201", paymentLinkState = PaymentLinkState.ACTIVE,
                    paymentLinkAmountCents = 5000, paymentLinkCurrency = "USD",
                )
            )
            dao.insertLine(LineItem(docId = usdDocId, description = "Work", qtyMilli = 1000, rateCents = 5000))

            // Currency mismatch must NOT insert payment or mark paid.
            val mismatch = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_eur", "payment_succeeded", usdUuid, "INV-201", 5000, "EUR", "pi_eur", 20001),
            )
            assertTrue(mismatch is ReconcileOutcome.AlertRecorded)
            assertEquals(0, dao.paymentsForDoc(usdDocId).size)
            assertEquals(DocStatus.SENT, dao.document(usdDocId)!!.status)
            assertTrue(dao.document(usdDocId)!!.paymentSyncAlert.contains("Currency mismatch"))

            // Session expired clears link cleanly.
            val expired = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_exp", "session_expired", usdUuid, "INV-201", 0, "USD", "cs_201", 20001),
            )
            assertEquals(ReconcileOutcome.ExpiredLink, expired)
            assertEquals(PaymentLinkState.EXPIRED, dao.document(usdDocId)!!.paymentLinkState)
            assertEquals("", dao.document(usdDocId)!!.paymentUrl)

            // Refund event records alert without inserting negative payment.
            val refund = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_ref", "payment_refunded", usdUuid, "INV-201", 2500, "USD", "pi_1", 20002),
            )
            assertTrue(refund is ReconcileOutcome.AlertRecorded)
            assertTrue(dao.document(usdDocId)!!.paymentSyncAlert.contains("refund", ignoreCase = true))

            // Voided invoice paid late stays VOID and alerts user.
            val voidUuid = UUID.randomUUID().toString()
            val voidDocId = dao.insertDocument(
                Document(
                    kind = DocKind.INVOICE, number = "INV-202", status = DocStatus.VOID,
                    issueEpochDay = 20000, dueEpochDay = 20014, currency = "USD", syncUuid = voidUuid,
                )
            )
            dao.insertLine(LineItem(docId = voidDocId, description = "Work", qtyMilli = 1000, rateCents = 5000))
            val voidPaid = PaymentReconciler.reconcile(
                db,
                PaymentSyncEvent("evt_void", "payment_succeeded", voidUuid, "INV-202", 5000, "USD", "pi_v", 20002),
            )
            assertTrue(voidPaid is ReconcileOutcome.AlertRecorded)
            assertEquals(DocStatus.VOID, dao.document(voidDocId)!!.status)
            assertEquals(0, dao.paymentsForDoc(voidDocId).size)
        } finally {
            db.close()
        }
    }

    @Test fun editingInvoiceInvalidatesStalePaymentLink() {
        val doc = Document(
            id = 1, kind = DocKind.INVOICE, status = DocStatus.SENT, currency = "USD",
            paymentUrl = "https://checkout.stripe.com/c/pay/cs_1",
            paymentLinkState = PaymentLinkState.ACTIVE,
            paymentLinkAmountCents = 10000, paymentLinkCurrency = "USD",
        )
        // Same balance & currency -> stays active.
        val unchanged = PaymentReconciler.invalidateStaleLinkIfNeeded(doc, 10000)
        assertEquals(PaymentLinkState.ACTIVE, unchanged.paymentLinkState)
        assertEquals("https://checkout.stripe.com/c/pay/cs_1", unchanged.paymentUrl)

        // Edited amount -> invalidated as STALE.
        val edited = PaymentReconciler.invalidateStaleLinkIfNeeded(doc, 12500)
        assertEquals(PaymentLinkState.STALE, edited.paymentLinkState)
        assertEquals("", edited.paymentUrl)

        // Voided -> cleared.
        val voided = PaymentReconciler.invalidateStaleLinkIfNeeded(doc.copy(status = DocStatus.VOID), 10000)
        assertEquals(PaymentLinkState.NONE, voided.paymentLinkState)
        assertEquals("", voided.paymentUrl)
    }

    @Test fun roomMigration1To2PreservesExistingData() {
        val ctx = RuntimeEnvironment.getApplication()
        val dbName = "migration_test_${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS business_profile (id INTEGER NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL, phone TEXT NOT NULL, address TEXT NOT NULL, taxId TEXT NOT NULL, logoPath TEXT NOT NULL, currency TEXT NOT NULL, invoicePrefix TEXT NOT NULL, estimatePrefix TEXT NOT NULL, numberPad INTEGER NOT NULL, nextInvoiceNumber INTEGER NOT NULL, nextEstimateNumber INTEGER NOT NULL, defaultTaxName TEXT NOT NULL, defaultTaxBps INTEGER NOT NULL, taxInclusive INTEGER NOT NULL, paymentInstructions TEXT NOT NULL, defaultTerms TEXT NOT NULL, defaultNotes TEXT NOT NULL, templateId INTEGER NOT NULL, PRIMARY KEY(id))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS clients (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL, phone TEXT NOT NULL, address TEXT NOT NULL, notes TEXT NOT NULL, createdMs INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS catalog_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, rateCents INTEGER NOT NULL, unit TEXT NOT NULL, taxBps INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS documents (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, kind TEXT NOT NULL, number TEXT NOT NULL, clientId INTEGER NOT NULL, clientName TEXT NOT NULL, status TEXT NOT NULL, issueEpochDay INTEGER NOT NULL, dueEpochDay INTEGER NOT NULL, currency TEXT NOT NULL, discountBps INTEGER NOT NULL, depositBps INTEGER NOT NULL, notes TEXT NOT NULL, terms TEXT NOT NULL, templateId INTEGER NOT NULL, jobLabel TEXT NOT NULL, recurringId INTEGER NOT NULL, createdMs INTEGER NOT NULL, updatedMs INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS line_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, docId INTEGER NOT NULL, description TEXT NOT NULL, qtyMilli INTEGER NOT NULL, rateCents INTEGER NOT NULL, discountBps INTEGER NOT NULL, taxBps INTEGER NOT NULL, taxName TEXT NOT NULL, taxInclusive INTEGER NOT NULL, sortOrder INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, docId INTEGER NOT NULL, amountCents INTEGER NOT NULL, epochDay INTEGER NOT NULL, method TEXT NOT NULL, note TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS time_entries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, clientId INTEGER NOT NULL, clientName TEXT NOT NULL, jobLabel TEXT NOT NULL, startMs INTEGER NOT NULL, endMs INTEGER NOT NULL, accumulatedSeconds INTEGER NOT NULL, runningSinceMs INTEGER NOT NULL, rateCents INTEGER NOT NULL, notes TEXT NOT NULL, billedDocId INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, epochDay INTEGER NOT NULL, amountCents INTEGER NOT NULL, category TEXT NOT NULL, vendor TEXT NOT NULL, notes TEXT NOT NULL, clientId INTEGER NOT NULL, jobLabel TEXT NOT NULL, receiptPath TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS mileage (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, epochDay INTEGER NOT NULL, clientId INTEGER NOT NULL, clientName TEXT NOT NULL, jobLabel TEXT NOT NULL, startOdoMilli INTEGER NOT NULL, endOdoMilli INTEGER NOT NULL, milesMilli INTEGER NOT NULL, ratePerMileCents INTEGER NOT NULL, notes TEXT NOT NULL, billedDocId INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS recurring (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, label TEXT NOT NULL, clientId INTEGER NOT NULL, templateDocId INTEGER NOT NULL, frequencyDays INTEGER NOT NULL, nextEpochDay INTEGER NOT NULL, active INTEGER NOT NULL)")
                        db.execSQL("INSERT INTO documents (id, kind, number, clientId, clientName, status, issueEpochDay, dueEpochDay, currency, discountBps, depositBps, notes, terms, templateId, jobLabel, recurringId, createdMs, updatedMs) VALUES (1, 'INVOICE', 'INV-0001', 0, 'Legacy Client', 'SENT', 20000, 20014, 'USD', 0, 0, '', '', 0, '', 0, 1, 1)")
                        db.execSQL("INSERT INTO payments (id, docId, amountCents, epochDay, method, note) VALUES (1, 1, 2500, 20001, 'Cash', 'v1')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val migrated = Room.databaseBuilder(ctx, HammerBillDatabase::class.java, dbName)
            .addMigrations(HammerBillDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val doc = migrated.dao().document(1)!!
                assertEquals("INV-0001", doc.number)
                assertEquals("", doc.paymentUrl)
                assertEquals(1, migrated.dao().paymentsForDoc(1).size)
            }
        } finally {
            migrated.close()
            ctx.deleteDatabase(dbName)
        }
    }

    // ---------- Full Relay Client + Sync Integration + PDF/QR ----------

    @Test fun endToEndSyncWithMockRelayMarksInvoicePaidAndAcks() = runBlocking {
        val db = newDb()
        try {
            val dao = db.dao()
            val syncUuid = "44444444-4444-4444-8444-444444444444"
            val docId = dao.insertDocument(
                Document(
                    kind = DocKind.INVOICE, number = "INV-777", status = DocStatus.DRAFT,
                    issueEpochDay = 20000, dueEpochDay = 20014, currency = "USD",
                    syncUuid = syncUuid,
                )
            )
            dao.insertLine(LineItem(docId = docId, description = "Panel", qtyMilli = 1000, rateCents = 45000))

            val ackedIds = mutableListOf<String>()
            var paidDelivered = false
            val transport = HttpTransport { method, url, _, body ->
                when {
                    method == "POST" && url.endsWith("/v1/devices/register") ->
                        HttpTransportResponse(201, """{"registered":true}""")
                    method == "POST" && url.endsWith("/v1/payment-links") ->
                        HttpTransportResponse(
                            200,
                            """{"sessionId":"cs_777","paymentUrl":"https://checkout.stripe.com/c/pay/cs_777","amountCents":45000,"currency":"USD"}""",
                        )
                    method == "GET" && url.endsWith("/v1/sync/events") -> {
                        val arr = JSONArray()
                        if (!paidDelivered) {
                            arr.put(JSONObject().apply {
                                put("eventId", "evt_777")
                                put("type", "payment_succeeded")
                                put("docSyncId", syncUuid)
                                put("docNumber", "INV-777")
                                put("amountCents", 45000)
                                put("currency", "USD")
                                put("providerRef", "pi_777")
                                put("occurredEpochDay", 20005)
                            })
                        }
                        HttpTransportResponse(200, JSONObject().put("events", arr).toString())
                    }
                    method == "POST" && url.endsWith("/v1/sync/ack") -> {
                        val ids = JSONObject(body!!).getJSONArray("eventIds")
                        for (i in 0 until ids.length()) ackedIds += ids.getString(i)
                        paidDelivered = true
                        HttpTransportResponse(200, """{"acked":${ids.length()}}""")
                    }
                    else -> HttpTransportResponse(404, "{}")
                }
            }
            val client = PaymentRelayClient(FakeCredStore(), transport)
            val link = client.createPaymentLink(
                "https://relay.example.com", syncUuid, "INV-777", "USD", 45000, "idem-777"
            )
            val doc = dao.document(docId)!!.copy(
                status = DocStatus.SENT,
                paymentUrl = link.paymentUrl,
                paymentSessionId = link.sessionId,
                paymentLinkState = PaymentLinkState.ACTIVE,
                paymentLinkAmountCents = link.amountCents,
                paymentLinkCurrency = link.currency,
            )
            dao.updateDocument(doc)

            // Verify PDF eligibility + QR bitmap + Share Intent include valid payment link before payment.
            val lines = dao.linesFor(docId)
            assertTrue(PdfGenerator.hasRenderablePaymentLink(doc, lines, emptyList()))
            val qr = QrCodeGenerator.render(doc.paymentUrl, 192)
            assertNotNull(qr)
            assertEquals(192, qr!!.width)
            assertEquals(192, qr.height)
            val shareIntent = pdfShareIntent(
                Uri.parse("content://com.singhsec.forgebill.fileprovider/shared/INV-777.pdf"),
                false, doc.number, "Client", "Acme", "$450.00", "Nov 1",
                paymentUrl = doc.paymentUrl,
            )
            assertTrue(shareIntent.getStringExtra(android.content.Intent.EXTRA_TEXT)!!.contains(doc.paymentUrl))

            // Pull sync -> invoice automatically marked PAID and event acknowledged.
            val summary = PaymentSyncWorker.syncOnce(db, client, "https://relay.example.com")
            assertEquals(1, summary.appliedCount)
            assertEquals(listOf("evt_777"), ackedIds)
            assertEquals(DocStatus.PAID, dao.document(docId)!!.status)
            assertEquals(1, dao.payments().first().size)
            assertFalse(PdfGenerator.hasRenderablePaymentLink(dao.document(docId)!!, lines, dao.paymentsForDoc(docId)))
            val paidShare = pdfShareIntent(
                Uri.parse("content://com.singhsec.forgebill.fileprovider/shared/INV-777.pdf"),
                false, doc.number, "Client", "Acme", "$450.00", "Nov 1",
                paymentUrl = dao.document(docId)!!.paymentUrl,
            )
            assertFalse(paidShare.getStringExtra(android.content.Intent.EXTRA_TEXT)!!.contains("Pay online:"))
        } finally {
            db.close()
        }
    }

    @Test fun qrGeneratorRejectsDisallowedUrls() {
        assertNull(QrCodeGenerator.render("http://checkout.stripe.com/c/pay/cs_1"))
        assertNull(QrCodeGenerator.render("https://evil.example/pay"))
        assertNull(QrCodeGenerator.render("javascript:alert(1)"))
    }
}
