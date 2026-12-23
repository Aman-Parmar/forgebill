package com.singhsec.forgebill.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Entitlements
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.TimerMath
import com.singhsec.forgebill.core.formatDuration
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.TimeEntry
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TimerScreen(state: AppState, actions: Actions, nav: (Route) -> Unit) {
    val open = state.openEntry
    var clientId by remember { mutableStateOf(0L) }
    var clientName by remember { mutableStateOf("") }
    var job by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(open?.isRunning) {
        while (open?.isRunning == true) { delay(1000); now = System.currentTimeMillis() }
    }
    val finished = state.timeEntries.filter { !it.isOpen }
    val unbilled = finished.filter { it.billedDocId == 0L }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Job timer", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text("Time rounds to ${state.settings.timerIncrementMinutes}-minute billable " +
                "increments at ${Money.format(state.settings.hourlyRateCents, state.profile.currency)}/hr. " +
                "Start and stop from your Wear OS watch too (Pro).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            if (open != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(listOf(open.clientName, open.jobLabel)
                            .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Job" },
                            fontWeight = FontWeight.Bold)
                        Text(formatDuration(open.elapsedSeconds(now)),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold)
                        val billable = TimerMath.billableMinutes(open.elapsedSeconds(now),
                            state.settings.timerIncrementMinutes)
                        Text("Billable: ${TimerMath.billableHoursText(billable)} hrs · " +
                            Money.format(TimerMath.amountCents(billable, open.rateCents),
                                state.profile.currency),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (open.isRunning) {
                                OutlinedButton(onClick = { actions.pauseTimer(open) },
                                    modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Pause, contentDescription = null)
                                    Text(" Pause")
                                }
                            } else {
                                OutlinedButton(onClick = { actions.resumeTimer(open) },
                                    modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                    Text(" Resume")
                                }
                            }
                            Button(onClick = { actions.stopTimer(open) },
                                modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Stop, contentDescription = null)
                                Text(" Stop")
                            }
                        }
                    }
                }
            } else {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.clients.isNotEmpty()) {
                            PickerField("Client", clientName, state.clients.map { it.name }) { i ->
                                clientId = state.clients[i].id
                                clientName = state.clients[i].name
                            }
                        }
                        LabeledField("Client name", clientName, { clientName = it; clientId = 0 })
                        LabeledField("Job (e.g. Kitchen rewire)", job, { job = it })
                        Button(onClick = { actions.startTimer(clientId, clientName, job) },
                            modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Text(" Start timer")
                        }
                    }
                }
            }
            SectionTitle("Time entries")
            if (unbilled.isNotEmpty()) {
                val chosen = finished.filter { it.id in selected }
                Button(onClick = {
                    if (chosen.isNotEmpty()) {
                        if (!Entitlements.canCreateInvoice(state.isPro,
                                state.invoicesThisMonth(todayEpochDay()))) nav(Route.Paywall)
                        else actions.addTimeToInvoice(chosen) {
                            selected = emptySet(); nav(Route.DocDetail(it))
                        }
                    }
                }, enabled = chosen.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    Text("Add selected time to invoice (${chosen.size})")
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        if (finished.isEmpty()) {
            item { EmptyState("No time logged yet",
                "Start the timer on site, stop when done, then turn time into invoice lines in one tap.") }
        }
        items(finished, key = { it.id }) { entry ->
            TimeEntryRow(state, entry,
                selected = entry.id in selected,
                onToggle = {
                    selected = if (entry.id in selected) selected - entry.id
                    else selected + entry.id
                },
                onDelete = { actions.deleteTimeEntry(entry) })
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun TimeEntryRow(state: AppState, entry: TimeEntry, selected: Boolean,
                         onToggle: () -> Unit, onDelete: () -> Unit) {
    val billable = TimerMath.billableMinutes(entry.elapsedSeconds(System.currentTimeMillis()),
        state.settings.timerIncrementMinutes)
    val whenText = Instant.ofEpochMilli(entry.startMs).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (entry.billedDocId == 0L) {
                Checkbox(checked = selected, onCheckedChange = { onToggle() })
            } else {
                Icon(Icons.Filled.Check, contentDescription = "Billed",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(listOf(entry.clientName, entry.jobLabel).filter { it.isNotBlank() }
                    .joinToString(" · ").ifBlank { "Job" }, fontWeight = FontWeight.Bold)
                Text("$whenText · ${formatDuration(entry.elapsedSeconds(System.currentTimeMillis()))} " +
                    "→ ${TimerMath.billableHoursText(billable)} billable hrs" +
                    if (entry.billedDocId != 0L) " · billed" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entry.notes.isNotBlank()) Text(entry.notes,
                    style = MaterialTheme.typography.bodySmall)
            }
            MoneyText(TimerMath.amountCents(billable, entry.rateCents),
                state.profile.currency, bold = true)
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete entry")
            }
        }
    }
}

@Composable
fun ClientsScreen(state: AppState, actions: Actions, nav: (Route) -> Unit) {
    var query by remember { mutableStateOf("") }
    val clients = state.clients.filter {
        query.isBlank() || it.name.lowercase().contains(query.lowercase())
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Clients", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            if (!state.isPro) Text(
                "Free plan: ${state.clients.size} of ${Entitlements.FREE_CLIENTS} clients.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = query, onValueChange = { query = it },
                label = { Text("Search clients") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(10.dp))
            Button(onClick = {
                if (Entitlements.canAddClient(state.isPro, state.clients.size))
                    nav(Route.ClientEdit(0)) else nav(Route.Paywall)
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null); Text(" Add client")
            }
        }
        if (clients.isEmpty()) {
            item { EmptyState("No clients yet", "Add the people you bill. Their details stay on this phone.") }
        }
        items(clients, key = { it.id }) { client ->
            val clientDocs = state.documents.filter { it.clientId == client.id }
            Card(Modifier.fillMaxWidth().clickable { nav(Route.ClientEdit(client.id)) }) {
                Column(Modifier.padding(14.dp)) {
                    Text(client.name, fontWeight = FontWeight.Bold)
                    Text(listOf(client.email, client.phone).filter { it.isNotBlank() }
                        .joinToString(" · ").ifBlank { "No contact details" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${clientDocs.size} document(s)",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun ClientEditScreen(state: AppState, actions: Actions, clientId: Long, back: () -> Unit) {
    val existing = state.clients.firstOrNull { it.id == clientId }
    var name by remember(clientId) { mutableStateOf(existing?.name ?: "") }
    var email by remember(clientId) { mutableStateOf(existing?.email ?: "") }
    var phone by remember(clientId) { mutableStateOf(existing?.phone ?: "") }
    var address by remember(clientId) { mutableStateOf(existing?.address ?: "") }
    var notes by remember(clientId) { mutableStateOf(existing?.notes ?: "") }
    var showDelete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            Text(if (existing == null) "New client" else "Edit client",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        LabeledField("Name / business", name, { name = it })
        LabeledField("Email", email, { email = it })
        LabeledField("Phone", phone, { phone = it })
        LabeledField("Address", address, { address = it }, singleLine = false, minLines = 2)
        LabeledField("Notes", notes, { notes = it }, singleLine = false, minLines = 2)
        Button(onClick = {
            if (name.isNotBlank()) {
                actions.saveClient((existing ?: Client(name = name)).copy(
                    name = name.trim(), email = email.trim(), phone = phone.trim(),
                    address = address.trim(), notes = notes.trim()))
                back()
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Save client") }
        if (existing != null) {
            OutlinedButton(onClick = { showDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Delete, contentDescription = null); Text(" Delete client")
            }
            Text("Deleting a client does not delete their invoices.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (showDelete && existing != null) {
        AlertDialog(onDismissRequest = { showDelete = false },
            title = { Text("Delete ${existing.name}?") },
            confirmButton = {
                TextButton(onClick = { showDelete = false; actions.deleteClient(existing); back() }) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } })
    }
}
