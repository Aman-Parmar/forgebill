package com.singhsec.forgebill.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.singhsec.forgebill.billing.BillingManager
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.Numbering
import com.singhsec.forgebill.core.TimerMath
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.AppSettings
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.CatalogItem
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Expense
import com.singhsec.forgebill.data.HammerBillDatabase
import com.singhsec.forgebill.data.Import
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Mileage
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.Recurring
import com.singhsec.forgebill.data.SettingsStore
import com.singhsec.forgebill.data.TimeEntry
import com.singhsec.forgebill.wear.WearSync
import com.singhsec.forgebill.widget.OutstandingWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.room.withTransaction
import java.time.LocalDate

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val db = HammerBillDatabase.get(app)
    private val dao = db.dao()
    private val writeMutex = Mutex()
    private val settingsStore = SettingsStore(app)
    val billing = BillingManager(app)

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state

    init {
        viewModelScope.launch {
            if (dao.profileOnce() == null) dao.saveProfile(BusinessProfile())
        }
        viewModelScope.launch { dao.profile().collect { p ->
            if (p != null) { _state.value = _state.value.copy(profile = p, loaded = true)
                updateWidget() } } }
        viewModelScope.launch { settingsStore.settings.collect {
            _state.value = _state.value.copy(settings = it, settingsLoaded = true) } }
        viewModelScope.launch { dao.clients().collect {
            _state.value = _state.value.copy(clients = it); pushWear() } }
        viewModelScope.launch { dao.catalog().collect {
            _state.value = _state.value.copy(catalog = it) } }
        viewModelScope.launch { dao.documents().collect {
            _state.value = _state.value.copy(documents = it); pushWear(); updateWidget() } }
        viewModelScope.launch { dao.lines().collect {
            _state.value = _state.value.copy(lines = it); pushWear(); updateWidget() } }
        viewModelScope.launch { dao.payments().collect {
            _state.value = _state.value.copy(payments = it); pushWear(); updateWidget() } }
        viewModelScope.launch { dao.timeEntries().collect {
            _state.value = _state.value.copy(timeEntries = it); pushWear(); updateWidget() } }
        viewModelScope.launch { dao.expenses().collect {
            _state.value = _state.value.copy(expenses = it) } }
        viewModelScope.launch { dao.mileage().collect {
            _state.value = _state.value.copy(mileage = it) } }
        viewModelScope.launch { dao.recurring().collect {
            _state.value = _state.value.copy(recurring = it) } }
        viewModelScope.launch { billing.isPro.collect {
            _state.value = _state.value.copy(isPro = it); pushWear() } }
        viewModelScope.launch { billing.offers.collect {
            _state.value = _state.value.copy(offers = it) } }
        viewModelScope.launch { billing.message.collect {
            _state.value = _state.value.copy(billingMessage = it) } }
        billing.start()
    }

    private fun pushWear() {
        val s = _state.value
        WearSync.pushState(getApplication(), s.documents, s.lines, s.payments,
            s.clients, s.openEntry, s.profile.currency, s.isPro)
    }

    private fun updateWidget() {
        viewModelScope.launch {
            try { OutstandingWidget().updateAll(getApplication()) } catch (e: Exception) { }
        }
    }

    fun actions(activity: Activity?): Actions = Actions(
        saveProfile = { p -> viewModelScope.launch { dao.saveProfile(p) } },
        saveSettings = { s -> viewModelScope.launch { settingsStore.update(s) } },
        saveClient = { c -> viewModelScope.launch {
            if (c.id == 0L) dao.insertClient(c) else dao.updateClient(c) } },
        deleteClient = { c -> viewModelScope.launch { dao.deleteClient(c) } },
        saveCatalog = { i -> viewModelScope.launch {
            if (i.id == 0L) dao.insertCatalog(i) else dao.updateCatalog(i) } },
        deleteCatalog = { i -> viewModelScope.launch { dao.deleteCatalog(i) } },
        saveDocument = { doc, lines, onSaved -> viewModelScope.launch {
            val id = saveDocumentInternal(doc, lines); onSaved(id) } },
        deleteDocument = { d -> viewModelScope.launch {
            db.withTransaction {
                dao.deleteLines(d.id); dao.deletePayments(d.id)
                // Time/mileage become unbilled again; recurring loses its template.
                dao.clearBilledTime(d.id); dao.clearBilledMileage(d.id)
                dao.clearRecurringTemplate(d.id); dao.deleteDocument(d)
            } } },
        setDocStatus = { d, status -> viewModelScope.launch {
            dao.updateDocument(d.copy(status = status, updatedMs = System.currentTimeMillis())) } },
        duplicateDocument = { d, onDone -> viewModelScope.launch {
            val lines = dao.linesFor(d.id)
            val copy = d.copy(id = 0, number = "", status = DocStatus.DRAFT, recurringId = 0,
                issueEpochDay = todayEpochDay(),
                dueEpochDay = todayEpochDay() + (d.dueEpochDay - d.issueEpochDay).coerceAtLeast(0),
                createdMs = System.currentTimeMillis())
            val id = saveDocumentInternal(copy, lines.map { it.copy(id = 0, docId = 0) })
            onDone(id) } },
        convertEstimate = { d, onDone -> viewModelScope.launch {
            if (d.kind != DocKind.ESTIMATE) return@launch
            val lines = dao.linesFor(d.id)
            val invoice = d.copy(id = 0, kind = DocKind.INVOICE, number = "", recurringId = 0,
                status = DocStatus.DRAFT, issueEpochDay = todayEpochDay(),
                dueEpochDay = todayEpochDay() + 14, createdMs = System.currentTimeMillis())
            val id = saveDocumentInternal(invoice, lines.map { it.copy(id = 0, docId = 0) })
            dao.updateDocument(d.copy(status = DocStatus.ACCEPTED))
            onDone(id) } },
        recordPayment = { p -> viewModelScope.launch { dao.insertPayment(p) } },
        deletePayment = { p -> viewModelScope.launch { dao.deletePayment(p) } },
        startTimer = { clientId, clientName, job -> viewModelScope.launch {
            if (dao.openTimeEntry() != null) return@launch
            val now = System.currentTimeMillis()
            dao.insertTime(TimeEntry(clientId = clientId, clientName = clientName,
                jobLabel = job, startMs = now, runningSinceMs = now,
                rateCents = _state.value.settings.hourlyRateCents)) } },
        pauseTimer = { t -> viewModelScope.launch {
            val fresh = dao.openTimeEntry()?.takeIf { it.id == t.id } ?: return@launch
            dao.updateTime(fresh.paused(System.currentTimeMillis())) } },
        resumeTimer = { t -> viewModelScope.launch {
            val fresh = dao.openTimeEntry()?.takeIf { it.id == t.id } ?: return@launch
            dao.updateTime(fresh.resumed(System.currentTimeMillis())) } },
        stopTimer = { t -> viewModelScope.launch {
            val fresh = dao.openTimeEntry()?.takeIf { it.id == t.id } ?: return@launch
            dao.updateTime(fresh.stopped(System.currentTimeMillis())) } },
        saveTimeEntry = { t -> viewModelScope.launch {
            if (t.id == 0L) dao.insertTime(t) else dao.updateTime(t) } },
        deleteTimeEntry = { t -> viewModelScope.launch { dao.deleteTime(t) } },
        addTimeToInvoice = { rawEntries, onDone -> viewModelScope.launch {
            // Never double-bill, bill a running timer, or mint an empty invoice.
            val entries = rawEntries.distinctBy { it.id }
                .filter { !it.isOpen && it.billedDocId == 0L }
            if (entries.isEmpty()) return@launch
            val s = _state.value
            val first = entries.firstOrNull()
            val lines = entries.mapIndexed { i, e ->
                val billable = TimerMath.billableMinutes(
                    e.elapsedSeconds(System.currentTimeMillis()), s.settings.timerIncrementMinutes)
                // Qty 1 x exact amount: milli-hours would truncate (10 min =
                // 0.166h) and underbill vs the timer's own amount.
                LineItem(docId = 0,
                    description = "${e.jobLabel.ifBlank { "Labor" }} " +
                        "(${TimerMath.durationText(billable)} @ " +
                        "${Money.format(e.rateCents, s.profile.currency)}/hr)",
                    qtyMilli = 1000,
                    rateCents = TimerMath.amountCents(billable, e.rateCents),
                    taxBps = s.profile.defaultTaxBps, taxName = s.profile.defaultTaxName,
                    taxInclusive = s.profile.taxInclusive, sortOrder = i)
            }
            val doc = newDraft(DocKind.INVOICE, first?.clientId ?: 0,
                first?.clientName ?: "", first?.jobLabel ?: "")
            val id = saveDocumentInternal(doc, lines)
            entries.forEach { dao.updateTime(it.copy(billedDocId = id)) }
            onDone(id) } },
        saveExpense = { e -> viewModelScope.launch {
            if (e.id == 0L) dao.insertExpense(e) else dao.updateExpense(e) } },
        deleteExpense = { e -> viewModelScope.launch { dao.deleteExpense(e) } },
        saveMileage = { m -> viewModelScope.launch {
            if (m.id == 0L) dao.insertMileage(m) else dao.updateMileage(m) } },
        deleteMileage = { m -> viewModelScope.launch { dao.deleteMileage(m) } },
        addMileageToInvoice = { rawTrips, onDone -> viewModelScope.launch {
            val trips = rawTrips.distinctBy { it.id }.filter { it.billedDocId == 0L }
            if (trips.isEmpty()) return@launch
            val s = _state.value
            val first = trips.firstOrNull()
            val lines = trips.mapIndexed { i, m ->
                LineItem(docId = 0,
                    description = "Mileage — ${m.jobLabel.ifBlank { "trip" }}",
                    qtyMilli = m.milesMilli, rateCents = m.ratePerMileCents,
                    taxBps = 0, sortOrder = i)
            }
            val doc = newDraft(DocKind.INVOICE, first?.clientId ?: 0,
                first?.clientName ?: "", first?.jobLabel ?: "")
            val id = saveDocumentInternal(doc, lines)
            trips.forEach { dao.updateMileage(it.copy(billedDocId = id)) }
            onDone(id) } },
        saveRecurring = { r -> viewModelScope.launch {
            if (r.id == 0L) dao.insertRecurring(r) else dao.updateRecurring(r) } },
        deleteRecurring = { r -> viewModelScope.launch { dao.deleteRecurring(r) } },
        issueRecurring = { r, onDone -> viewModelScope.launch {
            val template = dao.document(r.templateDocId)
            if (template != null && template.kind == DocKind.INVOICE) {
                val lines = dao.linesFor(template.id)
                val doc = template.copy(id = 0, number = "", status = DocStatus.DRAFT,
                    issueEpochDay = todayEpochDay(), dueEpochDay = todayEpochDay() + 14,
                    recurringId = r.id, createdMs = System.currentTimeMillis())
                val id = saveDocumentInternal(doc, lines.map { it.copy(id = 0, docId = 0) })
                dao.updateRecurring(r.copy(nextEpochDay = todayEpochDay() + r.frequencyDays))
                onDone(id)
            } } },
        importBackup = { json, onResult -> viewModelScope.launch {
            try {
                val data = Import.parse(json)
                // All-or-nothing: records land in one transaction, settings
                // only after it commits, so a bad file changes nothing.
                writeMutex.withLock { db.withTransaction {
                data.profile?.let { imported ->
                    val current = dao.profileOnce()
                    dao.saveProfile(imported.copy(
                        logoPath = current?.logoPath ?: "",
                        nextInvoiceNumber = maxOf(imported.nextInvoiceNumber,
                            current?.nextInvoiceNumber ?: 1),
                        nextEstimateNumber = maxOf(imported.nextEstimateNumber,
                            current?.nextEstimateNumber ?: 1)))
                }
                // Remap ids so imports never clobber existing records.
                val clientIds = mutableMapOf<Long, Long>()
                for (c in data.clients) clientIds[c.id] = dao.insertClient(c.copy(id = 0))
                for (i in data.catalog) dao.insertCatalog(i.copy(id = 0))
                // Recurring first (template filled in after docs exist) so
                // documents can remap their recurringId too.
                val recurringIds = mutableMapOf<Long, Long>()
                for (r in data.recurring) {
                    recurringIds[r.id] = dao.insertRecurring(r.copy(id = 0,
                        clientId = clientIds[r.clientId] ?: 0, templateDocId = 0))
                }
                val docIds = mutableMapOf<Long, Long>()
                for (d in data.docs) {
                    val newId = dao.insertDocument(d.copy(id = 0,
                        clientId = clientIds[d.clientId] ?: 0,
                        recurringId = recurringIds[d.recurringId] ?: 0))
                    docIds[d.id] = newId
                }
                for (r in data.recurring) {
                    val newRecId = recurringIds[r.id] ?: continue
                    dao.updateRecurring(r.copy(id = newRecId,
                        clientId = clientIds[r.clientId] ?: 0,
                        templateDocId = docIds[r.templateDocId] ?: 0))
                }
                for (l in data.lines) docIds[l.docId]?.let {
                    dao.insertLine(l.copy(id = 0, docId = it)) }
                for (p in data.payments) docIds[p.docId]?.let {
                    dao.insertPayment(p.copy(id = 0, docId = it)) }
                for (t in data.time) dao.insertTime(t.copy(id = 0,
                    clientId = clientIds[t.clientId] ?: 0,
                    billedDocId = docIds[t.billedDocId] ?: 0, runningSinceMs = 0,
                    endMs = if (t.endMs == 0L) t.startMs else t.endMs))
                for (e in data.expenses) dao.insertExpense(e.copy(id = 0,
                    clientId = clientIds[e.clientId] ?: 0))
                for (m in data.mileage) dao.insertMileage(m.copy(id = 0,
                    clientId = clientIds[m.clientId] ?: 0,
                    billedDocId = docIds[m.billedDocId] ?: 0))
                } }
                data.settings?.let { settingsStore.update(it) }
                onResult("Backup imported: ${data.docs.size} documents, ${data.clients.size} clients.")
            } catch (e: Exception) {
                onResult("Import failed: ${e.message ?: "invalid file"}")
            } } },
        buy = { productId -> activity?.let { billing.launchPurchase(it, productId) } },
        restore = { billing.restore() },
        clearBillingMessage = { billing.clearMessage() },
    )

    private fun newDraft(kind: String, clientId: Long, clientName: String, job: String): Document {
        val s = _state.value
        return Document(kind = kind, clientId = clientId, clientName = clientName,
            jobLabel = job, issueEpochDay = todayEpochDay(),
            dueEpochDay = todayEpochDay() + 14, currency = s.profile.currency,
            notes = s.profile.defaultNotes, terms = s.profile.defaultTerms,
            templateId = s.profile.templateId)
    }

    /** Assigns a number on first save; advances the profile counter. */
    private suspend fun saveDocumentInternal(doc: Document, lines: List<LineItem>): Long =
        writeMutex.withLock { db.withTransaction {
        val profile = dao.profileOnce() ?: BusinessProfile()
        var toSave = doc.copy(updatedMs = System.currentTimeMillis(),
            templateId = if (_state.value.isPro) doc.templateId else 0)
        if (toSave.number.isBlank()) {
            val year = LocalDate.ofEpochDay(
                if (toSave.issueEpochDay > 0) toSave.issueEpochDay else todayEpochDay()).year
            toSave = if (toSave.kind == DocKind.ESTIMATE) {
                dao.saveProfile(profile.copy(nextEstimateNumber = profile.nextEstimateNumber + 1))
                toSave.copy(number = Numbering.format(profile.estimatePrefix,
                    profile.nextEstimateNumber, profile.numberPad, year))
            } else {
                dao.saveProfile(profile.copy(nextInvoiceNumber = profile.nextInvoiceNumber + 1))
                toSave.copy(number = Numbering.format(profile.invoicePrefix,
                    profile.nextInvoiceNumber, profile.numberPad, year))
            }
        }
        val id = if (toSave.id == 0L) dao.insertDocument(toSave)
            else { dao.updateDocument(toSave); toSave.id }
        dao.deleteLines(id)
        lines.forEachIndexed { i, l -> dao.insertLine(l.copy(id = 0, docId = id, sortOrder = i)) }
        id
        } }
}
