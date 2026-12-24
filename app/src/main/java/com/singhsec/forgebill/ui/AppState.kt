package com.singhsec.forgebill.ui

import com.singhsec.forgebill.billing.ProductOffer
import com.singhsec.forgebill.data.AppSettings
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.CatalogItem
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Expense
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Mileage
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.Recurring
import com.singhsec.forgebill.data.TimeEntry

data class AppState(
    val profile: BusinessProfile = BusinessProfile(),
    val settings: AppSettings = AppSettings(),
    val clients: List<Client> = emptyList(),
    val catalog: List<CatalogItem> = emptyList(),
    val documents: List<Document> = emptyList(),
    val lines: List<LineItem> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val timeEntries: List<TimeEntry> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val mileage: List<Mileage> = emptyList(),
    val recurring: List<Recurring> = emptyList(),
    val isPro: Boolean = false,
    val offers: List<ProductOffer> = emptyList(),
    val billingMessage: String? = null,
    val paymentBusy: Boolean = false,
    val paymentMessage: String? = null,
    val loaded: Boolean = false,
    val settingsLoaded: Boolean = false,
) {
    val openEntry: TimeEntry? get() = timeEntries.firstOrNull { it.isOpen }
    fun linesFor(docId: Long) = lines.filter { it.docId == docId }.sortedBy { it.sortOrder }
    fun invoicesThisMonth(today: Long): Int = invoicesInMonthOf(today)

    /** Free-limit count for the month an invoice is issued in (backdating
     *  into an earlier month counts against that month, not today's). */
    fun invoicesInMonthOf(day: Long): Int {
        val date = java.time.LocalDate.ofEpochDay(day)
        val from = date.withDayOfMonth(1).toEpochDay()
        val to = date.withDayOfMonth(date.lengthOfMonth()).toEpochDay()
        return documents.count {
            it.kind == com.singhsec.forgebill.data.DocKind.INVOICE &&
                it.issueEpochDay in from..to && it.status != com.singhsec.forgebill.data.DocStatus.VOID
        }
    }
}

/** All UI mutations funnel through here; screenshot tests use the no-op default. */
class Actions(
    val saveProfile: (BusinessProfile) -> Unit = {},
    val saveSettings: (AppSettings) -> Unit = {},
    val saveClient: (Client) -> Unit = {},
    val deleteClient: (Client) -> Unit = {},
    val saveCatalog: (CatalogItem) -> Unit = {},
    val deleteCatalog: (CatalogItem) -> Unit = {},
    val saveDocument: (Document, List<LineItem>, (Long) -> Unit) -> Unit = { _, _, _ -> },
    val deleteDocument: (Document) -> Unit = {},
    val setDocStatus: (Document, String) -> Unit = { _, _ -> },
    val duplicateDocument: (Document, (Long) -> Unit) -> Unit = { _, _ -> },
    val convertEstimate: (Document, (Long) -> Unit) -> Unit = { _, _ -> },
    val recordPayment: (Payment) -> Unit = {},
    val deletePayment: (Payment) -> Unit = {},
    val startTimer: (Long, String, String) -> Unit = { _, _, _ -> },
    val pauseTimer: (TimeEntry) -> Unit = {},
    val resumeTimer: (TimeEntry) -> Unit = {},
    val stopTimer: (TimeEntry) -> Unit = {},
    val saveTimeEntry: (TimeEntry) -> Unit = {},
    val deleteTimeEntry: (TimeEntry) -> Unit = {},
    val addTimeToInvoice: (List<TimeEntry>, (Long) -> Unit) -> Unit = { _, _ -> },
    val saveExpense: (Expense) -> Unit = {},
    val deleteExpense: (Expense) -> Unit = {},
    val saveMileage: (Mileage) -> Unit = {},
    val deleteMileage: (Mileage) -> Unit = {},
    val addMileageToInvoice: (List<Mileage>, (Long) -> Unit) -> Unit = { _, _ -> },
    val saveRecurring: (Recurring) -> Unit = {},
    val deleteRecurring: (Recurring) -> Unit = {},
    val issueRecurring: (Recurring, (Long) -> Unit) -> Unit = { _, _ -> },
    val importBackup: (String, (String) -> Unit) -> Unit = { _, _ -> },
    val buy: (String) -> Unit = {},
    val restore: () -> Unit = {},
    val clearBillingMessage: () -> Unit = {},
    val startStripeConnect: ((String) -> Unit) -> Unit = {},
    val refreshStripeConnect: () -> Unit = {},
    val disconnectStripe: () -> Unit = {},
    val generatePaymentLink: (Document) -> Unit = {},
    val syncPaymentsNow: () -> Unit = {},
    val dismissPaymentAlert: (Document) -> Unit = {},
    val clearPaymentMessage: () -> Unit = {},
)
