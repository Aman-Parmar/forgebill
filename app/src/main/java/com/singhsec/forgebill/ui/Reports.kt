package com.singhsec.forgebill.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.singhsec.forgebill.ui.theme.Hb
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

    val maxAging = aging.values.max().coerceAtLeast(1)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenHeader("Reports", back)
            Text("The numbers behind getting paid — received, owed, and what each job kept.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            if (otherCurrencyCount > 0) Text(
                "Showing $currency only. $otherCurrencyCount invoice(s) in other " +
                    "currencies are not included in these totals.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionTitle("Revenue received by month")
            SteelPanel(Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom) {
                        Column {
                            Text("LAST 6 MONTHS", style = MaterialTheme.typography.labelSmall,
                                color = Hb.Paper.copy(alpha = 0.6f))
                            MoneyText(months.sumOf { it.second }, currency, bold = true,
                                style = MaterialTheme.typography.headlineMedium, color = Hb.Paper)
                        }
                        Text("RECEIVED", style = MaterialTheme.typography.labelMedium, color = Hb.Safety)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().height(150.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom) {
                        months.forEachIndexed { i, (label, cents) ->
                            val isMax = cents == maxMonth && cents > 0
                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                                modifier = Modifier.fillMaxHeight().weight(1f)) {
                                Text(if (cents > 0) Money.format(cents, currency).substringBefore(".") else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isMax) Hb.Safety else Hb.Paper.copy(alpha = 0.75f),
                                    maxLines = 1)
                                Spacer(Modifier.height(5.dp))
                                Box(Modifier.width(36.dp)
                                    .height((92 * cents / maxMonth).toInt().coerceAtLeast(4).dp)
                                    .background(if (isMax) Hb.Safety else Hb.SteelLine))
                                Spacer(Modifier.height(6.dp))
                                Text(label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Hb.Paper.copy(alpha = 0.75f))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Hb.SteelLine))
                }
            }
            SectionTitle("Outstanding aging")
            LedgerCard(Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(AgingBucket.CURRENT to ("Not yet due" to Hb.StampGrey),
                        AgingBucket.DAYS_1_30 to ("1–30 days overdue" to Hb.StampAmber),
                        AgingBucket.DAYS_31_60 to ("31–60 days" to Color(0xFFD35400)),
                        AgingBucket.DAYS_61_90 to ("61–90 days" to Hb.StampRed),
                        AgingBucket.OVER_90 to ("Over 90 days" to Hb.StampRed)
                    ).forEach { (bucket, labelColor) ->
                        val (label, color) = labelColor
                        val cents = aging[bucket] ?: 0
                        Column {
                            Row(Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (cents > 0 && bucket != AgingBucket.CURRENT) color
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(cents, currency, bold = true,
                                    color = if (cents > 0 && bucket != AgingBucket.CURRENT) color
                                    else MaterialTheme.colorScheme.onSurface)
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.fillMaxWidth().height(10.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth(
                                    (cents.toFloat() / maxAging).coerceIn(0f, 1f))
                                    .height(10.dp).background(color))
                            }
                        }
                    }
                }
            }
            SectionTitle("Tax collected (paid invoices)")
            LedgerCard(Modifier.fillMaxWidth(), accent = Hb.Safety,
                contentPadding = PaddingValues(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("TOTAL TAX ON PAID INVOICES",
                            style = MaterialTheme.typography.labelMedium)
                        MoneyText(taxCollected, currency, bold = true,
                            style = MaterialTheme.typography.titleLarge)
                    }
                    taxByRate.toSortedMap().forEach { (rate, amt) ->
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("At ${com.singhsec.forgebill.core.bpsText(rate)}%",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            LedgerCard(Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InitialBlock(name, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                        maxLines = 1)
                    MoneyText(cents, currency, bold = true,
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (jobProfit.isNotEmpty()) {
            item { SectionTitle("Per-job profit (invoiced − expenses − time)") }
            items(jobProfit) { (job, invoiced, profit) ->
                LedgerCard(Modifier.fillMaxWidth(),
                    accent = if (profit >= 0) Hb.StampGreen else Hb.StampRed,
                    contentPadding = PaddingValues(start = 18.dp, end = 16.dp, top = 13.dp, bottom = 13.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(job, fontWeight = FontWeight.Bold)
                            Text("Invoiced ${Money.format(invoiced, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            MoneyText(profit, currency, bold = true,
                                style = MaterialTheme.typography.titleLarge,
                                color = if (profit >= 0) Hb.StampGreen else Hb.StampRed)
                            Text(if (profit >= 0) "KEPT" else "UNDERWATER",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (profit >= 0) Hb.StampGreen else Hb.StampRed)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
