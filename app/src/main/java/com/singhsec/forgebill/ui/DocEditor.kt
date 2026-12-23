package com.singhsec.forgebill.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Entitlements
import com.singhsec.forgebill.core.InvoiceMath
import com.singhsec.forgebill.core.LineInput
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.bpsText
import com.singhsec.forgebill.core.parsePercentBps
import com.singhsec.forgebill.core.parseQtyMilli
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.ui.theme.Hb

private data class LineDraft(
    var description: String = "",
    var qty: String = "1",
    var rateCents: Long = 0,
    var discountPct: String = "",
    var taxPct: String = "",
    var taxInclusive: Boolean = false,
    var taxName: String = "Tax",
)

@Composable
fun DocEditorScreen(state: AppState, actions: Actions, docId: Long, kind: String,
                    nav: (Route) -> Unit, back: () -> Unit) {
    val existing = state.documents.firstOrNull { it.id == docId }
    val isEstimate = (existing?.kind ?: kind) == DocKind.ESTIMATE
    val profile = state.profile
    val currency = existing?.currency ?: profile.currency

    var clientId by remember(docId) { mutableStateOf(existing?.clientId ?: 0L) }
    var clientName by remember(docId) { mutableStateOf(existing?.clientName ?: "") }
    var jobLabel by remember(docId) { mutableStateOf(existing?.jobLabel ?: "") }
    var issueDay by remember(docId) { mutableStateOf(existing?.issueEpochDay ?: todayEpochDay()) }
    var dueDay by remember(docId) { mutableStateOf(existing?.dueEpochDay ?: (todayEpochDay() + 14)) }
    var discountPct by remember(docId) {
        mutableStateOf(existing?.let { if (it.discountBps > 0) bpsText(it.discountBps) else "" } ?: "") }
    var depositPct by remember(docId) {
        mutableStateOf(existing?.let { if (it.depositBps > 0) bpsText(it.depositBps) else "" } ?: "") }
    var notes by remember(docId) { mutableStateOf(existing?.notes ?: profile.defaultNotes) }
    var terms by remember(docId) { mutableStateOf(existing?.terms ?: profile.defaultTerms) }
    var templateId by remember(docId) { mutableStateOf(existing?.templateId ?: profile.templateId) }
    var error by remember { mutableStateOf<String?>(null) }

    val lines = remember(docId) {
        mutableStateListOf<LineDraft>().apply {
            val existingLines = if (existing != null) state.linesFor(existing.id) else emptyList()
            if (existingLines.isEmpty()) {
                add(LineDraft(taxPct = if (profile.defaultTaxBps > 0) bpsText(profile.defaultTaxBps) else "",
                    taxInclusive = profile.taxInclusive))
            } else existingLines.forEach { l ->
                add(LineDraft(l.description, qtyText(l.qtyMilli), l.rateCents,
                    if (l.discountBps > 0) bpsText(l.discountBps) else "",
                    if (l.taxBps > 0) bpsText(l.taxBps) else "", l.taxInclusive,
                    l.taxName))
            }
        }
    }

    val totals = InvoiceMath.totals(lines.map {
        LineInput(parseQtyMilli(it.qty) ?: 0, it.rateCents,
            parsePercentBps(it.discountPct) ?: 0, parsePercentBps(it.taxPct) ?: 0,
            it.taxInclusive)
    }, parsePercentBps(discountPct) ?: 0)

    fun save() {
        if (clientName.isBlank()) { error = "Add a client name first."; return }
        val validLines = lines.filter { it.description.isNotBlank() }
        if (validLines.isEmpty()) { error = "Add at least one line item."; return }
        for (l in validLines) {
            val qty = parseQtyMilli(l.qty)
            if (qty == null || qty <= 0) {
                error = "Quantity for \"${l.description.trim()}\" must be more than 0."; return }
            val disc = parsePercentBps(l.discountPct.ifBlank { "0" })
            if (disc == null || disc !in 0..10000) {
                error = "Line discount must be between 0% and 100%."; return }
            val tax = parsePercentBps(l.taxPct.ifBlank { "0" })
            if (tax == null || tax !in 0..10000) {
                error = "Tax % must be between 0% and 100%."; return }
            if (qty > 100_000_000L || l.rateCents > 10_000_000_000L) {
                error = "Line amount for \"${l.description.trim()}\" is too large."; return }
        }
        val invDisc = parsePercentBps(discountPct.ifBlank { "0" })
        if (invDisc == null || invDisc !in 0..10000) {
            error = "Invoice discount must be between 0% and 100%."; return }
        val dep = parsePercentBps(depositPct.ifBlank { "0" })
        if (dep == null || dep !in 0..10000) {
            error = "Deposit must be between 0% and 100%."; return }
        if (dueDay < issueDay) {
            error = if (isEstimate) "Valid-until date is before the issue date."
                else "Due date is before the issue date."; return }
        if (existing == null && !isEstimate &&
            !Entitlements.canCreateInvoice(state.isPro, state.invoicesInMonthOf(issueDay))) {
            nav(Route.Paywall); return
        }
        val doc = (existing ?: Document(kind = kind)).copy(
            clientId = clientId, clientName = clientName.trim(), jobLabel = jobLabel.trim(),
            issueEpochDay = issueDay, dueEpochDay = dueDay,
            currency = existing?.currency ?: profile.currency,
            discountBps = parsePercentBps(discountPct) ?: 0,
            depositBps = parsePercentBps(depositPct) ?: 0,
            notes = notes, terms = terms, templateId = templateId,
        )
        val lineItems = validLines.mapIndexed { i, l ->
            LineItem(docId = doc.id, description = l.description.trim(),
                qtyMilli = parseQtyMilli(l.qty) ?: 1000, rateCents = l.rateCents,
                discountBps = parsePercentBps(l.discountPct) ?: 0,
                taxBps = parsePercentBps(l.taxPct) ?: 0,
                taxName = l.taxName.ifBlank { profile.defaultTaxName },
                taxInclusive = l.taxInclusive,
                sortOrder = i)
        }
        actions.saveDocument(doc, lineItems) { id -> nav(Route.DocDetail(id)) }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (existing == null) "New " else "") +
                            if (isEstimate) "estimate" else "invoice",
                        style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                    existing?.let {
                        Text(it.number, style = MaterialTheme.typography.labelMedium,
                            fontFamily = com.singhsec.forgebill.ui.theme.HbPlexMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (existing != null) StatusStamp(existing.status)
            }
            Spacer(Modifier.height(6.dp))
            if (existing == null && !isEstimate && !state.isPro) {
                Text("Free plan: ${state.invoicesThisMonth(todayEpochDay())} of " +
                    "${Entitlements.FREE_INVOICES_PER_MONTH} invoices used this month.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.clients.isNotEmpty()) {
                PickerField("Client", clientName, state.clients.map { it.name }) { i ->
                    clientId = state.clients[i].id; clientName = state.clients[i].name
                }
                Spacer(Modifier.height(8.dp))
            }
            LabeledField("Client name", clientName, { clientName = it; clientId = 0 })
            Spacer(Modifier.height(8.dp))
            LabeledField("Job label (optional)", jobLabel, { jobLabel = it })
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField("Issued", issueDay, { issueDay = it }, Modifier.weight(1f))
                DateField(if (isEstimate) "Valid until" else "Due", dueDay,
                    { dueDay = it }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(7, 14, 30).forEach { days ->
                    LedgerFilterChip(selected = dueDay == issueDay + days,
                        onClick = { dueDay = issueDay + days },
                        label = { Text("NET $days", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) })
                }
                LedgerFilterChip(selected = dueDay == issueDay,
                    onClick = { dueDay = issueDay }, label = { Text("ON RECEIPT", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) })
            }
            SectionTitle("Line items")
            if (state.catalog.isNotEmpty()) {
                PickerField("Add from price list", "", state.catalog.map {
                    "${it.name} — ${Money.format(it.rateCents, profile.currency)}/${it.unit}"
                }) { i ->
                    val item = state.catalog[i]
                    lines.add(LineDraft(item.name, "1", item.rateCents, "",
                        if (item.taxBps > 0) bpsText(item.taxBps) else "",
                        profile.taxInclusive))
                }
            }
        }
        itemsIndexed(lines) { index, line ->
            LedgerCard(Modifier.fillMaxWidth(), accent = Hb.Safety,
                contentPadding = PaddingValues(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}".padStart(2, '0'),
                            style = MaterialTheme.typography.labelLarge, color = Hb.SafetyDeep)
                        Spacer(Modifier.width(8.dp))
                        Text("LINE", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { if (lines.size > 1) lines.removeAt(index) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove line")
                        }
                    }
                    LabeledField("Description", line.description,
                        { lines[index] = line.copy(description = it) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledField("Qty", line.qty, { lines[index] = line.copy(qty = it) },
                            Modifier.weight(1f), KeyboardType.Decimal)
                        MoneyField("Rate", line.rateCents,
                            { lines[index] = line.copy(rateCents = it) }, Modifier.weight(1.4f),
                            currency = currency)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledField("Disc. %", line.discountPct,
                            { lines[index] = line.copy(discountPct = it) },
                            Modifier.weight(1f), KeyboardType.Decimal)
                        LabeledField("${profile.defaultTaxName} %", line.taxPct,
                            { lines[index] = line.copy(taxPct = it) },
                            Modifier.weight(1f), KeyboardType.Decimal)
                        LedgerFilterChip(selected = line.taxInclusive,
                            onClick = { lines[index] = line.copy(taxInclusive = !line.taxInclusive) },
                            label = { Text("TAX INCL.", style = MaterialTheme.typography.labelMedium) })
                    }
                    LedgerDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("LINE TOTAL", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MoneyText(Money.lineTotalCents(parseQtyMilli(line.qty) ?: 0,
                            line.rateCents, parsePercentBps(line.discountPct) ?: 0),
                            currency, bold = true,
                            style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        item {
            HammerOutlineButton(onClick = {
                lines.add(LineDraft(taxPct = if (profile.defaultTaxBps > 0)
                    bpsText(profile.defaultTaxBps) else "", taxInclusive = profile.taxInclusive))
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null); Text(" ADD LINE", fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Invoice discount %", discountPct, { discountPct = it },
                    Modifier.weight(1f), KeyboardType.Decimal)
                LabeledField("Deposit %", depositPct, { depositPct = it },
                    Modifier.weight(1f), KeyboardType.Decimal)
            }
            Spacer(Modifier.height(10.dp))
            SteelPanel(Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
                Column {
                    Text("FOOTING", style = MaterialTheme.typography.labelSmall, color = Hb.Safety)
                    Spacer(Modifier.height(8.dp))
                    TotalsBlock(
                        subtotalCents = totals.subtotalCents,
                        discountCents = totals.discountCents,
                        taxCents = totals.taxCents,
                        taxLabel = profile.defaultTaxName,
                        totalCents = totals.totalCents,
                        currency = currency,
                        onSteel = true,
                    )
                }
            }
            SectionTitle("PDF template")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Classic", "Modern", "Minimal").forEachIndexed { i, name ->
                    val selected = templateId == i
                    Column(
                        Modifier.weight(1f)
                            .border(if (selected) 2.5.dp else 1.dp,
                                if (selected) Hb.Safety else MaterialTheme.colorScheme.outline,
                                androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable {
                                if (Entitlements.canUseTemplate(state.isPro, i)) templateId = i
                                else nav(Route.Paywall)
                            }
                            .padding(10.dp),
                    ) {
                        // Mini paper preview in the template's own language.
                        Box(Modifier.fillMaxWidth().height(54.dp)
                            .background(Hb.PaperRaised)
                            .border(1.dp, Hb.PaperLine)) {
                            Column(Modifier.padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth(if (i == 1) 1f else 0.55f).height(6.dp)
                                    .background(if (i == 2) Hb.PaperLine else Hb.Steel))
                                Box(Modifier.fillMaxWidth(0.85f).height(3.dp).background(Hb.PaperLine))
                                Box(Modifier.fillMaxWidth(0.7f).height(3.dp).background(Hb.PaperLine))
                                if (i != 2) Box(Modifier.fillMaxWidth(0.45f).height(5.dp)
                                    .background(Hb.Safety))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(name.uppercase(), style = MaterialTheme.typography.labelMedium,
                            maxLines = 1)
                        if (i > 0 && !state.isPro) ProBadge()
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LabeledField("Notes", notes, { notes = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            LabeledField("Terms", terms, { terms = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(24.dp))
        }
    }
    // Anchored footing + save: the total never scrolls away from the thumb.
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        .padding(horizontal = 16.dp, vertical = 12.dp)) {
        Column {
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text("TOTAL", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(totals.totalCents, currency, bold = true,
                    style = MaterialTheme.typography.titleLarge)
            }
            HammerButton(onClick = { save() }, modifier = Modifier.weight(1f), height = 62.dp) {
                Text(if (existing == null)
                    "SAVE ${if (isEstimate) "ESTIMATE" else "INVOICE"}"
                    else "SAVE CHANGES", fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
        }
    }
    }
}
