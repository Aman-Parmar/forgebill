package com.singhsec.forgebill.ui

import android.content.Intent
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.singhsec.forgebill.core.Entitlements
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.bpsText
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.paidCents
import com.singhsec.forgebill.core.qtyText
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.core.totals
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.pdf.PdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DocDetailScreen(state: AppState, actions: Actions, docId: Long,
                    nav: (Route) -> Unit, back: () -> Unit) {
    val doc = state.documents.firstOrNull { it.id == docId }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPayment by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    if (doc == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            IconButton(onClick = back) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
            EmptyState("Document not found", "It may have been deleted.")
        }
        return
    }
    val lines = state.linesFor(doc.id)
    val totals = doc.totals(state.lines)
    val paid = doc.paidCents(state.payments)
    val balance = doc.balanceCents(state.lines, state.payments)
    val status = doc.effectiveStatus(state.lines, state.payments, todayEpochDay())
    val isEstimate = doc.kind == DocKind.ESTIMATE

    fun sharePdf() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                PdfGenerator.generate(context, state.profile,
                    if (state.isPro) doc else doc.copy(templateId = 0),
                    lines, state.payments, watermark = !state.isPro)
            }
            val uri = FileProvider.getUriForFile(context,
                "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT,
                    "${if (isEstimate) "Estimate" else "Invoice"} ${doc.number} from " +
                        state.profile.name.ifBlank { "HammerBill" })
                putExtra(Intent.EXTRA_TEXT,
                    "Hi ${doc.clientName},\n\nPlease find " +
                        "${if (isEstimate) "estimate" else "invoice"} ${doc.number} attached " +
                        "(${Money.format(totals.totalCents, doc.currency)}" +
                        if (isEstimate) ").\n" else ", due ${formatDay(doc.dueEpochDay)}).\n" +
                        "\nThank you,\n${state.profile.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share PDF"))
            if (!isEstimate && doc.status == DocStatus.DRAFT)
                actions.setDocStatus(doc, DocStatus.SENT)
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                Column(Modifier.weight(1f)) {
                    Text("${if (isEstimate) "Estimate" else "Invoice"} ${doc.number}",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(doc.clientName.ifBlank { "Client" } +
                        if (doc.jobLabel.isNotBlank()) " · ${doc.jobLabel}" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusChip(status)
            }
            Text("Issued ${formatDay(doc.issueEpochDay)} · " +
                "${if (isEstimate) "Valid until" else "Due"} ${formatDay(doc.dueEpochDay)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    lines.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(line.description, fontWeight = FontWeight.Medium)
                                Text("${qtyText(line.qtyMilli)} × ${Money.format(line.rateCents, doc.currency)}" +
                                    if (line.discountBps > 0) " · ${bpsText(line.discountBps)}% off" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            MoneyText(Money.lineTotalCents(line.qtyMilli, line.rateCents, line.discountBps),
                                doc.currency)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal"); MoneyText(totals.subtotalCents, doc.currency)
                    }
                    if (totals.discountCents > 0) Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Discount"); MoneyText(-totals.discountCents, doc.currency)
                    }
                    if (totals.taxCents > 0) Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tax"); MoneyText(totals.taxCents, doc.currency)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total", fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium)
                        MoneyText(totals.totalCents, doc.currency, bold = true,
                            style = MaterialTheme.typography.titleMedium)
                    }
                    if (!isEstimate && paid > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Paid"); MoneyText(-paid, doc.currency)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (balance < 0) "Overpaid / credit" else "Balance due",
                                fontWeight = FontWeight.Bold)
                            MoneyText(kotlin.math.abs(balance), doc.currency, bold = true)
                        }
                    }
                    if (doc.depositBps > 0 && paid == 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Deposit due (${bpsText(doc.depositBps)}%)")
                            MoneyText(com.singhsec.forgebill.core.InvoiceMath
                                .depositDue(totals.totalCents, doc.depositBps), doc.currency)
                        }
                    }
                }
            }
            if (doc.notes.isNotBlank() || doc.terms.isNotBlank()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        if (doc.notes.isNotBlank()) Text(doc.notes)
                        if (doc.terms.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(doc.terms, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { sharePdf() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                    Text(" Share PDF")
                }
                OutlinedButton(onClick = { nav(Route.DocEdit(doc.id, doc.kind)) },
                    modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Edit, contentDescription = null); Text(" Edit")
                }
            }
            if (isEstimate) {
                if (doc.status != DocStatus.ACCEPTED &&
                    doc.status != DocStatus.DECLINED) Button(onClick = {
                    if (!Entitlements.canCreateInvoice(state.isPro,
                            state.invoicesThisMonth(todayEpochDay()))) nav(Route.Paywall)
                    else actions.convertEstimate(doc) { nav(Route.DocDetail(it)) }
                },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("Convert to invoice")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { actions.setDocStatus(doc, DocStatus.SENT) },
                        modifier = Modifier.weight(1f)) { Text("Mark sent") }
                    OutlinedButton(onClick = { actions.setDocStatus(doc, DocStatus.ACCEPTED) },
                        modifier = Modifier.weight(1f)) { Text("Accepted") }
                    OutlinedButton(onClick = { actions.setDocStatus(doc, DocStatus.DECLINED) },
                        modifier = Modifier.weight(1f)) { Text("Declined") }
                }
            } else {
                if (balance > 0 && status != DocStatus.VOID) {
                    Button(onClick = { showPayment = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Record payment")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (doc.status == DocStatus.DRAFT)
                        OutlinedButton(onClick = { actions.setDocStatus(doc, DocStatus.SENT) },
                            modifier = Modifier.weight(1f)) { Text("Mark sent") }
                    if (status != DocStatus.PAID && status != DocStatus.VOID)
                        OutlinedButton(onClick = {
                            actions.recordPayment(Payment(docId = doc.id,
                                amountCents = balance, epochDay = todayEpochDay(),
                                method = "Paid in full"))
                            actions.setDocStatus(doc, DocStatus.PAID)
                        }, modifier = Modifier.weight(1f)) { Text("Mark paid") }
                    if (status != DocStatus.VOID)
                        OutlinedButton(onClick = { actions.setDocStatus(doc, DocStatus.VOID) },
                            modifier = Modifier.weight(1f)) { Text("Void") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    if (!Entitlements.canCreateInvoice(state.isPro,
                            state.invoicesThisMonth(todayEpochDay())) && !isEstimate) {
                        nav(Route.Paywall)
                    } else actions.duplicateDocument(doc) { nav(Route.DocDetail(it)) }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null); Text(" Duplicate")
                }
                OutlinedButton(onClick = { showDelete = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Delete, contentDescription = null); Text(" Delete")
                }
            }
            val docPayments = state.payments.filter { it.docId == doc.id }
            if (docPayments.isNotEmpty()) SectionTitle("Payments")
        }
        items(state.payments.filter { it.docId == doc.id }, key = { it.id }) { payment ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(payment.method, fontWeight = FontWeight.Medium)
                        Text(formatDay(payment.epochDay) +
                            if (payment.note.isNotBlank()) " · ${payment.note}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MoneyText(payment.amountCents, doc.currency, bold = true)
                    IconButton(onClick = { actions.deletePayment(payment) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete payment")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showPayment) {
        var amount by remember { mutableStateOf(balance.coerceAtLeast(0)) }
        var method by remember { mutableStateOf("Bank transfer") }
        var note by remember { mutableStateOf("") }
        var payDay by remember { mutableStateOf(todayEpochDay()) }
        var payError by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { showPayment = false },
            title = { Text("Record payment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyField("Amount", amount, { amount = it }, currency = doc.currency)
                    DateField("Date received", payDay, { payDay = it })
                    PickerField("Method", method,
                        listOf("Bank transfer", "Cash", "Check", "Card (in person)", "Other")) {
                        method = listOf("Bank transfer", "Cash", "Check", "Card (in person)", "Other")[it]
                    }
                    LabeledField("Note (optional)", note, { note = it })
                    payError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("HammerBill only records payments you received — it does not process payments.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (amount <= 0) { payError = "Enter an amount above 0."; return@TextButton }
                    actions.recordPayment(Payment(docId = doc.id,
                        amountCents = amount, epochDay = payDay,
                        method = method, note = note))
                    showPayment = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPayment = false }) { Text("Cancel") } })
    }
    if (showDelete) {
        AlertDialog(onDismissRequest = { showDelete = false },
            title = { Text("Delete ${doc.number}?") },
            text = { Text("This permanently deletes the document, its lines and payments from this phone.") },
            confirmButton = {
                TextButton(onClick = { showDelete = false; actions.deleteDocument(doc); back() }) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } })
    }
    message?.let { msg ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text(msg) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } })
    }
}
