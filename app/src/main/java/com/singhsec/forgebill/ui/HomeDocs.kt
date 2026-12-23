package com.singhsec.forgebill.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.singhsec.forgebill.ui.theme.Hb
import kotlinx.coroutines.delay

/**
 * Home is a command board, not a dashboard: one huge outstanding readout on a
 * steel plate, instrument strip underneath, glove-sized actions, then the
 * work-order ledger. Built to be read in sunlight with one thumb.
 */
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
    val openCount = state.documents.count { doc ->
        doc.kind == DocKind.INVOICE &&
            doc.effectiveStatus(state.lines, state.payments, today) in
            setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE)
    }
    val recent = state.documents.take(6)

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Eyebrow("Jobsite ledger · offline · no account")
            Spacer(Modifier.height(6.dp))
            Text(
                state.profile.name.ifBlank { "HammerBill" }.uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                maxLines = 2,
            )
            Spacer(Modifier.height(14.dp))

            // The hero: what you're owed, instrument-sized.
            SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                Column {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("OUTSTANDING", style = MaterialTheme.typography.labelLarge,
                                color = Hb.Safety)
                            Text("$openCount OPEN", style = MaterialTheme.typography.labelMedium,
                                color = Hb.Paper.copy(alpha = 0.65f))
                        }
                        Spacer(Modifier.height(4.dp))
                        AnimatedMoneyText(
                            outstanding, currency,
                            style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp),
                            color = Hb.Paper,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)
                                .clickable(enabled = overdue > 0) { nav(Route.Documents) }) {
                                Text("OVERDUE", style = MaterialTheme.typography.labelSmall,
                                    color = Hb.Paper.copy(alpha = 0.6f))
                                MoneyText(overdue, currency, bold = true,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (overdue > 0) Color(0xFFFF8A80) else Hb.Paper)
                                if (overdue > 0) Text("Tap to follow up",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Hb.Paper.copy(alpha = 0.6f))
                            }
                            Box(Modifier.width(1.dp).height(52.dp)
                                .background(Hb.SteelLine))
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("PAID THIS MONTH",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Hb.Paper.copy(alpha = 0.6f))
                                MoneyText(paidThisMonth, currency, bold = true,
                                    style = MaterialTheme.typography.titleLarge, color = Hb.Paper)
                                Text("Received, not promised",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Hb.Paper.copy(alpha = 0.6f))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                    HazardStripe()
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HammerButton(onClick = { nav(Route.DocEdit(0, DocKind.INVOICE)) },
                    modifier = Modifier.weight(1.25f), height = 64.dp) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" INVOICE", fontWeight = FontWeight.Black, maxLines = 1)
                }
                HammerButton(onClick = { nav(Route.DocEdit(0, DocKind.ESTIMATE)) },
                    modifier = Modifier.weight(1f), height = 64.dp,
                    containerColor = Hb.Steel, contentColor = Hb.Paper) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" ESTIMATE", fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (state.openEntry != null) {
                RunningTimerCard(state, onClick = { nav(Route.Timer) })
            } else {
                HammerOutlineButton(onClick = { nav(Route.Timer) },
                    modifier = Modifier.fillMaxWidth(), height = 60.dp) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text("  START JOB TIMER", fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
            SectionTitle("Work orders")
        }
        if (recent.isEmpty()) {
            item {
                EmptyState(
                    "No work orders yet",
                    "Write your first invoice in under a minute — client, lines, done. " +
                        "It lives on this phone. No account, no server, no chasing a login on site.",
                    "Create invoice",
                ) { nav(Route.DocEdit(0, DocKind.INVOICE)) }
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
    SteelPanel(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(12.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (entry.isRunning) Hb.Safety else Hb.StampGrey),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (entry.isRunning) "ON THE CLOCK" else "TIMER PAUSED",
                    style = MaterialTheme.typography.labelSmall, color = Hb.Safety)
                Text(
                    listOf(entry.clientName, entry.jobLabel).filter { it.isNotBlank() }
                        .joinToString(" · ").ifBlank { "Job" },
                    fontWeight = FontWeight.Bold, color = Hb.Paper, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                formatDuration(entry.elapsedSeconds(now)),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFeatureSettings = "tnum"),
                color = Hb.Paper, maxLines = 1,
            )
        }
    }
}

/**
 * A work-order row: status rail, stamped status, serial number, and the amount
 * set like a ledger figure. Scannable down a list at arm's length.
 */
@Composable
fun DocumentRow(state: AppState, doc: Document, onClick: () -> Unit) {
    val today = todayEpochDay()
    val status = doc.effectiveStatus(state.lines, state.payments, today)
    val total = doc.totals(state.lines).totalCents
    val balance = doc.balanceCents(state.lines, state.payments)
    val showBalance = doc.kind == DocKind.INVOICE && status != DocStatus.PAID && balance != total
    LedgerCard(
        Modifier.fillMaxWidth(),
        accent = statusColor(status),
        onClick = onClick,
        contentPadding = PaddingValues(start = 18.dp, end = 14.dp, top = 13.dp, bottom = 13.dp),
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DocNumber(doc.number,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (doc.kind == DocKind.ESTIMATE) "ESTIMATE" else "INVOICE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                StatusStamp(status)
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(doc.clientName.ifBlank { "Client" },
                        style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Text(
                        listOf(doc.jobLabel,
                            "${if (doc.kind == DocKind.ESTIMATE) "Valid to" else "Due"} " +
                                formatDay(doc.dueEpochDay))
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status == DocStatus.OVERDUE) Hb.StampRed
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (status == DocStatus.OVERDUE) FontWeight.Bold
                        else FontWeight.Normal,
                        maxLines = 2,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(
                        if (showBalance) balance else total, doc.currency, bold = true,
                        style = MaterialTheme.typography.titleLarge,
                        color = if (status == DocStatus.OVERDUE) Hb.StampRed
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    if (showBalance) Text("BALANCE DUE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Eyebrow("${state.documents.size} on file")
            Spacer(Modifier.height(4.dp))
            Text("WORK ORDERS", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search number, client, job") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = RoundedCornerShape(3.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filters.forEach { f ->
                    LedgerFilterChip(selected = filter == f, onClick = { filter = f },
                        label = {
                            Text(f.uppercase(), style = MaterialTheme.typography.labelMedium,
                                maxLines = 1)
                        })
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HammerButton(onClick = { nav(Route.DocEdit(0, DocKind.INVOICE)) },
                    modifier = Modifier.weight(1.25f), height = 60.dp) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" NEW INVOICE", fontWeight = FontWeight.Black, maxLines = 1)
                }
                HammerButton(onClick = { nav(Route.DocEdit(0, DocKind.ESTIMATE)) },
                    modifier = Modifier.weight(1f), height = 60.dp,
                    containerColor = Hb.Steel, contentColor = Hb.Paper) {
                    Text("ESTIMATE", fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
            Spacer(Modifier.height(2.dp))
        }
        if (docs.isEmpty()) {
            item {
                EmptyState(
                    "Nothing on this hook",
                    "No work orders match. Clear the search, or write a new invoice " +
                        "and get it sent before you leave the driveway.",
                    "New invoice",
                ) { nav(Route.DocEdit(0, DocKind.INVOICE)) }
            }
        }
        items(docs, key = { it.id }) { doc ->
            DocumentRow(state, doc) { nav(Route.DocDetail(doc.id)) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
