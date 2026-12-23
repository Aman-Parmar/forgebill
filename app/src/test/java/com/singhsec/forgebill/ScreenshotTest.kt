package com.singhsec.forgebill

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.singhsec.forgebill.ui.HazardStripe
import com.singhsec.forgebill.ui.theme.Hb
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.ui.Actions
import com.singhsec.forgebill.ui.ClientsScreen
import com.singhsec.forgebill.ui.DocDetailScreen
import com.singhsec.forgebill.ui.DocEditorScreen
import com.singhsec.forgebill.ui.DocumentsScreen
import com.singhsec.forgebill.ui.ExpensesScreen
import com.singhsec.forgebill.ui.CatalogScreen
import com.singhsec.forgebill.ui.HomeScreen
import com.singhsec.forgebill.ui.MileageScreen
import com.singhsec.forgebill.ui.MoreScreen
import com.singhsec.forgebill.ui.OnboardingScreen
import com.singhsec.forgebill.ui.SettingsScreen
import com.singhsec.forgebill.ui.PaywallScreen
import com.singhsec.forgebill.ui.ReportsScreen
import com.singhsec.forgebill.ui.TimerScreen
import com.singhsec.forgebill.ui.Route
import com.singhsec.forgebill.ui.theme.HammerBillTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val composeRule = createComposeRule()
    private val state = sampleState()
    private val actions = Actions()

    private fun shot(content: @Composable () -> Unit) {
        composeRule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) { content() }
                }
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    @Test fun phone01Home() = shot { HomeScreen(state) {} }
    @Test fun phone02Documents() = shot { DocumentsScreen(state) {} }
    @Test fun phone03InvoiceDetail() = shot {
        DocDetailScreen(state, actions, 1, {}, {})
    }
    @Test fun phone04InvoiceEditor() {
        composeRule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) {
                        DocEditorScreen(state, actions, 1, DocKind.INVOICE, {}, {})
                    }
                }
            }
        }
        repeat(3) { composeRule.onRoot().performTouchInput { swipeUp() } }
        composeRule.onRoot().captureRoboImage()
    }
    @Test fun phone05Timer() = shot { TimerScreen(state, actions) {} }
    @Test fun phone06Clients() = shot { ClientsScreen(state, actions) {} }
    @Test fun phone07Reports() = shot { ReportsScreen(state, {}, {}) }
    @Test fun phone08Expenses() = shot { ExpensesScreen(state, actions, {}, {}) }
    @Test fun phone09Paywall() = shot {
        PaywallScreen(state.copy(isPro = false), actions) {}
    }
    @Test fun phone11Onboarding() = shot { OnboardingScreen(state, actions) {} }
    @Test fun phone12Toolbox() = shot { MoreScreen(state) {} }
    @Test fun phone13Catalog() = shot { CatalogScreen(state, actions) {} }
    @Test fun phone14Mileage() = shot { MileageScreen(state, actions, {}, {}) }
    @Test fun phone15Settings() = shot { SettingsScreen(state, actions, {}, {}) }
    @Test fun phone16HomeEmpty() = shot {
        HomeScreen(state.copy(documents = emptyList(), payments = emptyList(),
            timeEntries = emptyList())) {}
    }
    @Test fun phone17BoardNav() {
        composeRule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize(),
                    bottomBar = { HammerCommandBar(Route.Home) {} }) { padding ->
                    Box(Modifier.padding(padding)) { HomeScreen(state) {} }
                }
            }
        }
        composeRule.onRoot().captureRoboImage()
    }
    @Test fun phone18SettingsExport() {
        composeRule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) { SettingsScreen(state, actions, {}, {}) }
                }
            }
        }
        repeat(3) { composeRule.onRoot().performTouchInput { swipeUp() } }
        composeRule.onRoot().captureRoboImage()
    }
    @Test fun phone19PaywallPlans() {
        composeRule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) {
                        PaywallScreen(state.copy(isPro = false), actions) {}
                    }
                }
            }
        }
        repeat(2) { composeRule.onRoot().performTouchInput { swipeUp() } }
        composeRule.onRoot().captureRoboImage()
    }
    @Test fun phone20EstimateConvert() {
        composeRule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) {
                        DocDetailScreen(state, actions, 4, {}, {})
                    }
                }
            }
        }
        repeat(2) { composeRule.onRoot().performTouchInput { swipeUp() } }
        composeRule.onRoot().captureRoboImage()
    }

    /** Watch timer presented on a phone canvas for the Play phone set. */
    @Test fun phone21WatchOnPhone() = shot {
        Column(Modifier.fillMaxSize().background(Hb.Steel).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text("ON YOUR WRIST", color = Hb.Safety, fontWeight = FontWeight.Black,
                fontSize = 13.sp, letterSpacing = 2.sp)
            Spacer(Modifier.height(28.dp))
            Box(Modifier.size(300.dp).clip(CircleShape).background(Hb.JobsiteBlack),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("● RUNNING", color = Hb.Safety, fontWeight = FontWeight.Black,
                        fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("1:47:00", color = Hb.Paper, fontWeight = FontWeight.Black,
                        fontSize = 52.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Maple Street Bakery", color = Hb.Paper.copy(alpha = 0.75f),
                        fontSize = 15.sp)
                    Text("Panel upgrade", color = Hb.Paper.copy(alpha = 0.55f),
                        fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(28.dp))
            Text("Timer syncs to your phone invoice.",
                color = Hb.Paper, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            Box(Modifier.fillMaxWidth()) { HazardStripe() }
        }
    }

    @Test fun phone22HomeLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides
                Density(density.density, fontScale = 1.3f)) {
                HammerBillTheme(dark = false) {
                    Scaffold(Modifier.fillMaxSize()) { padding ->
                        Box(Modifier.padding(padding)) { HomeScreen(state) {} }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    @Test fun phone23PaywallDark() {
        composeRule.setContent {
            HammerBillTheme(dark = true) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) {
                        PaywallScreen(state.copy(isPro = false), actions) {}
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    @Test fun phone10HomeDark() {
        composeRule.setContent {
            HammerBillTheme(dark = true) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) { HomeScreen(state) {} }
                }
            }
        }
        composeRule.onRoot().captureRoboImage()
    }
}
