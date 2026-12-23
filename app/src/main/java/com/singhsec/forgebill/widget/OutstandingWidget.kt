package com.singhsec.forgebill.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.color.ColorProvider
import androidx.compose.ui.graphics.Color
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.singhsec.forgebill.MainActivity
import com.singhsec.forgebill.core.Money
import com.singhsec.forgebill.core.formatDuration
import com.singhsec.forgebill.core.outstandingCents
import com.singhsec.forgebill.core.overdueCents
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.HammerBillDatabase
import kotlinx.coroutines.flow.first

class OutstandingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = HammerBillDatabase.get(context).dao()
        val docs = dao.documents().first()
        val lines = dao.lines().first()
        val payments = dao.payments().first()
        val profile = dao.profileOnce()
        val currency = profile?.currency ?: "USD"
        val today = todayEpochDay()
        val outstanding = Money.format(outstandingCents(docs, lines, payments, today, currency), currency)
        val overdue = overdueCents(docs, lines, payments, today, currency)
        val open = dao.openTimeEntry()
        val timerText = open?.let {
            "⏱ ${formatDuration(it.elapsedSeconds(System.currentTimeMillis()))} · " +
                listOf(it.clientName, it.jobLabel).filter { s -> s.isNotBlank() }
                    .joinToString(" · ")
        } ?: "No timer running"
        provideContent {
            WidgetBody(outstanding,
                if (overdue > 0) "${Money.format(overdue, currency)} overdue" else "Nothing overdue",
                timerText)
        }
    }
}

@Composable
private fun WidgetBody(outstanding: String, overdue: String, timer: String) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(ColorProvider(Color(0xFFFAF7F2), Color(0xFF1C1917)))
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Text("HammerBill · Outstanding",
            style = TextStyle(fontSize = 12.sp, color = ColorProvider(Color(0xFF57534E), Color(0xFFD6D3D1))))
        Text(outstanding, style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold,
            color = ColorProvider(Color(0xFF1C1917), Color(0xFFFAF7F2))))
        Text(overdue, style = TextStyle(fontSize = 13.sp,
            color = ColorProvider(Color(0xFF57534E), Color(0xFFD6D3D1))))
        Text(timer, style = TextStyle(fontSize = 13.sp, color = ColorProvider(Color(0xFFB45309), Color(0xFFF59E0B))))
    }
}

class OutstandingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OutstandingWidget()
}
