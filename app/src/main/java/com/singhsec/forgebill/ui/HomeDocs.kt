package com.singhsec.forgebill.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.formatDuration
import com.singhsec.forgebill.core.outstandingCents
import com.singhsec.forgebill.core.overdueCents
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.core.totals
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(state: AppState, nav: (Route) -> Unit) {
    val today = todayEpochDay()
    val currency = state.profile.currency
    val outstanding = outstandingCents(state.documents, state.lines, state.payments, today, currency)
    val overdue = overdueCents(state.documents, state.lines, state.payments, today, currency)
    val monthStart = java.time.LocalDate.ofEpochDay(today).withDayOfMonth(1).toEpochDay()
    val currencyDocIds = state.documents.filter { it.currency == currency }
        .map { it.id }.toSet()
    val paidThisMonth = state.payments.filter {
        it.docId in currencyDocIds && it.epochDay in monthStart..today
    }.sumOf { it.amountCents }
    val recent = state.documents.take(6)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Text(state.profile.name.ifBlank { "HammerBill" },
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Invoices, estimates & job timer — fully offline, no account.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Outstanding", Money.format(outstanding, currency), Modifier.weight(1f))
                StatCard("Paid this month", Money.format(paidThisMonth, currency), Modifier.weight(1f))
            }
            if (overdue > 0) {
                Spacer(Modifier.height(10.dp))
                Card(colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().clickable { nav(Route.Documents) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null,
                            tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("${Money.format(overdue, currency)} overdue — tap to follow up",
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { nav(Route.DocEdit(0, DocKind.INVOICE)) },
                    modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" Invoice", maxLines = 1, softWrap = false)
                }
                Button(onClick = { nav(Route.DocEdit(0, DocKind.ESTIMATE)) },
                    modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" Estimate", maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.OutlinedButton(onClick = { nav(Route.Timer) },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text(" Job timer", maxLines = 1, softWrap = false)
            }
            state.openEntry?.let { entry ->
                Spacer(Modifier.height(10.dp))
                RunningTimerCard(state, onClick = { nav(Route.Timer) })
            }
            SectionTitle("Recent documents")
        }
        if (recent.isEmpty()) {
            item {
                EmptyState("No invoices yet",
                    "Create your first invoice in under a minute. It stays on this phone — no account, no server.",
                    "Create invoice") { nav(Route.DocEdit(0, DocKind.INVOICE)) }
            }
        }
        items(recent, key = { it.id }) { doc ->
            DocumentRow(state, doc) { nav(Route.DocDetail(doc.id)) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun RunningTimerCard(state: AppState, onClick: () -> Unit) {
    val entry = state.openEntry ?: return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(entry.isRunning) {
        while (entry.isRunning) { delay(1000); now = System.currentTimeMillis() }
    }
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(if (entry.isRunning) "Timer running" else "Timer paused",
                    style = MaterialTheme.typography.labelMedium)
                Text(listOf(entry.clientName, entry.jobLabel).filter { it.isNotBlank() }
                    .joinToString(" · ").ifBlank { "Job" }, fontWeight = FontWeight.Bold)
            }
            Text(formatDuration(entry.elapsedSeconds(now)),
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DocumentRow(state: AppState, doc: Document, onClick: () -> Unit) {
    val today = todayEpochDay()
    val status = doc.effectiveStatus(state.lines, state.payments, today)
    val total = doc.totals(state.lines).totalCents
    val balance = doc.balanceCents(state.lines, state.payments)
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("${doc.number} · ${doc.clientName.ifBlank { "Client" }}",
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusChip(status)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${if (doc.kind == DocKind.ESTIMATE) "Estimate" else "Invoice"} · " +
                    "due ${formatDay(doc.dueEpochDay)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                Text(
                    if (doc.kind == DocKind.INVOICE && status != DocStatus.PAID && balance != total)
                        "${Money.format(balance, doc.currency)} due"
                    else Money.format(total, doc.currency),
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DocumentsScreen(state: AppState, nav: (Route) -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    val today = todayEpochDay()
    val filters = listOf("All", "Invoices", "Estimates", "Outstanding", "Overdue", "Paid", "Drafts")
    val docs = state.documents.filter { doc ->
        val status = doc.effectiveStatus(state.lines, state.payments, today)
        val matchesFilter = when (filter) {
            "Invoices" -> doc.kind == DocKind.INVOICE
            "Estimates" -> doc.kind == DocKind.ESTIMATE
            "Outstanding" -> status in setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE)
            "Overdue" -> status == DocStatus.OVERDUE
            "Paid" -> status == DocStatus.PAID
            "Drafts" -> status == DocStatus.DRAFT
            else -> true
        }
        val q = query.trim().lowercase()
        matchesFilter && (q.isEmpty() || doc.number.lowercase().contains(q) ||
            doc.clientName.lowercase().contains(q) || doc.jobLabel.lowercase().contains(q))
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Documents", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = query, onValueChange = { query = it },
                label = { Text("Search number, client, job") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(8.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()) {
                filters.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f },
                        label = { Text(f, maxLines = 1, softWrap = false) })
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { nav(Route.DocEdit(0, DocKind.INVOICE)) },
                    modifier = Modifier.weight(1f)) { Text("New invoice") }
                Button(onClick = { nav(Route.DocEdit(0, DocKind.ESTIMATE)) },
                    modifier = Modifier.weight(1f)) { Text("New estimate") }
            }
        }
        if (docs.isEmpty()) {
            item { EmptyState("Nothing here", "No documents match. Create an invoice or estimate to get started.") }
        }
        items(docs, key = { it.id }) { doc ->
            DocumentRow(state, doc) { nav(Route.DocDetail(doc.id)) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
