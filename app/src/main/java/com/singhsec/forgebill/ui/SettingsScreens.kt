package com.singhsec.forgebill.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Products
import com.singhsec.forgebill.core.bpsText
import com.singhsec.forgebill.core.parsePercentBps
import com.singhsec.forgebill.data.Export
import com.singhsec.forgebill.ui.theme.Hb
import java.io.File

const val PRIVACY_URL = "https://forgebill.singhsec.com/forgebill-privacy"
const val SUPPORT_URL = "https://forgebill.singhsec.com/forgebill-support"
const val SUPPORT_EMAIL = "support@singhsec.com"

@Composable
private fun MoreRow(icon: ImageVector, title: String, subtitle: String,
                    pro: Boolean = false, isPro: Boolean = true, onClick: () -> Unit) {
    LedgerCard(Modifier.fillMaxWidth(), onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp)
                .background(Hb.Steel, androidx.compose.foundation.shape.RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Hb.Safety)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp)
                    .background(Hb.Safety))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (pro && !isPro) ProBadge()
            Text("  ›", style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MoreScreen(state: AppState, nav: (Route) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Eyebrow(state.profile.name.ifBlank { "HammerBill" })
            Spacer(Modifier.height(4.dp))
            Text("TOOLBOX", style = MaterialTheme.typography.headlineLarge)
            Text("Everything else in the truck, in one place.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
        item { MoreRow(Icons.Filled.Business, "Business profile",
            "Name, logo, tax, numbering, templates") { nav(Route.Profile) } }
        item { MoreRow(Icons.Filled.Inventory, "Price list",
            "Saved services and rates") { nav(Route.Catalog) } }
        item { MoreRow(Icons.Filled.Receipt, "Expenses",
            "Materials, fuel, receipts per job", pro = true, isPro = state.isPro) {
            nav(Route.Expenses) } }
        item { MoreRow(Icons.Filled.DirectionsCar, "Mileage",
            "Manual odometer trips, billable", pro = true, isPro = state.isPro) {
            nav(Route.Mileage) } }
        item { MoreRow(Icons.Filled.Repeat, "Recurring invoices",
            "Templates with issue reminders", pro = true, isPro = state.isPro) {
            nav(Route.Recurring) } }
        item { MoreRow(Icons.Filled.BarChart, "Reports",
            "Revenue, aging, tax, job profit", pro = true, isPro = state.isPro) {
            nav(Route.Reports) } }
        item { MoreRow(Icons.Filled.Star,
            if (state.isPro) "HammerBill Pro — active" else "HammerBill Pro",
            if (state.isPro) "Thank you. Manage in Google Play subscriptions."
            else "Unlimited invoices, templates, reports, watch timer") { nav(Route.Paywall) } }
        item { MoreRow(Icons.Filled.Settings, "Settings",
            "Theme, timer, reminders, export & backup") { nav(Route.Settings) } }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun ProfileScreen(state: AppState, actions: Actions, back: () -> Unit) {
    val context = LocalContext.current
    val p = state.profile
    var name by remember(p.name) { mutableStateOf(p.name) }
    var email by remember(p.email) { mutableStateOf(p.email) }
    var phone by remember(p.phone) { mutableStateOf(p.phone) }
    var address by remember(p.address) { mutableStateOf(p.address) }
    var taxId by remember(p.taxId) { mutableStateOf(p.taxId) }
    var logoPath by remember(p.logoPath) { mutableStateOf(p.logoPath) }
    var currency by remember(p.currency) { mutableStateOf(p.currency) }
    var invoicePrefix by remember(p.invoicePrefix) { mutableStateOf(p.invoicePrefix) }
    var estimatePrefix by remember(p.estimatePrefix) { mutableStateOf(p.estimatePrefix) }
    var nextInvoice by remember(p.nextInvoiceNumber) { mutableStateOf(p.nextInvoiceNumber.toString()) }
    var taxName by remember(p.defaultTaxName) { mutableStateOf(p.defaultTaxName) }
    var taxPct by remember(p.defaultTaxBps) {
        mutableStateOf(if (p.defaultTaxBps > 0) bpsText(p.defaultTaxBps) else "") }
    var taxInclusive by remember(p.taxInclusive) { mutableStateOf(p.taxInclusive) }
    var paymentInstructions by remember(p.paymentInstructions) {
        mutableStateOf(p.paymentInstructions) }
    var terms by remember(p.defaultTerms) { mutableStateOf(p.defaultTerms) }
    var templateId by remember(p.templateId) { mutableStateOf(p.templateId) }

    val logoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try {
                val file = File(context.filesDir, "logo.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
                logoPath = file.absolutePath
            } catch (e: Exception) { }
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Business profile", back)
            LabeledField("Business name", name, { name = it })
            Spacer(Modifier.height(8.dp))
            LabeledField("Email", email, { email = it })
            Spacer(Modifier.height(8.dp))
            LabeledField("Phone", phone, { phone = it })
            Spacer(Modifier.height(8.dp))
            LabeledField("Address", address, { address = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            LabeledField("Tax ID (optional, shown on PDF)", taxId, { taxId = it })
            Spacer(Modifier.height(8.dp))
            HammerOutlineButton(onClick = {
                logoPicker.launch(PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (logoPath.isBlank()) "Add logo from photos" else "Logo set ✓ — tap to change")
            }
            SectionTitle("Currency & numbering")
            PickerField("Currency", currency,
                listOf("USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR")) {
                currency = listOf("USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR")[it]
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Invoice prefix", invoicePrefix, { invoicePrefix = it },
                    Modifier.weight(1f))
                LabeledField("Estimate prefix", estimatePrefix, { estimatePrefix = it },
                    Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            LabeledField("Next invoice number", nextInvoice, { nextInvoice = it },
                keyboard = KeyboardType.Number)
            Text("Prefixes support {YYYY} and {YY}, e.g. INV-{YYYY}-",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionTitle("Default tax")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Tax name", taxName, { taxName = it }, Modifier.weight(1f))
                LabeledField("Rate %", taxPct, { taxPct = it },
                    Modifier.weight(1f), KeyboardType.Decimal)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Prices include tax", fontWeight = FontWeight.Medium)
                    Text("Tax is extracted from line amounts instead of added.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
            }
            SectionTitle("PDF")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Classic", "Modern", "Minimal").forEachIndexed { i, label ->
                    LedgerFilterChip(selected = templateId == i, onClick = { templateId = i },
                        label = { Text(label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            LabeledField("Payment instructions (shown on PDF)", paymentInstructions,
                { paymentInstructions = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(8.dp))
            LabeledField("Default terms", terms, { terms = it },
                singleLine = false, minLines = 2)
            Spacer(Modifier.height(14.dp))
            HammerButton(onClick = {
                actions.saveProfile(p.copy(name = name.trim(), email = email.trim(),
                    phone = phone.trim(), address = address.trim(), taxId = taxId.trim(),
                    logoPath = logoPath, currency = currency,
                    invoicePrefix = invoicePrefix, estimatePrefix = estimatePrefix,
                    nextInvoiceNumber = nextInvoice.toLongOrNull() ?: p.nextInvoiceNumber,
                    defaultTaxName = taxName.ifBlank { "Tax" },
                    defaultTaxBps = parsePercentBps(taxPct) ?: 0,
                    taxInclusive = taxInclusive,
                    paymentInstructions = paymentInstructions,
                    defaultTerms = terms, templateId = templateId))
                back()
            }, modifier = Modifier.fillMaxWidth()) { Text("SAVE PROFILE", fontWeight = FontWeight.Black) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SettingsScreen(state: AppState, actions: Actions, nav: (Route) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val settings = state.settings
    var message by remember { mutableStateOf<String?>(null) }

    fun writeTo(uri: Uri?, content: String) {
        if (uri == null) return
        try {
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(content.toByteArray())
            }
            message = "Saved."
        } catch (e: Exception) { message = "Could not save: ${e.message}" }
    }
    val csvInvoices = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        writeTo(uri, Export.invoicesCsv(state.documents, state.lines, state.payments)) }
    val csvExpenses = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        writeTo(uri, Export.expensesCsv(state.expenses)) }
    val csvPayments = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        writeTo(uri, Export.paymentsCsv(state.payments, state.documents)) }
    val jsonBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { uri ->
        writeTo(uri, Export.backupJson(state.profile, state.clients, state.catalog,
            state.documents, state.lines, state.payments, state.timeEntries,
            state.expenses, state.mileage, state.recurring, state.settings)) }
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText() ?: ""
                actions.importBackup(text) { message = it }
            } catch (e: Exception) { message = "Import failed: ${e.message}" }
        }
    }
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Settings", back)
            SectionTitle("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                    .forEach { (value, label) ->
                        LedgerFilterChip(selected = settings.themeMode == value,
                            onClick = { actions.saveSettings(settings.copy(themeMode = value)) },
                            label = { Text(label) })
                    }
            }
            SectionTitle("Job timer")
            PickerField("Billable increment", "${settings.timerIncrementMinutes} minutes",
                listOf("1 minute", "5 minutes", "6 minutes (0.1 hr)", "15 minutes", "30 minutes")) {
                val inc = listOf(1, 5, 6, 15, 30)[it]
                actions.saveSettings(settings.copy(timerIncrementMinutes = inc))
            }
            Spacer(Modifier.height(8.dp))
            MoneyField("Hourly rate", settings.hourlyRateCents,
                { actions.saveSettings(settings.copy(hourlyRateCents = it)) })
            Spacer(Modifier.height(8.dp))
            MoneyField("Mileage rate per mile", settings.mileageRateCents,
                { actions.saveSettings(settings.copy(mileageRateCents = it)) })
            SectionTitle("Reminders (to you only)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Overdue & recurring reminders", fontWeight = FontWeight.Medium)
                    Text("Local notifications. HammerBill never messages your clients.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.remindersEnabled, onCheckedChange = {
                    actions.saveSettings(settings.copy(remindersEnabled = it))
                    if (it) notifPermission.launch(
                        android.Manifest.permission.POST_NOTIFICATIONS)
                })
            }
            SectionTitle("Export & backup — always free")
            Text("JSON backup covers records and settings. Logo and receipt " +
                "photos are files on this phone and are not included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HammerOutlineButton(onClick = { csvInvoices.launch("hammerbill-invoices.csv") },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Text(" INVOICES CSV — FOR YOUR ACCOUNTANT", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            HammerOutlineButton(onClick = { csvPayments.launch("hammerbill-payments.csv") },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download, contentDescription = null); Text(" PAYMENTS CSV", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            HammerOutlineButton(onClick = { csvExpenses.launch("hammerbill-expenses.csv") },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download, contentDescription = null); Text(" EXPENSES CSV", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            HammerOutlineButton(onClick = { jsonBackup.launch("hammerbill-backup.json") },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Text(" BACKUP (JSON) — RECORDS & SETTINGS", fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            HammerOutlineButton(onClick = {
                importPicker.launch(arrayOf("application/json", "text/plain"))
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Upload, contentDescription = null)
                Text(" IMPORT BACKUP", fontWeight = FontWeight.Bold)
            }
            SectionTitle("About")
            LedgerCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("HammerBill keeps everything on this phone: no account, " +
                        "no server, no ads, no tracking. It does arithmetic and records " +
                        "only — it does not process payments and does not give tax advice.",
                        style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                    }) { Text("Privacy policy") }
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL)))
                    }) { Text("Support") }
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_SENDTO,
                            Uri.parse("mailto:$SUPPORT_EMAIL")))
                    }) { Text("Email $SUPPORT_EMAIL") }
                    Text("Version 1.0.0", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    message?.let { msg ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } })
    }
}

@Composable
fun PaywallScreen(state: AppState, actions: Actions, back: () -> Unit) {
    val context = LocalContext.current
    fun priceFor(id: String, fallback: String): String =
        state.offers.firstOrNull { it.productId == id }?.priceText
            ?.ifBlank { fallback } ?: fallback

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("HammerBill Pro", back)
            if (state.isPro) {
                SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Column(Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("PRO IS ACTIVE", style = MaterialTheme.typography.headlineSmall,
                                    color = Hb.Paper)
                                Spacer(Modifier.width(10.dp))
                                ProBadge()
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Manage or cancel anytime in Google Play subscriptions. " +
                                "Your records and exports stay yours either way.",
                                color = Hb.Paper.copy(alpha = 0.75f))
                        }
                        HazardStripe()
                    }
                }
            } else {
                SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Column(Modifier.padding(20.dp)) {
                            Text("PAYS FOR ITSELF WITH ONE INVOICE",
                                style = MaterialTheme.typography.headlineMedium, color = Hb.Paper)
                            Spacer(Modifier.height(8.dp))
                            Text("A year of Pro costs less than most call-out fees. " +
                                "No account, no server, no ads — your books stay on this phone, " +
                                "and the free plan never locks your records.",
                                color = Hb.Paper.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        HazardStripe()
                    }
                }
                SectionTitle("Free vs Pro")
                LedgerCard(Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            Text("", Modifier.weight(1.6f))
                            Text("FREE", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.7f))
                            Text("PRO", style = MaterialTheme.typography.labelMedium,
                                color = Hb.SafetyDeep, modifier = Modifier.weight(0.7f))
                        }
                        listOf(
                            Triple("Invoices / month", "3", "Unlimited"),
                            Triple("Clients", "5", "Unlimited"),
                            Triple("Job timer (phone)", "✓", "✓"),
                            Triple("PDF templates", "1", "All 3, clean"),
                            Triple("Expenses & mileage", "—", "✓"),
                            Triple("Recurring invoices", "—", "✓"),
                            Triple("Reports & job profit", "—", "✓"),
                            Triple("Watch timer + Tile", "—", "✓"),
                            Triple("CSV / JSON export", "✓", "✓"),
                        ).forEach { (feature, free, pro) ->
                            LedgerDivider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(feature, Modifier.weight(1.6f),
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(free, Modifier.weight(0.7f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(pro, Modifier.weight(0.7f), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                PlanCard("Annual", priceFor(Products.ANNUAL, "$49.99"), "/ year",
                    "7-day free trial, then billed yearly. Cancel anytime.",
                    highlighted = true) {
                    actions.buy(Products.ANNUAL)
                }
                Spacer(Modifier.height(10.dp))
                PlanCard("Monthly", priceFor(Products.MONTHLY, "$6.99"), "/ month",
                    "Billed monthly. Cancel anytime.") { actions.buy(Products.MONTHLY) }
                Spacer(Modifier.height(10.dp))
                PlanCard("Lifetime", priceFor(Products.LIFETIME, "$99.99"), "once",
                    "One payment, Pro forever on your Google account.") {
                    actions.buy(Products.LIFETIME)
                }
                Spacer(Modifier.height(10.dp))
                Text("Prices shown from Google Play where available. Existing records " +
                    "are never locked, on any plan, ever.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            HammerOutlineButton(onClick = { actions.restore() }, modifier = Modifier.fillMaxWidth()) {
                Text("RESTORE PURCHASES", fontWeight = FontWeight.Black)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                }) { Text("Privacy") }
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL)))
                }) { Text("Support") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    state.billingMessage?.let { msg ->
        AlertDialog(onDismissRequest = { actions.clearBillingMessage() },
            title = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { actions.clearBillingMessage() }) { Text("OK") }
            })
    }
}

@Composable
private fun PlanCard(title: String, price: String, period: String, note: String,
                     highlighted: Boolean = false, onBuy: () -> Unit) {
    LedgerCard(Modifier.fillMaxWidth(),
        accent = if (highlighted) Hb.Safety else null,
        contentPadding = PaddingValues(start = if (highlighted) 20.dp else 16.dp,
            end = 16.dp, top = 16.dp, bottom = 16.dp)) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title.uppercase(), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f))
                if (highlighted) Box(Modifier.background(Hb.Safety,
                        androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text("BEST VALUE", color = Hb.Steel, fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.labelSmall)
                    }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(price, style = MaterialTheme.typography.headlineLarge.copy(
                    fontFeatureSettings = "tnum"))
                Spacer(Modifier.width(6.dp))
                Text(period, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 5.dp))
            }
            Text(note, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            HammerButton(onClick = onBuy, modifier = Modifier.fillMaxWidth(), height = 60.dp,
                containerColor = if (highlighted) Hb.Safety else Hb.Steel,
                contentColor = if (highlighted) Hb.Steel else Hb.Paper) {
                Text("CHOOSE ${title.uppercase()}", fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun OnboardingScreen(state: AppState, actions: Actions, done: () -> Unit) {
    var page by remember { mutableStateOf(0) }
    var businessName by remember { mutableStateOf(state.profile.name) }
    var currency by remember { mutableStateOf(state.profile.currency) }
    val pages = listOf(
        "Bill from the job site" to
            "Invoices and estimates in under a minute, professional PDF shared " +
            "through your own email or messages.",
        "Your data never leaves this phone" to
            "No account, no server, no ads, no tracking. Export CSV or a backup " +
            "anytime — always free.",
        "Time becomes invoice lines" to
            "Run the job timer on your phone or watch, then add billable time " +
            "to an invoice in one tap.",
    )
    Column(Modifier.fillMaxSize()) {
        SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            Column {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 34.dp, bottom = 20.dp)) {
                    Eyebrow("Jobsite ledger", color = Hb.Safety)
                    Spacer(Modifier.height(8.dp))
                    Text("HAMMERBILL", style = MaterialTheme.typography.displaySmall,
                        color = Hb.Paper)
                    Text("Invoices, estimates & job timer for people who work with their hands.",
                        color = Hb.Paper.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium)
                }
                HazardStripe()
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
            if (page < pages.size) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pages.indices.forEach { i ->
                        Box(Modifier.weight(1f).height(6.dp)
                            .background(if (i <= page) Hb.Safety
                            else MaterialTheme.colorScheme.surfaceVariant))
                    }
                }
                Spacer(Modifier.height(22.dp))
                WorkOrderIllustration(Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(20.dp))
                Text(pages[page].first.uppercase(),
                    style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(10.dp))
                Text(pages[page].second, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                HammerButton(onClick = { page++ }, modifier = Modifier.fillMaxWidth(),
                    height = 64.dp) {
                    Text(if (page == pages.lastIndex) "SET UP MY BUSINESS" else "CONTINUE",
                        fontWeight = FontWeight.Black)
                }
                TextButton(onClick = { page = pages.size }, modifier = Modifier.fillMaxWidth()) {
                    Text("Skip — set up now")
                }
            } else {
                Eyebrow("One minute")
                Spacer(Modifier.height(6.dp))
                Text("SET UP YOUR BUSINESS", style = MaterialTheme.typography.headlineMedium)
                Text("Name and currency. Everything else can wait until the first invoice.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(18.dp))
                LabeledField("Business name", businessName, { businessName = it })
                Spacer(Modifier.height(12.dp))
                PickerField("Currency", currency,
                    listOf("USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR")) {
                    currency = listOf("USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR")[it]
                }
                Spacer(Modifier.weight(1f))
                HammerButton(onClick = {
                    actions.saveProfile(state.profile.copy(
                        name = businessName.trim(), currency = currency))
                    actions.saveSettings(state.settings.copy(onboarded = true))
                    done()
                }, modifier = Modifier.fillMaxWidth(), height = 64.dp) {
                    Text("START INVOICING", fontWeight = FontWeight.Black)
                }
                Text("HammerBill does arithmetic and records only — no payment " +
                    "processing, no tax advice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}
