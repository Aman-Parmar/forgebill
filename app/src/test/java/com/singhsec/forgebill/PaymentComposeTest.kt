package com.singhsec.forgebill

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.AppSettings
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.PaymentLinkState
import com.singhsec.forgebill.ui.Actions
import com.singhsec.forgebill.ui.AppState
import com.singhsec.forgebill.ui.DocDetailScreen
import com.singhsec.forgebill.ui.Route
import com.singhsec.forgebill.ui.SettingsScreen
import com.singhsec.forgebill.ui.theme.HammerBillTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
class PaymentComposeTest {
    @get:Rule val rule = createComposeRule()
    private val today = todayEpochDay()

    private fun show(content: @Composable () -> Unit) {
        rule.setContent {
            HammerBillTheme(dark = false) {
                Scaffold(Modifier.fillMaxSize()) { padding ->
                    Box(Modifier.padding(padding)) { content() }
                }
            }
        }
    }

    // Debug builds ungate payment links for owner testing; release Pro
    // gating is covered in PaymentLinksSecurityAndIntegrationTest.
    @Test fun freeUserUngatedInDebugBuildCreatesLink() {
        val doc = Document(
            id = 1, kind = DocKind.INVOICE, number = "INV-1",
            status = DocStatus.SENT, issueEpochDay = today, dueEpochDay = today + 14,
        )
        var generatedFor: Document? = null
        show {
            DocDetailScreen(
                AppState(
                    documents = listOf(doc),
                    lines = listOf(LineItem(1, 1, "Work", 1000, 10000)),
                    isPro = false,
                    settings = AppSettings(onboarded = true, stripeConnected = true),
                ),
                Actions(generatePaymentLink = { generatedFor = it }),
                1,
                {},
                {},
            )
        }
        rule.onNodeWithText("CREATE ONLINE PAYMENT LINK").performScrollTo().performClick()
        assertEquals(doc, generatedFor)
    }

    @Test fun proConnectedCreatesLinkShowsActiveCardAndDismissesAlert() {
        val doc = Document(
            id = 1, kind = DocKind.INVOICE, number = "INV-2",
            status = DocStatus.SENT, issueEpochDay = today, dueEpochDay = today + 14,
            paymentSyncAlert = "Currency mismatch on online payment (EUR vs USD)",
        )
        var generatedFor: Document? = null
        var dismissedFor: Document? = null
        show {
            DocDetailScreen(
                AppState(
                    documents = listOf(doc),
                    lines = listOf(LineItem(1, 1, "Work", 1000, 10000)),
                    isPro = true,
                    settings = AppSettings(onboarded = true, stripeConnected = true),
                ),
                Actions(
                    generatePaymentLink = { generatedFor = it },
                    dismissPaymentAlert = { dismissedFor = it },
                ),
                1,
                {},
                {},
            )
        }
        rule.onNodeWithText("DISMISS").performScrollTo().performClick()
        assertEquals(doc, dismissedFor)

        rule.onNodeWithText("CREATE ONLINE PAYMENT LINK").performScrollTo().performClick()
        assertEquals(doc, generatedFor)
    }

    @Test fun activeLinkCardTriggersSyncNow() {
        val doc = Document(
            id = 1, kind = DocKind.INVOICE, number = "INV-3",
            status = DocStatus.SENT, issueEpochDay = today, dueEpochDay = today + 14,
            paymentUrl = "https://checkout.stripe.com/c/pay/cs_active",
            paymentLinkState = PaymentLinkState.ACTIVE,
            paymentLinkAmountCents = 10000,
            paymentLinkCurrency = "USD",
        )
        var synced = false
        show {
            DocDetailScreen(
                AppState(
                    documents = listOf(doc),
                    lines = listOf(LineItem(1, 1, "Work", 1000, 10000)),
                    isPro = true,
                    settings = AppSettings(onboarded = true, stripeConnected = true),
                ),
                Actions(syncPaymentsNow = { synced = true }),
                1,
                {},
                {},
            )
        }
        rule.onNodeWithText("ONLINE PAYMENT LINK ACTIVE").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("CHECK PAID").performScrollTo().performClick()
        assertTrue(synced)
    }

    @Test fun settingsRejectsNonHttpsRelayUrl() {
        var saved: AppSettings? = null
        show {
            SettingsScreen(
                AppState(isPro = true, settings = AppSettings(onboarded = true)),
                Actions(saveSettings = { saved = it }),
                {},
                {},
            )
        }
        rule.onNodeWithContentDescription("Relay server (HTTPS, debug only)").performScrollTo()
            .performTextClearance()
        rule.onNodeWithContentDescription("Relay server (HTTPS, debug only)")
            .performTextInput("http://insecure.example.com")
        rule.onNodeWithText("SAVE URL").performScrollTo().performClick()
        assertNull(saved)
        rule.onNodeWithText("Relay URL must be a valid HTTPS URL.").assertIsDisplayed()
    }
}
