package com.singhsec.forgebill.ui

import android.content.Intent
import android.net.Uri
import com.singhsec.forgebill.BuildConfig
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material3.ButtonDefaults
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
import com.singhsec.forgebill.core.Entitlements
import com.singhsec.forgebill.core.PaymentSecurity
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
            }
            if (pro && !isPro) ProBadge()
            Text("  ›", style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MoreScreen(state: AppState, nav: (Route) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Spacer(Modifier.height(4.dp))
            Text("Toolbox", style = MaterialTheme.typography.headlineLarge)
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

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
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
                    LedgerFilterChip(selected = templateId == i, onClick = {
                        if (com.singhsec.forgebill.core.Entitlements
                                .canUseTemplate(state.isPro, i)) templateId = i
                    }, label = { Text(label) })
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
                    nextInvoiceNumber = (nextInvoice.toLongOrNull()
                        ?: p.nextInvoiceNumber).coerceAtLeast(1),
                    defaultTaxName = taxName.ifBlank { "Tax" },
                    defaultTaxBps = (parsePercentBps(taxPct) ?: 0).coerceIn(0, 10000),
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
    var relayUrlDraft by remember(settings.paymentRelayUrl) {
        mutableStateOf(settings.paymentRelayUrl)
    }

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

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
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
                    Text("Never messages your clients.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.remindersEnabled, onCheckedChange = {
                    actions.saveSettings(settings.copy(remindersEnabled = it))
                    if (it) notifPermission.launch(
                        android.Manifest.permission.POST_NOTIFICATIONS)
                })
            }
            SectionTitle("Online payments (Pro)")
            LedgerCard(Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (settings.stripeConnected)
                            "Stripe connected (${settings.stripeAccountLabel.ifBlank { "active" }})"
                        else "Tap Connect Stripe, sign in, done. Card + ACH pay links on invoices, auto-marked paid. No markup on your payments — Stripe fees only.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (BuildConfig.DEBUG) {
                        LabeledField("Relay server (HTTPS, debug only)", relayUrlDraft, { relayUrlDraft = it })
                        HammerOutlineButton(onClick = {
                            if (PaymentSecurity.isValidRelayBaseUrl(relayUrlDraft)) {
                                actions.saveSettings(settings.copy(paymentRelayUrl = relayUrlDraft.trim()))
                                message = "Relay URL saved."
                            } else {
                                message = "Relay URL must be a valid HTTPS URL."
                            }
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("SAVE URL", fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!Entitlements.canUseOnlinePayments(state.isPro)) {
                            HammerButton(onClick = { nav(Route.Paywall) },
                                modifier = Modifier.weight(1f)) {
                                Text("UPGRADE PRO", fontWeight = FontWeight.Black)
                            }
                        } else if (!settings.stripeConnected) {
                            HammerButton(onClick = {
                                actions.startStripeConnect { authUrl ->
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                                }
                            }, modifier = Modifier.weight(1f)) {
                                Text(if (state.paymentBusy) "OPENING..." else "CONNECT STRIPE",
                                    fontWeight = FontWeight.Black)
                            }
                        } else {
                            HammerButton(onClick = { actions.syncPaymentsNow() },
                                modifier = Modifier.weight(1f)) {
                                Text(if (state.paymentBusy) "SYNCING..." else "SYNC NOW",
                                    fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    if (settings.stripeConnected) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HammerOutlineButton(onClick = { actions.refreshStripeConnect() },
                                modifier = Modifier.weight(1f)) {
                                Text("VERIFY LINK", fontWeight = FontWeight.Bold)
                            }
                            HammerOutlineButton(onClick = { actions.disconnectStripe() },
                                modifier = Modifier.weight(1f)) {
                                Text("DISCONNECT", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            SectionTitle("Export & backup — always free")
            Text("Records & settings. Photos not included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HammerOutlineButton(onClick = { csvInvoices.launch("hammerbill-invoices.csv") },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Text(" INVOICES CSV", fontWeight = FontWeight.Bold, maxLines = 1)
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
                Text(" BACKUP (JSON)", fontWeight = FontWeight.Bold, maxLines = 1)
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
                    Text("No account, ads or tracking. Optional Pro online payment links sync Stripe checkout status via a stateless relay.",
                        style = MaterialTheme.typography.bodyMedium)
                    TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                    }) { Text("Privacy policy") }
                    TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL)))
                    }) { Text("Support") }
                    TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = {
                        context.startActivity(Intent(Intent.ACTION_SENDTO,
                            Uri.parse("mailto:$SUPPORT_EMAIL")))
                    }) { Text("Email $SUPPORT_EMAIL") }
                    Text("Version 1.0.0", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Fonts: Archivo, IBM Plex Mono (SIL OFL 1.1).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    message?.let { msg ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text(msg) },
            confirmButton = { TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = { message = null }) { Text("OK") } })
    }
    state.paymentMessage?.let { msg ->
        AlertDialog(onDismissRequest = { actions.clearPaymentMessage() }, title = { Text(msg) },
            confirmButton = { TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = { actions.clearPaymentMessage() }) { Text("OK") } })
    }
}

@Composable
fun PaywallScreen(state: AppState, actions: Actions, back: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(Products.ANNUAL) }
    fun priceFor(id: String, fallback: String): String =
        state.offers.firstOrNull { it.productId == id }?.priceText
            ?.ifBlank { fallback } ?: fallback

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenHeader("HammerBill Pro", back) }
                TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep),
                    onClick = back) { Text("CLOSE", fontWeight = FontWeight.Black) }
            }
            if (state.isPro) {
                SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Column(Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Pro is active", style = MaterialTheme.typography.headlineSmall,
                                    color = Hb.Paper)
                                Spacer(Modifier.width(10.dp))
                                ProBadge()
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Manage in Google Play. Records stay yours.",
                                color = Hb.Paper.copy(alpha = 0.75f))
                        }
                    }
                }
            } else {
                SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Column {
                        Column(Modifier.padding(20.dp)) {
                            Text("PAYS FOR ITSELF WITH ONE INVOICE",
                                style = MaterialTheme.typography.headlineMedium, color = Hb.Paper)
                            Spacer(Modifier.height(8.dp))
                            Text("Less than a call-out fee. Records never locked.",
                                color = Hb.Paper.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                SectionTitle("Free vs Pro")
                LedgerCard(Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            Text("", Modifier.weight(1.35f))
                            Text("FREE", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.55f))
                            Text("PRO", style = MaterialTheme.typography.labelMedium,
                                color = Hb.SafetyDeep, modifier = Modifier.weight(1.1f))
                        }
                        listOf(
                            Triple("Invoices / month", "3", "Unlimited"),
                            Triple("Clients", "5", "Unlimited"),
                            Triple("Job timer (phone)", "✓", "✓"),
                            Triple("PDF templates", "1", "All 3, clean"),
                            Triple("Expenses & mileage", "—", "✓"),
                            Triple("Recurring invoices", "—", "✓"),
                            Triple("Reports & job profit", "—", "✓"),
                            Triple("Online pay links & sync", "—", "✓"),
                            Triple("Watch timer + Tile", "—", "✓"),
                            Triple("CSV / JSON export", "✓", "✓"),
                        ).forEach { (feature, free, pro) ->
                            LedgerDivider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(feature, Modifier.weight(1.35f),
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(free, Modifier.weight(0.55f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(pro, Modifier.weight(1.1f), fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                PlanCard("Annual", priceFor(Products.ANNUAL, "$49.99"), "/ year",
                    "≈ $4.17/month, billed yearly.",
                    highlighted = true, selected = selected == Products.ANNUAL) {
                    selected = Products.ANNUAL
                }
                Spacer(Modifier.height(10.dp))
                PlanCard("Monthly", priceFor(Products.MONTHLY, "$6.99"), "/ month",
                    "Billed monthly. Cancel anytime.",
                    selected = selected == Products.MONTHLY) { selected = Products.MONTHLY }
                Spacer(Modifier.height(10.dp))
                PlanCard("Lifetime", priceFor(Products.LIFETIME, "$99.99"), "once",
                    "One payment. No renewal.",
                    selected = selected == Products.LIFETIME) { selected = Products.LIFETIME }
                Spacer(Modifier.height(14.dp))
                if (selected == Products.ANNUAL) {
                    // Trial timeline: plain terms before purchase.
                    LedgerCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "TODAY" to "7-day free trial starts. No charge.",
                                "DAY 5" to "Google Play reminds you before it ends.",
                                "DAY 7" to "Annual plan bills unless cancelled.",
                            ).forEach { (when_, what) ->
                                Row {
                                    Text(when_, fontWeight = FontWeight.Black,
                                        color = Hb.SafetyDeep, modifier = Modifier.width(64.dp))
                                    Text(what, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                HammerButton(onClick = { actions.buy(selected) },
                    modifier = Modifier.fillMaxWidth(), height = 64.dp) {
                    Text(when (selected) {
                        Products.ANNUAL -> "START 7-DAY FREE TRIAL"
                        Products.MONTHLY -> "CHOOSE MONTHLY"
                        else -> "CHOOSE LIFETIME"
                    }, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.height(10.dp))
                Text("Prices from Google Play where available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            HammerOutlineButton(onClick = { actions.restore() }, modifier = Modifier.fillMaxWidth()) {
                Text("RESTORE PURCHASES", fontWeight = FontWeight.Black)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)))
                }) { Text("Privacy") }
                TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = {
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
                TextButton(colors = ButtonDefaults.textButtonColors(contentColor = Hb.SafetyDeep), onClick = { actions.clearBillingMessage() }) { Text("OK") }
            })
    }
}

@Composable
private fun PlanCard(title: String, price: String, period: String, note: String,
                     highlighted: Boolean = false, selected: Boolean = false,
                     onBuy: () -> Unit) {
    LedgerCard(Modifier.fillMaxWidth()
            .clickable { onBuy() }
            .semantics { this.selected = selected },
        accent = if (selected) Hb.Safety else null,
        contentPadding = PaddingValues(start = if (highlighted) 20.dp else 16.dp,
            end = 16.dp, top = 16.dp, bottom = 16.dp)) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (selected) "◉ " else "○ ", fontWeight = FontWeight.Black,
                    color = if (selected) Hb.SafetyDeep
                        else MaterialTheme.colorScheme.onSurfaceVariant)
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
        }
    }
}

@Composable
fun OnboardingScreen(state: AppState, actions: Actions, done: (Boolean) -> Unit) {
    var businessName by remember { mutableStateOf(state.profile.name) }
    var currency by remember { mutableStateOf(state.profile.currency) }
    fun finish(firstInvoice: Boolean) {
        actions.saveProfile(state.profile.copy(
            name = businessName.trim(), currency = currency))
        actions.saveSettings(state.settings.copy(onboarded = true))
        done(firstInvoice)
    }
    Column(Modifier.fillMaxSize()) {
        SteelPanel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            Column {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 34.dp, bottom = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Spacer(Modifier.height(8.dp))
                            Text("HAMMERBILL", style = MaterialTheme.typography.displaySmall,
                                color = Hb.Paper)
                        }
                        TextButton(colors = ButtonDefaults.textButtonColors(
                            contentColor = Hb.Safety), onClick = { finish(false) }) {
                            Text("SKIP", fontWeight = FontWeight.Black)
                        }
                    }
                    Text("Invoices · Estimates · Job timer",
                        color = Hb.Paper.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
            Spacer(Modifier.height(6.dp))
            Text("Set up your business", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(18.dp))
            LabeledField("Business name", businessName, { businessName = it })
            Spacer(Modifier.height(12.dp))
            PickerField("Currency", currency,
                listOf("USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR")) {
                currency = listOf("USD", "GBP", "EUR", "CAD", "AUD", "NZD", "INR", "ZAR")[it]
            }
            Spacer(Modifier.height(16.dp))
            Text("No account. Records stay on this phone; optional Pro payment links use Stripe.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            HammerButton(onClick = { finish(true) }, modifier = Modifier.fillMaxWidth(),
                height = 64.dp) {
                Text("CREATE FIRST INVOICE", fontWeight = FontWeight.Black)
            }
            Text("Records only — no payment processing, no tax advice.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp))
        }
    }
}
