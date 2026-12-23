package com.singhsec.forgebill.wear

import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Typography
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.Text
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WearApp() }
    }
}

fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

@Composable
fun WearApp(initial: WearState.Snapshot? = null) {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(initial ?: WearState.load(context)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pickingClient by remember { mutableStateOf(false) }

    LaunchedEffect(snapshot.timerRunning) {
        while (snapshot.timerRunning) { delay(1000); now = System.currentTimeMillis() }
    }
    // Refresh cached state when the screen opens / every few seconds.
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            if (initial == null) snapshot = WearState.load(context)
        }
    }

    val elapsed = snapshot.timerElapsedSec +
        if (snapshot.timerRunning && snapshot.timerUpdatedMs > 0)
            ((now - snapshot.timerUpdatedMs) / 1000).coerceAtLeast(0) else 0

    fun send(command: String, clientId: Long = 0, clientName: String = "", job: String = "") {
        try {
            val request = PutDataMapRequest.create("/hammerbill/timer").apply {
                dataMap.putString("command", command)
                dataMap.putLong("clientId", clientId)
                dataMap.putString("clientName", clientName)
                dataMap.putString("job", job)
                dataMap.putLong("sentMs", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(request)
        } catch (e: Exception) { }
        try {
            context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { }
    }

    MaterialTheme(typography = WearTypography) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize().background(Color(0xFF0B0D0F))
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(18.dp))
                    Text("OUTSTANDING", style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFC400))
                    Text(snapshot.outstandingText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black, color = Color(0xFFF4F1E8))
                }
            }
            val hasOpenTimer = snapshot.timerLabel.isNotBlank() || snapshot.timerRunning ||
                snapshot.timerElapsedSec > 0
            if (!snapshot.isPro && initial == null && !hasOpenTimer) {
                item {
                    Text("Watch timer is a Pro feature. Enable Pro in the phone app.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFFB9BEC4))
                }
            }
            if (hasOpenTimer) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(snapshot.timerLabel.ifBlank { "Job timer" },
                            style = MaterialTheme.typography.bodySmall, color = Color(0xFFB9BEC4))
                        Text(if (snapshot.timerRunning) "● ON THE CLOCK" else "❚❚ PAUSED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFC400), fontWeight = FontWeight.Black)
                        Text(formatDuration(elapsed),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
                    }
                }
                item {
                    if (snapshot.timerRunning) {
                        Button(onClick = {
                            send("pause")
                            WearState.saveLocalTimer(context, false, elapsed, snapshot.timerLabel)
                            snapshot = WearState.load(context)
                        }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFFC400), contentColor = Color(0xFF171A1D))) {
                            Text("PAUSE", fontWeight = FontWeight.Black)
                        }
                    } else {
                        Button(onClick = {
                            send("resume")
                            WearState.saveLocalTimer(context, true, elapsed, snapshot.timerLabel)
                            snapshot = WearState.load(context)
                        }, modifier = Modifier.fillMaxWidth()) { Text("RESUME", fontWeight = FontWeight.Black) }
                    }
                }
                item {
                    OutlinedButton(onClick = {
                        send("stop")
                        WearState.saveLocalTimer(context, false, 0, "")
                        snapshot = WearState.load(context)
                    }, modifier = Modifier.fillMaxWidth()) { Text("STOP & SAVE", fontWeight = FontWeight.Black, color = Color(0xFFFF8A80)) }
                }
            } else if (!snapshot.isPro && initial == null) {
                // Free: no start button on the watch (phone timer stays free).
            } else if (pickingClient) {
                item { Text("Start timer for", style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB9BEC4)) }
                items(snapshot.clients.ifEmpty { listOf(0L to "General job") }) { (id, name) ->
                    Button(onClick = {
                        send("start", id, if (id == 0L) "" else name, "")
                        WearState.saveLocalTimer(context, true, 0, name)
                        snapshot = WearState.load(context)
                        pickingClient = false
                    }, modifier = Modifier.fillMaxWidth()) { Text(name) }
                }
                item {
                    OutlinedButton(onClick = { pickingClient = false },
                        modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                }
            } else {
                item {
                    Button(onClick = { pickingClient = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFFC400), contentColor = Color(0xFF171A1D))) {
                        Text("START TIMER", fontWeight = FontWeight.Black)
                    }
                }
            }
            if (snapshot.todayJobs.isNotEmpty()) {
                item {
                    Text("TODAY", style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFC400))
                }
                items(snapshot.todayJobs) { job ->
                    Text(job, style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB9BEC4), textAlign = TextAlign.Center)
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}


// Archivo (OFL, subset; docs/licenses in phone repo) — same voice as phone.
private val Archivo = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_bold, FontWeight.Bold),
)
private val ArchivoExpanded = FontFamily(
    Font(R.font.archivo_expanded_extrabold, FontWeight.ExtraBold),
)
private fun wstyle(f: FontFamily, w: FontWeight, size: Int, line: Int, ls: Float = 0f) =
    TextStyle(fontFamily = f, fontWeight = w, fontSize = size.sp, lineHeight = line.sp,
        letterSpacing = ls.sp, fontFeatureSettings = "tnum")
private val WearTypography = Typography(
    displayMedium = wstyle(ArchivoExpanded, FontWeight.ExtraBold, 40, 42, -0.8f),
    titleLarge = wstyle(ArchivoExpanded, FontWeight.ExtraBold, 24, 28, -0.24f),
    titleMedium = wstyle(Archivo, FontWeight.Bold, 16, 20),
    bodyMedium = wstyle(Archivo, FontWeight.Normal, 15, 22),
    bodySmall = wstyle(Archivo, FontWeight.Normal, 13, 19),
    labelMedium = wstyle(Archivo, FontWeight.Bold, 12, 15, 0.96f),
    labelSmall = wstyle(Archivo, FontWeight.Bold, 11, 14, 0.88f),
)
