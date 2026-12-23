package com.singhsec.forgebill

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HammerBillRoot(this) }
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

        if (state.loaded && !state.settings.onboarded) {
            OnboardingScreen(state, actions) { }
            return@HammerBillTheme
        }

        val tabs = listOf(
            Route.Home to ("Home" to Icons.Filled.Home),
            Route.Documents to ("Docs" to Icons.Filled.Description),
            Route.Timer to ("Timer" to Icons.Filled.Timer),
            Route.Clients to ("Clients" to Icons.Filled.People),
            Route.More to ("More" to Icons.Filled.MoreHoriz),
        )
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                NavigationBar {
                    tabs.forEach { (r, labelIcon) ->
                        NavigationBarItem(
                            selected = route == r,
                            onClick = { tab(r) },
                            icon = { Icon(labelIcon.second, contentDescription = labelIcon.first) },
                            label = { Text(labelIcon.first) },
                        )
                    }
                }
            },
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
