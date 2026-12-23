package com.singhsec.forgebill.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.DocStatus
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun MoneyText(cents: Long, currency: String, bold: Boolean = false,
              style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
              color: Color = Color.Unspecified) {
    Text(Money.format(cents, currency), style = style,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, color = color)
}

@Composable
fun StatusChip(status: String) {
    val (label, color) = when (status) {
        DocStatus.PAID -> "Paid" to Color(0xFF15803D)
        DocStatus.OVERDUE -> "Overdue" to Color(0xFFB91C1C)
        DocStatus.PARTIAL -> "Partially paid" to Color(0xFFB45309)
        DocStatus.SENT -> "Sent" to Color(0xFF1D4ED8)
        DocStatus.VOID -> "Void" to Color(0xFF78716C)
        DocStatus.ACCEPTED -> "Accepted" to Color(0xFF15803D)
        DocStatus.DECLINED -> "Declined" to Color(0xFFB91C1C)
        else -> "Draft" to Color(0xFF57534E)
    }
    AssistChip(onClick = {}, label = { Text(label, color = color) })
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold, modifier = modifier.padding(vertical = 8.dp))
}

@Composable
fun EmptyState(title: String, body: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
fun LabeledField(label: String, value: String, onChange: (String) -> Unit,
                 modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
                 singleLine: Boolean = true, minLines: Int = 1) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        modifier = modifier.fillMaxWidth(), singleLine = singleLine, minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}

@Composable
fun MoneyField(label: String, cents: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier,
               currency: String = "USD") {
    val symbol = try { java.util.Currency.getInstance(currency).symbol } catch (e: Exception) { "$" }
    var text by remember { mutableStateOf(if (cents == 0L) "" else Money.formatPlain(cents)) }
    var lastEmitted by remember { mutableStateOf(cents) }
    if (cents != lastEmitted) {
        // External change (e.g. line replaced) — resync; own typing must not reformat.
        lastEmitted = cents
        text = if (cents == 0L) "" else Money.formatPlain(cents)
    }
    OutlinedTextField(value = text,
        onValueChange = { text = it
            val parsed = Money.parseToCents(it)?.coerceAtLeast(0)
            if (parsed != null) { lastEmitted = parsed; onChange(parsed) }
            else if (it.isBlank()) { lastEmitted = 0; onChange(0) } },
        label = { Text(label) }, prefix = { Text(symbol) },
        modifier = modifier.fillMaxWidth(), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

@Composable
fun PickerField(label: String, value: String, options: List<String>,
                modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(label, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value.ifBlank { "Select" }, color = MaterialTheme.colorScheme.onSurface)
                }
                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose $label")
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { i, opt ->
                DropdownMenuItem(text = { Text(opt) },
                    onClick = { expanded = false; onPick(i) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, epochDay: Long, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatDay(epochDay), color = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (show) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis =
                (if (epochDay > 0) epochDay else todayEpochDay()) * 86_400_000L)
        DatePickerDialog(onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    show = false
                    state.selectedDateMillis?.let { ms ->
                        onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay())
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Cancel") } }) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier,
             valueColor: Color = Color.Unspecified) {
    Card(modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = valueColor)
        }
    }
}

@Composable
fun ProBadge() {
    AssistChip(onClick = {}, label = { Text("PRO") },
        modifier = Modifier.size(width = 64.dp, height = 32.dp))
}
