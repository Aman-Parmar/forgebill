package com.singhsec.forgebill.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "business_profile")
data class BusinessProfile(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val taxId: String = "",
    val logoPath: String = "",
    val currency: String = "USD",
    val invoicePrefix: String = "INV-",
    val estimatePrefix: String = "EST-",
    val numberPad: Int = 4,
    val nextInvoiceNumber: Long = 1,
    val nextEstimateNumber: Long = 1,
    val defaultTaxName: String = "Tax",
    val defaultTaxBps: Int = 0,
    val taxInclusive: Boolean = false,
    val paymentInstructions: String = "",
    val defaultTerms: String = "Payment due within 14 days. Thank you for your business.",
    val defaultNotes: String = "",
    val templateId: Int = 0,
)

@Entity(tableName = "clients")
data class Client(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val notes: String = "",
    val createdMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "catalog_items")
data class CatalogItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val rateCents: Long = 0,
    val unit: String = "each",
    val taxBps: Int = 0,
)

object DocKind { const val INVOICE = "INVOICE"; const val ESTIMATE = "ESTIMATE" }
object DocStatus {
    const val DRAFT = "DRAFT"; const val SENT = "SENT"; const val PAID = "PAID"
    const val PARTIAL = "PARTIAL"; const val OVERDUE = "OVERDUE"; const val VOID = "VOID"
    const val ACCEPTED = "ACCEPTED"; const val DECLINED = "DECLINED"
}
object PaymentLinkState {
    const val NONE = ""
    const val ACTIVE = "ACTIVE"
    const val STALE = "STALE"
    const val EXPIRED = "EXPIRED"
    const val PAID = "PAID"
}

@Entity(tableName = "documents")
data class Document(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String = DocKind.INVOICE,
    val number: String = "",
    val clientId: Long = 0,
    val clientName: String = "",
    val status: String = DocStatus.DRAFT,
    val issueEpochDay: Long = 0,
    val dueEpochDay: Long = 0,
    val currency: String = "USD",
    val discountBps: Int = 0,
    val depositBps: Int = 0,
    val notes: String = "",
    val terms: String = "",
    val templateId: Int = 0,
    val jobLabel: String = "",
    val recurringId: Long = 0,
    val createdMs: Long = System.currentTimeMillis(),
    val updatedMs: Long = System.currentTimeMillis(),
    val syncUuid: String = "",
    val paymentUrl: String = "",
    val paymentSessionId: String = "",
    val paymentLinkState: String = PaymentLinkState.NONE,
    val paymentLinkAmountCents: Long = 0,
    val paymentLinkCurrency: String = "",
    val paymentSyncAlert: String = "",
)

@Entity(tableName = "line_items")
data class LineItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val docId: Long,
    val description: String,
    val qtyMilli: Long = 1000,
    val rateCents: Long = 0,
    val discountBps: Int = 0,
    val taxBps: Int = 0,
    val taxName: String = "Tax",
    val taxInclusive: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(tableName = "payments")
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val docId: Long,
    val amountCents: Long,
    val epochDay: Long,
    val method: String = "Bank transfer",
    val note: String = "",
    val externalEventId: String = "",
    val provider: String = "",
)

@Entity(tableName = "sync_events_seen")
data class ProcessedSyncEvent(
    @PrimaryKey val eventId: String,
    val processedMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "time_entries")
data class TimeEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long = 0,
    val clientName: String = "",
    val jobLabel: String = "",
    val startMs: Long = 0,
    val endMs: Long = 0, // 0 = running/paused
    val accumulatedSeconds: Long = 0, // completed segments when paused
    val runningSinceMs: Long = 0, // 0 = paused/stopped
    val rateCents: Long = 0, // hourly
    val notes: String = "",
    val billedDocId: Long = 0,
) {
    fun elapsedSeconds(nowMs: Long): Long =
        accumulatedSeconds + if (runningSinceMs > 0) ((nowMs - runningSinceMs) / 1000).coerceAtLeast(0) else 0
    val isRunning: Boolean get() = runningSinceMs > 0
    val isOpen: Boolean get() = endMs == 0L

    /** Idempotent transitions: a repeated pause/resume never loses time. */
    fun paused(nowMs: Long): TimeEntry =
        if (!isOpen || !isRunning) this
        else copy(accumulatedSeconds = elapsedSeconds(nowMs), runningSinceMs = 0)
    fun resumed(nowMs: Long): TimeEntry =
        if (!isOpen || isRunning) this else copy(runningSinceMs = nowMs)
    fun stopped(nowMs: Long): TimeEntry =
        if (!isOpen) this
        else copy(endMs = nowMs, accumulatedSeconds = elapsedSeconds(nowMs),
            runningSinceMs = 0)
}

@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val amountCents: Long,
    val category: String = "Materials",
    val vendor: String = "",
    val notes: String = "",
    val clientId: Long = 0,
    val jobLabel: String = "",
    val receiptPath: String = "",
)

@Entity(tableName = "mileage")
data class Mileage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val clientId: Long = 0,
    val clientName: String = "",
    val jobLabel: String = "",
    val startOdoMilli: Long = 0,
    val endOdoMilli: Long = 0,
    val milesMilli: Long = 0,
    val ratePerMileCents: Long = 70,
    val notes: String = "",
    val billedDocId: Long = 0,
)

@Entity(tableName = "recurring")
data class Recurring(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val clientId: Long = 0,
    val templateDocId: Long = 0,
    val frequencyDays: Int = 30,
    val nextEpochDay: Long = 0,
    val active: Boolean = true,
)
