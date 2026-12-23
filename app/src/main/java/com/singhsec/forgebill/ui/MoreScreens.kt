package com.singhsec.forgebill.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.TimerMath
import com.singhsec.forgebill.core.bpsText
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.parsePercentBps
import com.singhsec.forgebill.core.parseQtyMilli
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.CatalogItem
import com.singhsec.forgebill.data.Expense
import com.singhsec.forgebill.data.Mileage
import com.singhsec.forgebill.data.Recurring
import com.singhsec.forgebill.ui.theme.Hb
import java.io.File

@Composable
fun ScreenHeader(title: String, back: () -> Unit) {
    Column {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun copyUriToFiles(context: android.content.Context, uri: Uri, prefix: String): String {
    return try {
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(dir, "$prefix-${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        file.absolutePath
    } catch (e: Exception) { "" }
}

@Composable
fun ExpensesScreen(state: AppState, actions: Actions, nav: (Route) -> Unit, back: () -> Unit) {
    var editing by remember { mutableStateOf<Expense?>(null) }
    var showForm by remember { mutableStateOf(false) }
    val total = state.expenses.sumOf { it.amountCents }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Expenses", back)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("TOTAL RECORDED  ", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(total, state.profile.currency, bold = true,
                    style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(8.dp))
            HammerButton(onClick = {
                if (state.isPro) { editing = null; showForm = true } else nav(Route.Paywall)
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(if (state.isPro) " ADD EXPENSE" else " ADD EXPENSE · PRO", fontWeight = FontWeight.Black)
            }
        }
        if (state.expenses.isEmpty()) {
            item { EmptyState("No expenses yet",
                "Materials, fuel, fees — per job.") }
        }
        items(state.expenses, key = { it.id }) { expense ->
            LedgerCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${expense.category} · ${expense.vendor}".trim(' ', '·'),
                            fontWeight = FontWeight.Bold)
                        Text("${formatDay(expense.epochDay)}" +
                            if (expense.jobLabel.isNotBlank()) " · ${expense.jobLabel}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (expense.receiptPath.isNotBlank())
                            Text("Receipt attached", style = MaterialTheme.typography.bodySmall)
                    }
                    MoneyText(expense.amountCents, state.profile.currency, bold = true)
                    IconButton(onClick = { editing = expense; showForm = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit expense")
                    }
                    IconButton(onClick = { actions.deleteExpense(expense) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete expense")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if (showForm) ExpenseForm(state, actions, editing) { showForm = false }
}

@Composable
private fun ExpenseForm(state: AppState, actions: Actions, existing: Expense?,
                        dismiss: () -> Unit) {
    val context = LocalContext.current
    var amount by remember { mutableStateOf(existing?.amountCents ?: 0L) }
    var category by remember { mutableStateOf(existing?.category ?: "Materials") }
    var vendor by remember { mutableStateOf(existing?.vendor ?: "") }
    var job by remember { mutableStateOf(existing?.jobLabel ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var day by remember { mutableStateOf(existing?.epochDay ?: todayEpochDay()) }
    var receipt by remember { mutableStateOf(existing?.receiptPath ?: "") }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) receipt = copyUriToFiles(context, uri, "receipt")
    }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(if (existing == null) "Add expense" else "Edit expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyField("Amount", amount, { amount = it })
                PickerField("Category", category,
                    listOf("Materials", "Fuel", "Tools", "Subcontractor", "Fees", "Other")) {
                    category = listOf("Materials", "Fuel", "Tools", "Subcontractor", "Fees", "Other")[it]
                }
                LabeledField("Vendor", vendor, { vendor = it })
                LabeledField("Job label", job, { job = it })
                DateField("Date", day, { day = it })
                LabeledField("Notes", notes, { notes = it })
                HammerOutlineButton(onClick = {
                    picker.launch(PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (receipt.isBlank()) "Attach receipt photo" else "Receipt attached ✓")
                }
                if (receipt.isNotBlank()) {
                    val bmp = remember(receipt) {
                        val bounds = android.graphics.BitmapFactory.Options()
                            .apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeFile(receipt, bounds)
                        var sample = 1
                        while (bounds.outWidth / (sample * 2) >= 600 ||
                            bounds.outHeight / (sample * 2) >= 600) sample *= 2
                        android.graphics.BitmapFactory.decodeFile(receipt,
                            android.graphics.BitmapFactory.Options()
                                .apply { inSampleSize = sample })
                    }
                    bmp?.let {
                        Image(it.asImageBitmap(), contentDescription = "Receipt photo",
                            modifier = Modifier.size(120.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (amount > 0) actions.saveExpense((existing ?: Expense(epochDay = day,
                    amountCents = amount)).copy(epochDay = day, amountCents = amount,
                    category = category, vendor = vendor, jobLabel = job, notes = notes,
                    receiptPath = receipt))
                dismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
fun MileageScreen(state: AppState, actions: Actions, nav: (Route) -> Unit, back: () -> Unit) {
    var showForm by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val totalMiles = state.mileage.sumOf { it.milesMilli }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Mileage", back)
            Text("${qtyText(totalMiles)} miles · no location tracking",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            HammerButton(onClick = {
                if (state.isPro) showForm = true else nav(Route.Paywall)
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(if (state.isPro) " LOG TRIP" else " LOG TRIP · PRO", fontWeight = FontWeight.Black)
            }
            val chosen = state.mileage.filter { it.id in selected && it.billedDocId == 0L }
            if (chosen.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                HammerButton(onClick = {
                    if (!com.singhsec.forgebill.core.Entitlements.canCreateInvoice(
                            state.isPro, state.invoicesThisMonth(
                                com.singhsec.forgebill.core.todayEpochDay()))) {
                        nav(Route.Paywall)
                    } else actions.addMileageToInvoice(chosen) {
                        selected = emptySet(); nav(Route.DocDetail(it))
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("ADD MILEAGE TO INVOICE (${chosen.size})", fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
        if (state.mileage.isEmpty()) {
            item { EmptyState("No trips yet",
                "Log trips. Bill the miles.") }
        }
        items(state.mileage, key = { it.id }) { trip ->
            LedgerCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (trip.billedDocId == 0L) Checkbox(checked = trip.id in selected,
                        onCheckedChange = {
                            selected = if (trip.id in selected) selected - trip.id
                            else selected + trip.id
                        })
                    Column(Modifier.weight(1f)) {
                        Text(listOf(trip.clientName, trip.jobLabel)
                            .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Trip" },
                            fontWeight = FontWeight.Bold)
                        Text("${formatDay(trip.epochDay)} · ${qtyText(trip.milesMilli)} mi @ " +
                            Money.format(trip.ratePerMileCents, state.profile.currency) +
                            if (trip.billedDocId != 0L) " · billed" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MoneyText(TimerMath.mileageCents(trip.milesMilli, trip.ratePerMileCents),
                        state.profile.currency, bold = true)
                    IconButton(onClick = { actions.deleteMileage(trip) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete trip")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if (showForm) {
        var clientName by remember { mutableStateOf("") }
        var clientId by remember { mutableStateOf(0L) }
        var job by remember { mutableStateOf("") }
        var startOdo by remember { mutableStateOf("") }
        var endOdo by remember { mutableStateOf("") }
        var miles by remember { mutableStateOf("") }
        var rate by remember { mutableStateOf(state.settings.mileageRateCents) }
        var day by remember { mutableStateOf(todayEpochDay()) }
        AlertDialog(onDismissRequest = { showForm = false },
            title = { Text("Log trip") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.clients.isNotEmpty()) PickerField("Client", clientName,
                        state.clients.map { it.name }) { i ->
                        clientId = state.clients[i].id; clientName = state.clients[i].name
                    }
                    LabeledField("Client name", clientName, { clientName = it; clientId = 0 })
                    LabeledField("Job label", job, { job = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledField("Odometer start", startOdo, { startOdo = it },
                            Modifier.weight(1f), KeyboardType.Decimal)
                        LabeledField("Odometer end", endOdo, { endOdo = it },
                            Modifier.weight(1f), KeyboardType.Decimal)
                    }
                    LabeledField("Or miles driven", miles, { miles = it },
                        keyboard = KeyboardType.Decimal)
                    MoneyField("Rate per mile", rate, { rate = it })
                    DateField("Date", day, { day = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val start = (parseQtyMilli(startOdo) ?: 0).coerceAtLeast(0)
                    val end = (parseQtyMilli(endOdo) ?: 0).coerceAtLeast(0)
                    val driven = if (end > start) end - start
                        else (parseQtyMilli(miles) ?: 0).coerceAtLeast(0)
                    if (driven > 0) actions.saveMileage(Mileage(epochDay = day,
                        clientId = clientId, clientName = clientName, jobLabel = job,
                        startOdoMilli = start, endOdoMilli = end, milesMilli = driven,
                        ratePerMileCents = rate))
                    showForm = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text("Cancel") } })
    }
}

@Composable
fun CatalogScreen(state: AppState, actions: Actions, back: () -> Unit) {
    var editing by remember { mutableStateOf<CatalogItem?>(null) }
    var showForm by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Price list", back)
            Spacer(Modifier.height(8.dp))
            HammerButton(onClick = { editing = null; showForm = true },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null); Text(" ADD ITEM", fontWeight = FontWeight.Black)
            }
        }
        if (state.catalog.isEmpty()) {
            item { EmptyState("No saved items yet",
                "Call-out fee, hourly rate, common materials.") }
        }
        items(state.catalog, key = { it.id }) { item ->
            LedgerCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.Bold)
                        if (item.description.isNotBlank()) Text(item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${Money.format(item.rateCents, state.profile.currency)}/${item.unit}",
                        fontWeight = FontWeight.Bold)
                    IconButton(onClick = { editing = item; showForm = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit item")
                    }
                    IconButton(onClick = { actions.deleteCatalog(item) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete item")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if (showForm) {
        var name by remember { mutableStateOf(editing?.name ?: "") }
        var desc by remember { mutableStateOf(editing?.description ?: "") }
        var rate by remember { mutableStateOf(editing?.rateCents ?: 0L) }
        var unit by remember { mutableStateOf(editing?.unit ?: "each") }
        var taxPct by remember { mutableStateOf(
            editing?.let { if (it.taxBps > 0) bpsText(it.taxBps) else "" } ?: "") }
        AlertDialog(onDismissRequest = { showForm = false },
            title = { Text(if (editing == null) "Add item" else "Edit item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledField("Name", name, { name = it })
                    LabeledField("Description", desc, { desc = it })
                    MoneyField("Rate", rate, { rate = it })
                    PickerField("Unit", unit, listOf("each", "hour", "day", "mile", "job")) {
                        unit = listOf("each", "hour", "day", "mile", "job")[it]
                    }
                    LabeledField("Tax %", taxPct, { taxPct = it }, keyboard = KeyboardType.Decimal)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) actions.saveCatalog(
                        (editing ?: CatalogItem(name = name)).copy(name = name.trim(),
                            description = desc, rateCents = rate, unit = unit,
                            taxBps = (parsePercentBps(taxPct) ?: 0).coerceIn(0, 10000)))
                    showForm = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text("Cancel") } })
    }
}

@Composable
fun RecurringScreen(state: AppState, actions: Actions, nav: (Route) -> Unit, back: () -> Unit) {
    var showForm by remember { mutableStateOf(false) }
    // Notification permission is asked only after the first reminder is set.
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Recurring invoices", back)
            Text("Reminders only. Nothing sends automatically.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            HammerButton(onClick = {
                if (state.isPro) showForm = true else nav(Route.Paywall)
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(if (state.isPro) " NEW RECURRING TEMPLATE" else " NEW TEMPLATE · PRO", fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
        if (state.recurring.isEmpty()) {
            item { EmptyState("No recurring templates",
                "Retainers and maintenance plans.") }
        }
        items(state.recurring, key = { it.id }) { rec ->
            val template = state.documents.firstOrNull { it.id == rec.templateDocId }
            LedgerCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rec.label, fontWeight = FontWeight.Bold)
                            Text("Every ${rec.frequencyDays} days · next ${formatDay(rec.nextEpochDay)}" +
                                (template?.let { " · from ${it.number}" }
                                    ?: " · template invoice was deleted"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = rec.active,
                            onCheckedChange = { actions.saveRecurring(rec.copy(active = it)) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HammerButton(onClick = {
                            if (template == null) return@HammerButton
                            if (!com.singhsec.forgebill.core.Entitlements.canCreateInvoice(
                                    state.isPro, state.invoicesThisMonth(
                                        com.singhsec.forgebill.core.todayEpochDay()))) {
                                nav(Route.Paywall)
                            } else actions.issueRecurring(rec) { nav(Route.DocDetail(it)) }
                        }, modifier = Modifier.weight(1f),
                            enabled = template != null) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Text(" ISSUE NOW", fontWeight = FontWeight.Black)
                        }
                        HammerOutlineButton(onClick = { actions.deleteRecurring(rec) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete template")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    if (showForm) {
        var label by remember { mutableStateOf("") }
        var templateId by remember { mutableStateOf(0L) }
        var templateLabel by remember { mutableStateOf("") }
        var frequency by remember { mutableStateOf("30") }
        var nextDay by remember { mutableStateOf(todayEpochDay() + 30) }
        val invoices = state.documents.filter {
            it.kind == com.singhsec.forgebill.data.DocKind.INVOICE }
        AlertDialog(onDismissRequest = { showForm = false },
            title = { Text("Recurring template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledField("Label (e.g. Monthly retainer)", label, { label = it })
                    if (invoices.isNotEmpty()) PickerField("Based on invoice", templateLabel,
                        invoices.map { "${it.number} · ${it.clientName}" }) { i ->
                        templateId = invoices[i].id
                        templateLabel = "${invoices[i].number} · ${invoices[i].clientName}"
                    } else Text("Create an invoice first — it becomes the template.",
                        style = MaterialTheme.typography.bodySmall)
                    LabeledField("Every N days", frequency, { frequency = it },
                        keyboard = KeyboardType.Number)
                    DateField("Next issue date", nextDay, { nextDay = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (label.isNotBlank() && templateId != 0L) {
                        actions.saveRecurring(
                            Recurring(label = label.trim(), templateDocId = templateId,
                                clientId = invoices.firstOrNull { it.id == templateId }?.clientId ?: 0,
                                frequencyDays = frequency.toIntOrNull()?.coerceAtLeast(1) ?: 30,
                                nextEpochDay = nextDay))
                        if (!state.settings.remindersEnabled) {
                            actions.saveSettings(
                                state.settings.copy(remindersEnabled = true))
                            notifPermission.launch(
                                android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    showForm = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text("Cancel") } })
    }
}
