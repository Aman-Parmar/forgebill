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
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.material3.GlanceTheme
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.dp
import com.singhsec.forgebill.MainActivity

class OutstandingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme { WidgetBody() } }
    }
}

@Composable
private fun WidgetBody() {
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(12.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Text("HammerBill", style = TextStyle())
        Text("Outstanding")
    }
}

class OutstandingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OutstandingWidget()
}
