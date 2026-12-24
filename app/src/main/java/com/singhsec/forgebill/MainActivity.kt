package com.singhsec.forgebill

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.singhsec.forgebill.ui.AppViewModel
import com.singhsec.forgebill.ui.CatalogScreen
import com.singhsec.forgebill.ui.ClientEditScreen
import com.singhsec.forgebill.ui.ClientsScreen
import com.singhsec.forgebill.ui.DocDetailScreen
import com.singhsec.forgebill.ui.DocEditorScreen
import com.singhsec.forgebill.ui.DocumentsScreen
import com.singhsec.forgebill.ui.ExpensesScreen
import com.singhsec.forgebill.ui.HomeScreen
import com.singhsec.forgebill.ui.MileageScreen
import com.singhsec.forgebill.ui.MoreScreen
import com.singhsec.forgebill.ui.OnboardingScreen
import com.singhsec.forgebill.ui.PaywallScreen
import com.singhsec.forgebill.ui.ProfileScreen
import com.singhsec.forgebill.ui.RecurringScreen
import com.singhsec.forgebill.ui.ReportsScreen
import com.singhsec.forgebill.ui.Route
import com.singhsec.forgebill.ui.SettingsScreen
import com.singhsec.forgebill.ui.TimerScreen
import com.singhsec.forgebill.ui.theme.HammerBillTheme
import com.singhsec.forgebill.ui.theme.Hb

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLink(intent)
        setContent { HammerBillRoot(this, vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (data.scheme == "hammerbill" && data.host == "connect" &&
            data.path?.startsWith("/return") == true
        ) {
            if (data.getQueryParameter("status") == "ok") {
                vm.actions(this).refreshStripeConnect()
            }
        }
    }
}

@Composable
fun HammerBillRoot(activity: ComponentActivity?, vm: AppViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val dark = when (state.settings.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    HammerBillTheme(dark = dark) {
        val actions = remember(activity) { vm.actions(activity) }
        val stack = remember { mutableStateListOf<Route>(Route.Home) }
        val route = stack.last()
        fun nav(r: Route) { stack.add(r) }
        fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        fun tab(r: Route) { stack.clear(); stack.add(r) }
        BackHandler(enabled = stack.size > 1) { back() }

        if (state.loaded && state.settingsLoaded && !state.settings.onboarded) {
            OnboardingScreen(state, actions) { firstInvoice ->
                if (firstInvoice) {
                    stack.clear()
                    stack.add(Route.DocEdit(0, com.singhsec.forgebill.data.DocKind.INVOICE))
                }
            }
            return@HammerBillTheme
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = { HammerCommandBar(route) { tab(it) } },
        ) { padding ->
            androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
                when (val r = route) {
                    Route.Home -> HomeScreen(state, ::nav)
                    Route.Documents -> DocumentsScreen(state, ::nav)
                    Route.Timer -> TimerScreen(state, actions, ::nav)
                    Route.Clients -> ClientsScreen(state, actions, ::nav)
                    Route.More -> MoreScreen(state, ::nav)
                    is Route.DocDetail -> DocDetailScreen(state, actions, r.id, ::nav, ::back)
                    is Route.DocEdit -> DocEditorScreen(state, actions, r.id, r.kind, ::nav, ::back)
                    is Route.ClientEdit -> ClientEditScreen(state, actions, r.id, ::back)
                    Route.Expenses -> ExpensesScreen(state, actions, ::nav, ::back)
                    Route.Mileage -> MileageScreen(state, actions, ::nav, ::back)
                    Route.Catalog -> CatalogScreen(state, actions, ::back)
                    Route.Recurring -> RecurringScreen(state, actions, ::nav, ::back)
                    Route.Reports -> ReportsScreen(state, ::nav, ::back)
                    Route.Settings -> SettingsScreen(state, actions, ::nav, ::back)
                    Route.Profile -> ProfileScreen(state, actions, ::back)
                    Route.Paywall -> PaywallScreen(state, actions, ::back)
                    Route.Onboarding -> OnboardingScreen(state, actions) { tab(Route.Home) }
                }
            }
        }
    }
}

/** Command bar: a charcoal plate with a safety-yellow selector, glove-sized. */
@Composable
fun HammerCommandBar(route: Route, onTab: (Route) -> Unit) {
    val tabs = listOf(
        Route.Home to ("Board" to Icons.Filled.Home),
        Route.Documents to ("Docs" to Icons.Filled.Description),
        Route.Timer to ("Timer" to Icons.Filled.Timer),
        Route.Clients to ("Clients" to Icons.Filled.People),
        Route.More to ("Toolbox" to Icons.Filled.MoreHoriz),
    )
    Column(Modifier.fillMaxWidth().background(Hb.Steel).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hb.SteelLine))
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            tabs.forEach { (r, labelIcon) ->
                val selected = route == r
                Column(
                    Modifier.weight(1f).fillMaxSize()
                        .clickable { onTab(r) }
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                            contentDescription = labelIcon.first
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(5.dp)
                        .background(if (selected) Hb.Safety else Hb.Steel))
                    Spacer(Modifier.height(9.dp))
                    Icon(labelIcon.second, contentDescription = null,
                        modifier = Modifier.size(25.dp),
                        tint = if (selected) Hb.Safety else Hb.Paper.copy(alpha = 0.62f))
                    Spacer(Modifier.height(3.dp))
                    Text(labelIcon.first, fontSize = 11.sp, letterSpacing = 0.2.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) Hb.Paper else Hb.Paper.copy(alpha = 0.62f),
                        maxLines = 1)
                }
            }
        }
    }
}
