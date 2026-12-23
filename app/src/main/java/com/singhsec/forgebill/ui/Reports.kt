package com.singhsec.forgebill.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Aging
import com.singhsec.forgebill.core.AgingBucket
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.TimerMath
import com.singhsec.forgebill.core.balanceCents
import com.singhsec.forgebill.core.effectiveStatus
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.core.totals
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun ReportsScreen(state: AppState, nav: (Route) -> Unit, back: () -> Unit) {
    val currency = state.profile.currency
    val today = todayEpochDay()
    if (!state.isPro) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            ScreenHeader("Reports", back)
            EmptyState("Reports are a Pro feature",
                "Revenue by month and client, overdue aging, tax collected and per-job profit. " +
                    "Your records and CSV export stay free either way.",
                "See Pro") { nav(Route.Paywall) }
        }
        return
    }
    // Reports are in the profile currency only — never sum across currencies.
    val invoices = state.documents.filter { it.kind == DocKind.INVOICE &&
        it.currency == currency &&
        it.status != DocStatus.VOID && it.status != DocStatus.DRAFT }
    val otherCurrencyCount = state.documents.count {
        it.kind == DocKind.INVOICE && it.currency != currency }
    val invoiceIds = invoices.map { it.id }.toSet()
    val reportPayments = state.payments.filter { it.docId in invoiceIds }

    // Revenue by month (payments received), last 6 months
    val months = (5 downTo 0).map { offset ->
        val date = LocalDate.ofEpochDay(today).minusMonths(offset.toLong())
        val from = date.withDayOfMonth(1).toEpochDay()
        val to = date.withDayOfMonth(date.lengthOfMonth()).toEpochDay()
        date.format(DateTimeFormatter.ofPattern("MMM")) to
            reportPayments.filter { it.epochDay in from..to }.sumOf { it.amountCents }
    }
    val maxMonth = months.maxOf { it.second }.coerceAtLeast(1)

    val byClient = invoices.groupBy { it.clientName.ifBlank { "Client" } }
        .map { (name, docs) -> name to docs.sumOf { it.totals(state.lines).totalCents } }
        .sortedByDescending { it.second }.take(8)

    val aging = AgingBucket.entries.associateWith { bucket ->
        invoices.filter {
            it.effectiveStatus(state.lines, state.payments, today) in
                setOf(DocStatus.SENT, DocStatus.PARTIAL, DocStatus.OVERDUE) &&
                Aging.bucket(it.dueEpochDay, today) == bucket
        }.sumOf { it.balanceCents(state.lines, state.payments).coerceAtLeast(0) }
    }
    val taxCollected = invoices.filter {
        it.effectiveStatus(state.lines, state.payments, today) == DocStatus.PAID
    }.sumOf { it.totals(state.lines).taxCents }
    val taxByRate = mutableMapOf<Int, Long>()
    invoices.filter { it.effectiveStatus(state.lines, state.payments, today) == DocStatus.PAID }
        .forEach { doc -> doc.totals(state.lines).taxByRateBps.forEach { (rate, amt) ->
            taxByRate[rate] = (taxByRate[rate] ?: 0) + amt } }

    // Per-job profit: invoiced - expenses - time value, grouped by job/client
    val jobKeys = (invoices.map { it.jobLabel.ifBlank { it.clientName } } +
        state.expenses.map { it.jobLabel } +
        state.timeEntries.map { it.jobLabel.ifBlank { it.clientName } })
        .filter { it.isNotBlank() }.distinct().take(10)
    val jobProfit = jobKeys.map { job ->
        val invoiced = invoices.filter {
            it.jobLabel.ifBlank { it.clientName } == job
        }.sumOf { it.totals(state.lines).totalCents }
        val expenses = state.expenses.filter { it.jobLabel == job }.sumOf { it.amountCents }
        val timeValue = state.timeEntries.filter {
            it.jobLabel.ifBlank { it.clientName } == job
        }.sumOf { e -> TimerMath.amountCents(
            TimerMath.billableMinutes(e.elapsedSeconds(System.currentTimeMillis()),
                state.settings.timerIncrementMinutes), e.rateCents) }
        Triple(job, invoiced, invoiced - expenses - timeValue)
    }.sortedByDescending { it.third }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Reports", back)
            if (otherCurrencyCount > 0) Text(
                "Showing $currency only. $otherCurrencyCount invoice(s) in other " +
                    "currencies are not included in these totals.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionTitle("Revenue received by month")
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp).height(140.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom) {
                    months.forEach { (label, cents) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                            modifier = Modifier.fillMaxHeight()) {
                            Text(Money.format(cents, currency),
                                style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.width(34.dp)
                                .height((90 * cents / maxMonth).toInt().coerceAtLeast(3).dp)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(MaterialTheme.colorScheme.primary))
                            Spacer(Modifier.height(4.dp))
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            SectionTitle("Outstanding aging")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(AgingBucket.CURRENT to "Not yet due",
                        AgingBucket.DAYS_1_30 to "1–30 days overdue",
                        AgingBucket.DAYS_31_60 to "31–60 days",
                        AgingBucket.DAYS_61_90 to "61–90 days",
                        AgingBucket.OVER_90 to "Over 90 days").forEach { (bucket, label) ->
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label)
                            MoneyText(aging[bucket] ?: 0, currency, bold = true)
                        }
                    }
                }
            }
            SectionTitle("Tax collected (paid invoices)")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total tax on paid invoices")
                        MoneyText(taxCollected, currency, bold = true)
                    }
                    taxByRate.toSortedMap().forEach { (rate, amt) ->
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("At ${com.singhsec.forgebill.core.bpsText(rate)}%")
                            MoneyText(amt, currency)
                        }
                    }
                    Text("Arithmetic summary only — not tax advice. Check figures with your accountant.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (byClient.isNotEmpty()) SectionTitle("Invoiced by client")
        }
        items(byClient) { (name, cents) ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(name, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    MoneyText(cents, currency, bold = true)
                }
            }
        }
        if (jobProfit.isNotEmpty()) {
            item { SectionTitle("Per-job profit (invoiced − expenses − time)") }
            items(jobProfit) { (job, invoiced, profit) ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(job, fontWeight = FontWeight.Bold)
                            Text("Invoiced ${Money.format(invoiced, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        MoneyText(profit, currency, bold = true,
                            color = if (profit >= 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
