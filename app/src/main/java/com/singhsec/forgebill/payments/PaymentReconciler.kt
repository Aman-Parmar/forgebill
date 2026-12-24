package com.singhsec.forgebill.payments

import androidx.room.withTransaction
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.PaymentSecurity
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.PaymentLinkState
import com.singhsec.forgebill.data.ProcessedSyncEvent

data class PaymentSyncEvent(
    val eventId: String,
    val type: String, // payment_succeeded | payment_refunded | session_expired
    val docSyncId: String,
    val docNumber: String,
    val amountCents: Long,
    val currency: String,
    val providerRef: String,
    val occurredEpochDay: Long,
)

sealed interface ReconcileOutcome {
    data class AppliedPayment(
        val docId: Long,
        val docNumber: String,
        val amountCents: Long,
        val currency: String,
        val newStatus: String,
    ) : ReconcileOutcome

    data class AlertRecorded(val docId: Long, val docNumber: String, val message: String) : ReconcileOutcome
    data object ExpiredLink : ReconcileOutcome
    data object Duplicate : ReconcileOutcome
    data class Rejected(val reason: String) : ReconcileOutcome
}

object PaymentReconciler {
    private const val MAX_PAYMENT_CENTS = 1_000_000_000_000_000L

    /**
     * Applies one incoming relay sync event inside a single Room transaction.
     * Guarantees idempotency, currency verification, void-invoice safety, and
     * accurate partial vs full payment status transitions.
     */
    suspend fun reconcile(
        db: HammerBillDatabase,
        event: PaymentSyncEvent,
        nowMs: Long = System.currentTimeMillis(),
        todayEpochDay: Long = todayEpochDay(),
    ): ReconcileOutcome = db.withTransaction {
        val dao = db.dao()
        if (!PaymentSecurity.isSafeExternalEventId(event.eventId)) {
            return@withTransaction ReconcileOutcome.Rejected("Invalid eventId")
        }
        if (!PaymentSecurity.isValidSyncUuid(event.docSyncId)) {
            return@withTransaction ReconcileOutcome.Rejected("Invalid docSyncId")
        }
        if (dao.hasSeenSyncEvent(event.eventId)) {
            return@withTransaction ReconcileOutcome.Duplicate
        }

        val doc = dao.documentBySyncUuid(event.docSyncId)
            ?: return@withTransaction ReconcileOutcome.Rejected("Document not found")

        if (doc.kind != DocKind.INVOICE) {
            dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
            return@withTransaction ReconcileOutcome.Rejected("Non-invoice document ignored")
        }

        when (event.type) {
            "payment_succeeded" -> {
                if (event.amountCents <= 0L || event.amountCents > MAX_PAYMENT_CENTS) {
                    return@withTransaction ReconcileOutcome.Rejected("Invalid payment amount")
                }
                if (!PaymentSecurity.isValidCurrency(event.currency)) {
                    return@withTransaction ReconcileOutcome.Rejected("Invalid currency")
                }
                if (dao.paymentByExternalEventId(event.eventId) != null) {
                    dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                    return@withTransaction ReconcileOutcome.Duplicate
                }
                val normalizedCurrency = event.currency.trim().uppercase()
                if (!doc.currency.equals(normalizedCurrency, ignoreCase = true)) {
                    val msg = "Currency mismatch on online payment ($normalizedCurrency vs ${doc.currency})"
                    dao.updateDocument(doc.copy(paymentSyncAlert = msg, updatedMs = nowMs))
                    dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                    return@withTransaction ReconcileOutcome.AlertRecorded(doc.id, doc.number, msg)
                }
                if (doc.status == DocStatus.VOID) {
                    val msg = "Online payment (${Money.format(event.amountCents, doc.currency)}) received on voided invoice — review or refund"
                    dao.updateDocument(doc.copy(paymentSyncAlert = msg, updatedMs = nowMs))
                    dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                    return@withTransaction ReconcileOutcome.AlertRecorded(doc.id, doc.number, msg)
                }

                val epochDay = if (event.occurredEpochDay in -200_000L..200_000L) {
                    event.occurredEpochDay
                } else {
                    todayEpochDay
                }
                val newPayment = Payment(
                    docId = doc.id,
                    amountCents = event.amountCents,
                    epochDay = epochDay,
                    method = "Stripe",
                    note = event.providerRef.take(120),
                    externalEventId = event.eventId,
                    provider = "stripe",
                )
                dao.insertPayment(newPayment)

                val lines = dao.linesFor(doc.id)
                val allPayments = dao.paymentsForDoc(doc.id)
                val newBalance = doc.balanceCents(lines, allPayments)
                val effective = doc.copy(status = DocStatus.SENT)
                    .effectiveStatus(lines, allPayments, todayEpochDay)

                val updatedDoc = if (newBalance <= 0L) {
                    doc.copy(
                        status = DocStatus.PAID,
                        paymentUrl = "",
                        paymentLinkState = PaymentLinkState.PAID,
                        paymentSyncAlert = "",
                        updatedMs = nowMs,
                    )
                } else {
                    val linkStale = doc.paymentLinkAmountCents != newBalance
                    doc.copy(
                        status = effective,
                        paymentUrl = if (linkStale) "" else doc.paymentUrl,
                        paymentLinkState = if (linkStale && doc.paymentLinkState == PaymentLinkState.ACTIVE) {
                            PaymentLinkState.STALE
                        } else {
                            doc.paymentLinkState
                        },
                        paymentSyncAlert = "",
                        updatedMs = nowMs,
                    )
                }
                dao.updateDocument(updatedDoc)
                dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                ReconcileOutcome.AppliedPayment(
                    docId = doc.id,
                    docNumber = doc.number,
                    amountCents = event.amountCents,
                    currency = doc.currency,
                    newStatus = updatedDoc.status,
                )
            }

            "payment_refunded" -> {
                val amountStr = if (event.amountCents > 0) {
                    Money.format(event.amountCents, doc.currency)
                } else {
                    "amount unknown"
                }
                val msg = "Stripe refund reported ($amountStr) — review payments"
                dao.updateDocument(doc.copy(paymentSyncAlert = msg, updatedMs = nowMs))
                dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                ReconcileOutcome.AlertRecorded(doc.id, doc.number, msg)
            }

            "session_expired" -> {
                if (doc.paymentLinkState == PaymentLinkState.ACTIVE &&
                    (event.providerRef.isBlank() || doc.paymentSessionId == event.providerRef)
                ) {
                    dao.updateDocument(
                        doc.copy(
                            paymentUrl = "",
                            paymentLinkState = PaymentLinkState.EXPIRED,
                            updatedMs = nowMs,
                        )
                    )
                }
                dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                ReconcileOutcome.ExpiredLink
            }

            else -> {
                dao.markSyncEventSeen(ProcessedSyncEvent(event.eventId, nowMs))
                ReconcileOutcome.Rejected("Unknown event type ${event.type}")
            }
        }
    }

    /**
     * When an invoice's balance, currency, or VOID status changes after an active
     * payment link was issued, invalidate that stale URL so the user doesn't share
     * an undercharging or voided link.
     */
    fun invalidateStaleLinkIfNeeded(
        doc: Document,
        newBalanceCents: Long,
    ): Document {
        if (doc.paymentUrl.isBlank() && doc.paymentLinkState != PaymentLinkState.ACTIVE) {
            return doc
        }
        val shouldInvalidate = doc.kind != DocKind.INVOICE ||
            doc.status == DocStatus.VOID ||
            newBalanceCents <= 0L ||
            doc.paymentLinkAmountCents != newBalanceCents ||
            !doc.paymentLinkCurrency.equals(doc.currency, ignoreCase = true)
        if (!shouldInvalidate) return doc

        val nextState = when {
            doc.status == DocStatus.VOID -> PaymentLinkState.NONE
            newBalanceCents <= 0L -> PaymentLinkState.PAID
            else -> PaymentLinkState.STALE
        }
        return doc.copy(
            paymentUrl = "",
            paymentLinkState = nextState,
        )
    }
}
