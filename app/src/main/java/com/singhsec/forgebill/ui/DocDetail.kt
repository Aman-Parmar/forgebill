package com.singhsec.forgebill.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.singhsec.forgebill.core.PaymentSecurity
import com.singhsec.forgebill.data.PaymentLinkState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.sp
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
import com.singhsec.forgebill.ui.theme.Hb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Manual payment methods — free for everyone, no processing by HammerBill. */
val PAYMENT_METHODS = listOf("Zelle", "Venmo", "Cash App", "Check", "Cash", "Bank transfer", "Card (in person)", "Other")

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
            try {
                val file = withContext(Dispatchers.IO) {
                    PdfGenerator.generate(context, state.profile,
                        if (state.isPro) doc else doc.copy(templateId = 0),
                        lines, state.payments, watermark = !state.isPro)
                }
                val uri = FileProvider.getUriForFile(context,
                    "${context.packageName}.fileprovider", file)
                val intent = pdfShareIntent(uri, isEstimate, doc.number,
                    doc.clientName, state.profile.name,
                    Money.format(totals.totalCents, doc.currency),
                    formatDay(doc.dueEpochDay),
                    paymentUrl = if (!isEstimate && balance > 0 &&
                        doc.status != DocStatus.VOID &&
                        PaymentSecurity.isValidPaymentUrl(doc.paymentUrl)
                    ) doc.paymentUrl else "")
                context.startActivity(Intent.createChooser(intent, "Share PDF"))
                if (!isEstimate && doc.status == DocStatus.DRAFT)
                    actions.setDocStatus(doc, DocStatus.SENT)
            } catch (e: Exception) {
                message = "Could not create the PDF. Try again."
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                Column(Modifier.weight(1f)) {
                    Text(doc.number, style = MaterialTheme.typography.headlineMedium)
                }
                StatusStamp(status, large = true)
            }
            Spacer(Modifier.height(10.dp))
            // The document itself, as paper: this is what the client receives.
            PaperSheet(Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(state.profile.name.ifBlank { "HammerBill" },
                                style = MaterialTheme.typography.titleMedium, color = Hb.Ink)
                            if (state.profile.email.isNotBlank())
                                Text(state.profile.email, style = MaterialTheme.typography.bodySmall,
                                    color = Hb.InkSoft)
                            if (state.profile.phone.isNotBlank())
                                Text(state.profile.phone, style = MaterialTheme.typography.bodySmall,
                                    color = Hb.InkSoft)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            DocNumber(doc.number, color = Hb.Ink)
                            Text("Issued ${formatDay(doc.issueEpochDay)}",
                                style = MaterialTheme.typography.bodySmall, color = Hb.InkSoft)
                            Text("${if (isEstimate) "Valid until" else "Due"} " +
                                formatDay(doc.dueEpochDay),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (status == DocStatus.OVERDUE) Hb.StampRed else Hb.InkSoft,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("BILLED TO", style = MaterialTheme.typography.labelSmall, color = Hb.InkSoft)
                    Text(doc.clientName.ifBlank { "Client" },
                        style = MaterialTheme.typography.titleLarge, color = Hb.Ink)
                    if (doc.jobLabel.isNotBlank())
                        Text(doc.jobLabel, style = MaterialTheme.typography.bodyMedium,
                            color = Hb.InkSoft)
                    Spacer(Modifier.height(14.dp))
                    LedgerDivider(color = Hb.Ink)
                    lines.forEachIndexed { i, line ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.Top) {
                            Text("${i + 1}".padStart(2, '0'),
                                style = MaterialTheme.typography.labelMedium, color = Hb.SafetyDeep)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.description, fontWeight = FontWeight.Bold, color = Hb.Ink)
                                Text("${qtyText(line.qtyMilli)} \u00d7 " +
                                    Money.format(line.rateCents, doc.currency) +
                                    if (line.discountBps > 0)
                                        " \u00b7 ${bpsText(line.discountBps)}% off" else "",
                                    style = MaterialTheme.typography.bodySmall, color = Hb.InkSoft)
                            }
                            Spacer(Modifier.width(14.dp))
                            MoneyText(Money.lineTotalCents(line.qtyMilli, line.rateCents,
                                line.discountBps), doc.currency, bold = true, color = Hb.Ink)
                        }
                        LedgerDivider(color = Hb.PaperLine)
                    }
                    Spacer(Modifier.height(12.dp))
                    TotalsBlock(
                        subtotalCents = totals.subtotalCents,
                        discountCents = totals.discountCents,
                        taxCents = totals.taxCents,
                        taxLabel = "Tax",
                        totalCents = totals.totalCents,
                        currency = doc.currency,
                        paidCents = if (isEstimate) 0 else paid,
                        balanceCents = if (isEstimate) null else balance,
                        depositCents = if (doc.depositBps > 0 && paid == 0L)
                            com.singhsec.forgebill.core.InvoiceMath
                                .depositDue(totals.totalCents, doc.depositBps) else null,
                        depositLabel = "Deposit due (${bpsText(doc.depositBps)}%)",
                        onPaper = true,
                    )
                    if (doc.notes.isNotBlank() || doc.terms.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        LedgerDivider(color = Hb.PaperLine)
                        Spacer(Modifier.height(10.dp))
                        if (doc.notes.isNotBlank())
                            Text(doc.notes, style = MaterialTheme.typography.bodyMedium, color = Hb.Ink)
                        if (doc.terms.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(doc.terms, style = MaterialTheme.typography.bodySmall,
                                color = Hb.InkSoft)
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HammerButton(onClick = { sharePdf() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                    Text(" SHARE PDF", fontWeight = FontWeight.Black)
                }
                HammerOutlineButton(onClick = { nav(Route.DocEdit(doc.id, doc.kind)) },
                    modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Edit, contentDescription = null); Text(" EDIT", fontWeight = FontWeight.Black)
                }
            }
            if (isEstimate) {
                if (doc.status != DocStatus.ACCEPTED &&
                    doc.status != DocStatus.DECLINED) HammerButton(onClick = {
                    if (!Entitlements.canCreateInvoice(state.isPro,
                            state.invoicesThisMonth(todayEpochDay()))) nav(Route.Paywall)
                    else actions.convertEstimate(doc) { nav(Route.DocDetail(it)) }
                },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("CONVERT TO INVOICE", fontWeight = FontWeight.Black)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HammerOutlineButton(onClick = { actions.setDocStatus(doc, DocStatus.SENT) },
                        modifier = Modifier.weight(1f)) { Text("MARK SENT", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                    HammerOutlineButton(onClick = { actions.setDocStatus(doc, DocStatus.ACCEPTED) },
                        modifier = Modifier.weight(1f)) { Text("ACCEPTED", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                    HammerOutlineButton(onClick = { actions.setDocStatus(doc, DocStatus.DECLINED) },
                        modifier = Modifier.weight(1f)) { Text("DECLINED", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                }
            } else {
                if (doc.paymentSyncAlert.isNotBlank()) {
                    LedgerCard(Modifier.fillMaxWidth(), accent = Hb.StampRed,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(doc.paymentSyncAlert, Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall, color = Hb.StampRed)
                            TextButton(onClick = { actions.dismissPaymentAlert(doc) }) {
                                Text("DISMISS", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (balance > 0 && status != DocStatus.VOID) {
                    val hasActiveLink = PaymentSecurity.isValidPaymentUrl(doc.paymentUrl) &&
                        doc.paymentLinkState == PaymentLinkState.ACTIVE
                    if (hasActiveLink) {
                        LedgerCard(Modifier.fillMaxWidth(), accent = Hb.StampGreen,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("ONLINE PAYMENT LINK ACTIVE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Hb.StampGreen, fontWeight = FontWeight.Black)
                                Text(doc.paymentUrl, style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HammerOutlineButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Payment link", doc.paymentUrl))
                                        message = "Payment link copied."
                                    }, modifier = Modifier.weight(1f)) {
                                        Text("COPY LINK", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 12.sp)
                                    }
                                    HammerOutlineButton(onClick = { actions.syncPaymentsNow() },
                                        modifier = Modifier.weight(1f)) {
                                        Text(if (state.paymentBusy) "SYNCING..." else "CHECK PAID",
                                            fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    } else if (!Entitlements.canUseOnlinePayments(state.isPro)) {
                        HammerOutlineButton(onClick = { nav(Route.Paywall) },
                            modifier = Modifier.fillMaxWidth()) {
                            Text("PAY ONLINE LINK + AUTO-PAID (PRO)", fontWeight = FontWeight.Black)
                        }
                    } else if (state.settings.stripeConnected) {
                        HammerOutlineButton(onClick = { actions.generatePaymentLink(doc) },
                            modifier = Modifier.fillMaxWidth()) {
                            Text(when {
                                state.paymentBusy -> "CREATING PAYMENT LINK..."
                                doc.paymentLinkState == PaymentLinkState.STALE -> "REFRESH STALE PAYMENT LINK"
                                doc.paymentLinkState == PaymentLinkState.EXPIRED -> "RENEW EXPIRED PAYMENT LINK"
                                else -> "CREATE ONLINE PAYMENT LINK"
                            }, fontWeight = FontWeight.Black)
                        }
                    }
                    HammerButton(onClick = { showPayment = true }, modifier = Modifier.fillMaxWidth(),
                        containerColor = Hb.Steel, contentColor = Hb.Paper, height = 62.dp) {
                        Text("RECORD PAYMENT", fontWeight = FontWeight.Black)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (doc.status == DocStatus.DRAFT)
                        HammerOutlineButton(onClick = { actions.setDocStatus(doc, DocStatus.SENT) },
                            modifier = Modifier.weight(1f)) { Text("MARK SENT", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                    if (status != DocStatus.PAID && status != DocStatus.VOID)
                        HammerOutlineButton(onClick = {
                            actions.recordPayment(Payment(docId = doc.id,
                                amountCents = balance, epochDay = todayEpochDay(),
                                method = "Paid in full"))
                            actions.setDocStatus(doc, DocStatus.PAID)
                        }, modifier = Modifier.weight(1f)) { Text("MARK PAID", fontWeight = FontWeight.Bold) }
                    if (status != DocStatus.VOID)
                        HammerOutlineButton(onClick = { actions.setDocStatus(doc, DocStatus.VOID) },
                            modifier = Modifier.weight(1f)) { Text("VOID", fontWeight = FontWeight.Bold) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HammerOutlineButton(onClick = {
                    if (!Entitlements.canCreateInvoice(state.isPro,
                            state.invoicesThisMonth(todayEpochDay())) && !isEstimate) {
                        nav(Route.Paywall)
                    } else actions.duplicateDocument(doc) { nav(Route.DocDetail(it)) }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null); Text(" DUPLICATE", fontWeight = FontWeight.Bold)
                }
                HammerOutlineButton(onClick = { showDelete = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Delete, contentDescription = null); Text(" DELETE", fontWeight = FontWeight.Bold)
                }
            }
            val docPayments = state.payments.filter { it.docId == doc.id }
            if (docPayments.isNotEmpty()) SectionTitle("Payments")
        }
        items(state.payments.filter { it.docId == doc.id }, key = { it.id }) { payment ->
            LedgerCard(Modifier.fillMaxWidth(), accent = Hb.StampGreen,
                contentPadding = PaddingValues(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
        var method by remember { mutableStateOf("Zelle") }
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
                        PAYMENT_METHODS) {
                        method = PAYMENT_METHODS[it]
                    }
                    LabeledField("Note (optional)", note, { note = it })
                    payError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("Manual record only.",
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
    state.paymentMessage?.let { msg ->
        AlertDialog(onDismissRequest = { actions.clearPaymentMessage() }, title = { Text(msg) },
            confirmButton = { TextButton(onClick = { actions.clearPaymentMessage() }) { Text("OK") } })
    }
}

/** Share-sheet intent for a generated PDF (no print intent exists in-app;
 *  printing goes through the receiving app / share sheet). */
internal fun pdfShareIntent(uri: android.net.Uri, isEstimate: Boolean, number: String,
                            clientName: String, businessName: String,
                            totalText: String, dueText: String,
                            paymentUrl: String = ""): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT,
            "${if (isEstimate) "Estimate" else "Invoice"} $number from " +
                businessName.ifBlank { "HammerBill" })
        val paySection = if (!isEstimate && paymentUrl.isNotBlank()) {
            "\nPay online: $paymentUrl\n"
        } else ""
        putExtra(Intent.EXTRA_TEXT,
            "Hi $clientName,\n\nPlease find " +
                "${if (isEstimate) "estimate" else "invoice"} $number attached " +
                "($totalText" +
                if (isEstimate) ").\n" else ", due $dueText).\n" +
                paySection +
                "\nThank you,\n$businessName")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
