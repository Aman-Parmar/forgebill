package com.singhsec.forgebill.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.formatDay
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.ui.theme.Hb
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.roundToLong

/* ------------------------------------------------------------------ money */

@Composable
fun MoneyText(
    cents: Long,
    currency: String,
    bold: Boolean = false,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
) {
    Text(
        Money.format(cents, currency),
        style = style.copy(fontFeatureSettings = "tnum"),
        fontWeight = if (bold) FontWeight.ExtraBold else style.fontWeight,
        color = color,
        modifier = modifier,
        maxLines = 1,
    )
}

/** Hero money counts up once — the number you came to see lands with weight. */
@Composable
fun AnimatedMoneyText(
    cents: Long,
    currency: String,
    style: TextStyle,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(cents) {
        anim.animateTo(cents.toFloat(), tween(750, easing = FastOutSlowInEasing))
    }
    Text(
        Money.format(anim.value.roundToLong(), currency),
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        modifier = modifier,
        maxLines = 1,
    )
}

/* ------------------------------------------------------------ status stamp */

fun statusLabel(status: String): String = when (status) {
    DocStatus.PAID -> "PAID"
    DocStatus.OVERDUE -> "OVERDUE"
    DocStatus.PARTIAL -> "PART PAID"
    DocStatus.SENT -> "SENT"
    DocStatus.VOID -> "VOID"
    DocStatus.ACCEPTED -> "ACCEPTED"
    DocStatus.DECLINED -> "DECLINED"
    else -> "DRAFT"
}

fun statusColor(status: String): Color = when (status) {
    DocStatus.PAID, DocStatus.ACCEPTED -> Hb.StampGreen
    DocStatus.OVERDUE, DocStatus.DECLINED -> Hb.StampRed
    DocStatus.PARTIAL -> Hb.StampAmber
    DocStatus.SENT -> Hb.StampBlue
    else -> Hb.StampGrey
}

/**
 * Status as a rubber stamp: double-ruled, slightly rotated, stamped in with a
 * quick scale settle. Readable at arm's length, unmistakable in a list.
 */
@Composable
fun StatusStamp(status: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val color = statusColor(status)
    val label = statusLabel(status)
    val scale = remember(status) { Animatable(1.45f) }
    val fade = remember(status) { Animatable(0f) }
    LaunchedEffect(status) {
        fade.animateTo(1f, tween(90))
        scale.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                rotationZ = -2f
                scaleX = scale.value
                scaleY = scale.value
            }
            .alpha(fade.value)
            .border(if (large) 2.5.dp else 2.dp, color, RoundedCornerShape(2.dp))
            .padding(2.dp)
            .border(1.dp, color.copy(alpha = 0.75f), RoundedCornerShape(1.dp))
            .padding(horizontal = if (large) 12.dp else 8.dp, vertical = if (large) 5.dp else 3.dp)
            .semantics { contentDescription = "Status: $label" },
    ) {
        Text(
            label,
            color = color,
            fontWeight = FontWeight.Black,
            fontSize = if (large) 16.sp else 11.sp,
            letterSpacing = if (large) 1.28.sp else 0.88.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun ProBadge() {
    Box(
        Modifier
            .background(Hb.Safety, RoundedCornerShape(2.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text("PRO", color = Hb.Steel, fontWeight = FontWeight.Bold,
            fontSize = 11.sp, letterSpacing = 0.88.sp)
    }
}

/* ----------------------------------------------------------------- plates */

/** A squared ledger plate: hairline rule, optional status rail down the left. */
@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    accent: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    val bg = if (containerColor == Color.Unspecified) MaterialTheme.colorScheme.surface
    else containerColor
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (accent != null) {
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(6.dp)
                .background(accent))
        }
        Box(Modifier.padding(contentPadding)) { content() }
    }
}

/** Charcoal instrument panel — hero readouts, stopwatch, paywall. */
@Composable
fun SteelPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Hb.Steel)
            .border(1.dp, Hb.SteelLine, RoundedCornerShape(8.dp)),
    ) {
        CompositionLocalProvider(LocalContentColor provides Hb.Paper) {
            Box(Modifier.padding(contentPadding)) { content() }
        }
    }
}

/** A sheet of work-order paper. Stays paper in dark mode, like the real thing. */
@Composable
fun PaperSheet(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Hb.PaperRaised)
            .border(1.dp, Hb.PaperLine, RoundedCornerShape(6.dp)),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(7.dp).background(Hb.Safety))
            CompositionLocalProvider(LocalContentColor provides Hb.Ink) {
                Box(Modifier.padding(contentPadding)) { content() }
            }
        }
    }
}

/** Diagonal safety markings. Used once per screen, never as wallpaper. */
@Composable
fun HazardStripe(modifier: Modifier = Modifier, height: Dp = 9.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val stripe = 22.dp.toPx()
        var x = -stripe
        var i = 0
        while (x < size.width + stripe) {
            val path = Path().apply {
                moveTo(x, size.height)
                lineTo(x + stripe * 0.55f, 0f)
                lineTo(x + stripe * 1.1f, 0f)
                lineTo(x + stripe * 0.55f, size.height)
                close()
            }
            drawPath(path, if (i % 2 == 0) Hb.Safety else Hb.Steel)
            x += stripe * 0.55f
            i++
        }
    }
}

/* ----------------------------------------------------------------- labels */

@Composable
fun Eyebrow(text: String, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 14.dp, height = 4.dp).background(Hb.Safety))
        Spacer(Modifier.width(8.dp))
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = if (color == Color.Unspecified)
                MaterialTheme.colorScheme.onSurfaceVariant else color,
            maxLines = 1,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 14.dp, height = 4.dp).background(Hb.Safety))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant))
    }
}

@Composable
fun LedgerDivider(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Box(modifier.fillMaxWidth().height(1.dp).background(
        if (color == Color.Unspecified) MaterialTheme.colorScheme.outlineVariant else color))
}

/* ---------------------------------------------------------------- actions */

/** Glove-sized primary action: safety yellow, squared, 58dp tall. */
@Composable
fun HammerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    height: Dp = 58.dp,
    content: @Composable () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (containerColor == Color.Unspecified) Hb.Safety else containerColor,
            contentColor = if (contentColor == Color.Unspecified) Hb.Steel else contentColor,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) { content() }
}

@Composable
fun HammerOutlineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    height: Dp = 54.dp,
    content: @Composable () -> Unit,
) {
    val fg = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.5.dp, fg.copy(alpha = if (enabled) 0.85f else 0.3f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = fg),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) { content() }
}

/** Squared filter tag — a label off a parts bin, not a Material chip. */
@Composable
fun LedgerFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) Hb.Steel else MaterialTheme.colorScheme.surface)
            .border(1.5.dp,
                if (selected) Hb.Steel else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides
                if (selected) Hb.Safety else MaterialTheme.colorScheme.onSurface,
        ) { label() }
    }
}

/* ------------------------------------------------------------- empty state */

/** Custom Canvas motif: work-order clipboard, ruled lines, hammer across it. */
@Composable
fun WorkOrderIllustration(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.size(width = 168.dp, height = 118.dp)
        .semantics { contentDescription = "Work order illustration" }) {
        val w = size.width; val h = size.height
        // clipboard sheet
        drawRoundRect(Hb.PaperRaised, Offset(w * 0.16f, h * 0.06f),
            Size(w * 0.52f, h * 0.88f), CornerRadius(6f, 6f))
        drawRoundRect(ink, Offset(w * 0.16f, h * 0.06f),
            Size(w * 0.52f, h * 0.88f), CornerRadius(6f, 6f), style = Stroke(3f))
        // clip
        drawRoundRect(Hb.Steel, Offset(w * 0.34f, 0f), Size(w * 0.16f, h * 0.13f),
            CornerRadius(5f, 5f))
        drawRect(Hb.Safety, Offset(w * 0.16f, h * 0.17f), Size(w * 0.52f, h * 0.07f))
        // ruled ledger lines
        for (i in 0..3) {
            val y = h * (0.36f + i * 0.14f)
            drawLine(soft, Offset(w * 0.23f, y), Offset(w * (0.61f - i * 0.05f), y),
                strokeWidth = 4f, cap = StrokeCap.Square)
        }
        // total rule + figure block
        drawLine(ink, Offset(w * 0.23f, h * 0.86f), Offset(w * 0.61f, h * 0.86f),
            strokeWidth = 3f, cap = StrokeCap.Square)
        // hammer, diagonal across the sheet
        val hx = w * 0.58f; val hy = h * 0.30f
        drawLine(Hb.Steel, Offset(hx, hy), Offset(w * 0.88f, h * 0.86f),
            strokeWidth = 13f, cap = StrokeCap.Square)
        drawLine(Hb.Safety, Offset(w * 0.78f, h * 0.68f), Offset(w * 0.845f, h * 0.80f),
            strokeWidth = 13f, cap = StrokeCap.Square)
        val head = Path().apply {
            moveTo(w * 0.38f, h * 0.16f)
            lineTo(w * 0.66f, h * 0.08f)
            lineTo(w * 0.78f, h * 0.16f)
            lineTo(w * 0.70f, h * 0.30f)
            lineTo(w * 0.58f, h * 0.30f)
            lineTo(w * 0.52f, h * 0.38f)
            lineTo(w * 0.42f, h * 0.34f)
            close()
        }
        drawPath(head, Hb.Steel)
        drawRect(Hb.Safety, Offset(w * 0.40f, h * 0.20f), Size(w * 0.045f, h * 0.16f))
    }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    LedgerCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(22.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            WorkOrderIllustration()
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
            if (actionLabel != null) {
                Spacer(Modifier.height(16.dp))
                HammerButton(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
                    Text(actionLabel.uppercase(), fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ fields */

@Composable
private fun FieldLabel(label: String) {
    Text(label.uppercase(), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    Spacer(Modifier.height(5.dp))
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.tertiary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
)

@Composable
fun LabeledField(
    label: String, value: String, onChange: (String) -> Unit,
    modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true, minLines: Int = 1,
) {
    Column(modifier) {
        FieldLabel(label)
        OutlinedTextField(
            value = value, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .semantics { contentDescription = label },
            singleLine = singleLine, minLines = minLines,
            shape = RoundedCornerShape(3.dp), colors = fieldColors(),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        )
    }
}

@Composable
fun MoneyField(
    label: String, cents: Long, onChange: (Long) -> Unit,
    modifier: Modifier = Modifier, currency: String = "USD",
) {
    val symbol = try { java.util.Currency.getInstance(currency).symbol } catch (e: Exception) { "$" }
    var text by remember { mutableStateOf(if (cents == 0L) "" else Money.formatPlain(cents)) }
    var lastEmitted by remember { mutableStateOf(cents) }
    if (cents != lastEmitted) {
        lastEmitted = cents
        text = if (cents == 0L) "" else Money.formatPlain(cents)
    }
    Column(modifier) {
        FieldLabel(label)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it
                val parsed = Money.parseToCents(it)?.coerceAtLeast(0)
                if (parsed != null) { lastEmitted = parsed; onChange(parsed) }
                else if (it.isBlank()) { lastEmitted = 0; onChange(0) } },
            prefix = {
                Text(symbol, fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .semantics { contentDescription = label },
            singleLine = true, shape = RoundedCornerShape(3.dp), colors = fieldColors(),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }
}

@Composable
fun PickerField(
    label: String, value: String, options: List<String>,
    modifier: Modifier = Modifier, onPick: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier) {
        FieldLabel(label)
        Box {
            HammerOutlineButton(onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(), height = 56.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(value.ifBlank { "Select" }, fontWeight = FontWeight.Bold,
                        maxLines = 1, modifier = Modifier.weight(1f))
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, epochDay: Long, onPick: (Long) -> Unit,
              modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    Column(modifier) {
        FieldLabel(label)
        HammerOutlineButton(onClick = { show = true },
            modifier = Modifier.fillMaxWidth(), height = 56.dp) {
            Text(formatDay(epochDay), fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.fillMaxWidth())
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
                        onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC)
                            .toLocalDate().toEpochDay())
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Cancel") } }) {
            DatePicker(state = state)
        }
    }
}

/* ---------------------------------------------------------------- readouts */

@Composable
fun InstrumentReadout(
    label: String, value: String, modifier: Modifier = Modifier,
    valueColor: Color = Color.Unspecified, caption: String? = null,
) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(value, style = MaterialTheme.typography.titleLarge.copy(
            fontFeatureSettings = "tnum"),
            color = valueColor, maxLines = 1)
        if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier,
             valueColor: Color = Color.Unspecified) {
    LedgerCard(modifier, contentPadding = PaddingValues(14.dp)) {
        InstrumentReadout(label, value, valueColor = valueColor)
    }
}

/** Square directory block with a client's initials — a stencilled crate mark. */
@Composable
fun InitialBlock(name: String, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        .take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
    Box(
        modifier.size(size).clip(RoundedCornerShape(3.dp)).background(Hb.Steel),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, color = Hb.Safety, fontWeight = FontWeight.Black,
            fontSize = 17.sp, letterSpacing = 1.sp)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp)
            .background(Hb.Safety))
    }
}

/**
 * The footing block: subtotal − discount + tax = total, ruled like a ledger
 * and anchored so the eye lands on the total. Display only — math untouched.
 */
@Composable
fun TotalsBlock(
    subtotalCents: Long,
    discountCents: Long,
    taxCents: Long,
    taxLabel: String,
    totalCents: Long,
    currency: String,
    modifier: Modifier = Modifier,
    paidCents: Long = 0,
    balanceCents: Long? = null,
    depositCents: Long? = null,
    depositLabel: String = "Deposit due",
    onPaper: Boolean = false,
    onSteel: Boolean = false,
) {
    val soft = when { onPaper -> Hb.InkSoft; onSteel -> Hb.Paper.copy(alpha = 0.62f); else -> MaterialTheme.colorScheme.onSurfaceVariant }
    val rule = when { onPaper -> Hb.PaperLine; onSteel -> Hb.SteelLine; else -> MaterialTheme.colorScheme.outlineVariant }
    Column(modifier.fillMaxWidth()) {
        @Composable
        fun row(label: String, cents: Long, bold: Boolean = false, color: Color = Color.Unspecified) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium,
                    color = if (bold) color else soft,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
                MoneyText(cents, currency, bold = bold, color = color,
                    style = MaterialTheme.typography.bodyLarge)
            }
        }
        row("Subtotal", subtotalCents)
        if (discountCents > 0) row("Discount", -discountCents)
        if (taxCents > 0) row(taxLabel, taxCents)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(2.dp)
            .background(when { onPaper -> Hb.Ink; onSteel -> Hb.Safety; else -> MaterialTheme.colorScheme.onSurface }))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(rule))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("TOTAL", style = MaterialTheme.typography.labelLarge)
            MoneyText(totalCents, currency, bold = true,
                style = MaterialTheme.typography.headlineSmall)
        }
        if (paidCents > 0) row("Paid", -paidCents)
        if (balanceCents != null && paidCents > 0) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (balanceCents < 0) "OVERPAID / CREDIT" else "BALANCE DUE",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (balanceCents > 0) Hb.StampRed else Hb.StampGreen)
                MoneyText(kotlin.math.abs(balanceCents), currency, bold = true,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (balanceCents > 0) Hb.StampRed else Hb.StampGreen)
            }
        }
        if (depositCents != null && depositCents > 0) row(depositLabel, depositCents, bold = true)
    }
}

/** Mono document number, e.g. INV-1042 — set like a stamped serial. */
@Composable
fun DocNumber(number: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Text(number, modifier = modifier, color = color, maxLines = 1,
        style = TextStyle(fontFamily = com.singhsec.forgebill.ui.theme.HbPlexMono, fontWeight = FontWeight.Medium,
            fontSize = 13.sp, letterSpacing = 0.6.sp))
}
