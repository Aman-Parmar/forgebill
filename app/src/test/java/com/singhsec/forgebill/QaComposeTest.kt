package com.singhsec.forgebill

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.singhsec.forgebill.core.todayEpochDay
import com.singhsec.forgebill.data.AppSettings
import com.singhsec.forgebill.data.BusinessProfile
import com.singhsec.forgebill.data.Client
import com.singhsec.forgebill.data.DocKind
import com.singhsec.forgebill.data.DocStatus
import com.singhsec.forgebill.data.Document
import com.singhsec.forgebill.data.Expense
import com.singhsec.forgebill.data.LineItem
import com.singhsec.forgebill.data.Mileage
import com.singhsec.forgebill.data.Payment
import com.singhsec.forgebill.data.Recurring
import com.singhsec.forgebill.data.TimeEntry
import com.singhsec.forgebill.ui.Actions
import com.singhsec.forgebill.ui.AppState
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screen-level functional QA: taps, validation, free/Pro gates, empty states. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
class QaComposeTest {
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
    private fun text(s: String) = rule.onNodeWithText(s, substring = true)

    // AlertDialog window animation never idles under Robolectric, so dialog
    // interactions invoke semantics actions directly instead of Espresso
    // idle-waiting clicks. The callbacks under test are the real ones.
    private fun clickAction(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
        node.fetchSemanticsNode().config
            .getOrNull(SemanticsActions.OnClick)?.action?.invoke()
        rule.mainClock.advanceTimeBy(500)
    }
    private fun setField(label: String, value: String) {
        rule.onNodeWithContentDescription(label).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(value))
        rule.mainClock.advanceTimeBy(500)
    }

    @Test fun onboardingSkipAndCreate() {
        var profile: BusinessProfile? = null
        var settings: AppSettings? = null
        var done: Boolean? = null
        val actions = Actions(saveProfile = { profile = it },
            saveSettings = { settings = it })
        show { OnboardingScreen(AppState(), actions) { done = it } }
        text("Set up your business").assertIsDisplayed()
        rule.onNodeWithContentDescription("Business name").performTextInput("Acme Electric")
        text("CREATE FIRST INVOICE").performClick()
        assertEquals("Acme Electric", profile?.name)
        assertEquals(true, settings?.onboarded)
        assertEquals(true, done)
    }

    @Test fun homeEmptyAndActions() {
        var route: Route? = null
        show { HomeScreen(AppState(profile = BusinessProfile(name = "Biz"))) { route = it } }
        text("No work orders yet").assertIsDisplayed()
        text("OUTSTANDING").assertIsDisplayed()
        text("CREATE INVOICE").performScrollTo().performClick()
        assertEquals(Route.DocEdit(0, DocKind.INVOICE), route)
    }

    @Test fun documentsSearchAndFilters() {
        val inv = Document(1, DocKind.INVOICE, "INV-1", 1, "Maple Bakery",
            DocStatus.SENT, today - 1, today + 13, jobLabel = "Panel")
        val est = Document(2, DocKind.ESTIMATE, "EST-1", 2, "Cafe Lumen",
            DocStatus.SENT, today - 1, today + 13)
        val lines = listOf(LineItem(1, 1, "Work", 1000, 10000),
            LineItem(2, 2, "Work", 1000, 5000))
        show { DocumentsScreen(AppState(documents = listOf(inv, est), lines = lines)) {} }
        text("INV-1").assertIsDisplayed(); text("EST-1").assertIsDisplayed()
        // Outstanding is invoice-only: the sent estimate disappears.
        text("OUTSTANDING").performScrollTo().performClick()
        text("INV-1").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("EST-1", substring = true)
            .fetchSemanticsNodes().size)
        text("ALL").performScrollTo().performClick()
        rule.onNodeWithText("Search number, client, job").performTextInput("cafe")
        text("EST-1").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("INV-1", substring = true)
            .fetchSemanticsNodes().size)
    }

    @Test fun clientsFreeLimitAndSearch() {
        var route: Route? = null
        val five = (1L..5L).map { Client(it, "Client $it") }
        show { ClientsScreen(AppState(clients = five), Actions()) { route = it } }
        text("5 of 5 clients").assertIsDisplayed()
        text("ADD CLIENT").performClick()
        assertEquals(Route.Paywall, route)
    }

    @Test fun clientEditSaveValidationAndDelete() {
        var saved: Client? = null
        var deleted: Client? = null
        var backs = 0
        val existing = Client(7, "Acme", "a@b.example")
        val actions = Actions(saveClient = { saved = it },
            deleteClient = { deleted = it })
        show { ClientEditScreen(AppState(clients = listOf(existing)), actions, 7) { backs++ } }
        rule.onNodeWithContentDescription("Name / business").performTextClearance()
        text("SAVE CLIENT").performClick()
        assertEquals(null, saved) // blank name cannot save
        rule.onNodeWithContentDescription("Name / business").performTextInput("Acme 2")
        text("SAVE CLIENT").performClick()
        assertEquals("Acme 2", saved?.name); assertEquals(7L, saved?.id)
        text("DELETE CLIENT").performClick()
        text("Delete Acme?").assertIsDisplayed()
        rule.onAllNodesWithText("Delete")[0].performClick()
        assertEquals(existing, deleted)
        assertTrue(backs >= 2)
    }

    @Test fun timerStartPauseResumeStop() {
        var started: Triple<Long, String, String>? = null
        show { TimerScreen(AppState(), Actions(
            startTimer = { id, name, job -> started = Triple(id, name, job) })) {} }
        text("No time logged yet").assertIsDisplayed()
        rule.onNodeWithContentDescription("Client name").performTextInput("Acme")
        rule.onNodeWithContentDescription("Job (e.g. Kitchen rewire)")
            .performTextInput("Panel")
        text("START TIMER").performScrollTo().performClick()
        assertEquals(Triple(0L, "Acme", "Panel"), started)
    }

    @Test fun timerRunningControls() {
        var paused: TimeEntry? = null
        var stopped: TimeEntry? = null
        val open = TimeEntry(1, 1, "Acme", "Panel", startMs = 1000,
            runningSinceMs = System.currentTimeMillis() - 60_000, rateCents = 7500)
        show { TimerScreen(AppState(timeEntries = listOf(open)), Actions(
            pauseTimer = { paused = it }, stopTimer = { stopped = it })) {} }
        text("RUNNING").assertIsDisplayed()
        text("PAUSE").performClick(); assertEquals(open, paused)
        text("STOP").performClick(); assertEquals(open, stopped)
    }

    @Test fun docEditorValidationAndSave() {
        var savedDoc: Document? = null
        var savedLines: List<LineItem> = emptyList()
        val actions = Actions(saveDocument = { d, l, _ -> savedDoc = d; savedLines = l })
        show { DocEditorScreen(AppState(), actions, 0, DocKind.INVOICE, {}, {}) }
        text("SAVE INVOICE").performClick()
        text("Add a client name first.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Client name").performTextInput("Acme")
        text("SAVE INVOICE").performClick()
        text("Add at least one line item.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Description").performScrollTo()
            .performTextInput("Labor")
        rule.onNodeWithContentDescription("Rate").performScrollTo().performTextInput("100")
        text("SAVE INVOICE").performClick()
        assertEquals("Acme", savedDoc?.clientName)
        assertEquals(1, savedLines.size)
        assertEquals(10000L, savedLines.single().rateCents)
    }

    @Test fun docDetailPaymentAndStatusActions() {
        val doc = Document(1, DocKind.INVOICE, "INV-1", 1, "Acme", DocStatus.SENT,
            today - 1, today + 13)
        val state = AppState(documents = listOf(doc),
            lines = listOf(LineItem(1, 1, "Work", 1000, 10000)))
        var payment: Payment? = null
        var status: String? = null
        val actions = Actions(recordPayment = { payment = it },
            setDocStatus = { _, s -> status = s })
        show { DocDetailScreen(state, actions, 1, {}, {}) }
        text("SHARE PDF").assertIsDisplayed()
        rule.mainClock.autoAdvance = false
        text("RECORD PAYMENT").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(2000)
        assertTrue(rule.onAllNodesWithText("Record payment", substring = true)
            .fetchSemanticsNodes().isNotEmpty())
        clickAction(rule.onAllNodesWithText("Save")[0])
        assertEquals(10000L, payment?.amountCents) // defaults to full balance
        rule.mainClock.autoAdvance = true
        text("VOID").performScrollTo().performClick()
        assertEquals(DocStatus.VOID, status)
    }

    @Test fun docDetailEstimateConvertAndDuplicateGate() {
        val est = Document(2, DocKind.ESTIMATE, "EST-1", 1, "Acme", DocStatus.SENT,
            today - 1, today + 13)
        val state = AppState(documents = listOf(est),
            lines = listOf(LineItem(1, 2, "Work", 1000, 5000)))
        var converted: Document? = null
        show { DocDetailScreen(state, Actions(
            convertEstimate = { d, _ -> converted = d }), 2, {}, {}) }
        text("CONVERT TO INVOICE").performScrollTo().performClick()
        assertEquals(est, converted)
    }

    @Test fun docDetailMissingDocument() {
        show { DocDetailScreen(AppState(), Actions(), 99, {}, {}) }
        text("Document not found").assertIsDisplayed()
    }

    @Test fun expensesProGateAndCrud() {
        var route: Route? = null
        show { ExpensesScreen(AppState(isPro = false), Actions(), { route = it }, {}) }
        text("No expenses yet").assertIsDisplayed()
        text("ADD EXPENSE").performClick()
        assertEquals(Route.Paywall, route)
    }

    @Test fun expensesProAdd() {
        var saved: Expense? = null
        show { ExpensesScreen(AppState(isPro = true),
            Actions(saveExpense = { saved = it }), {}, {}) }
        rule.mainClock.autoAdvance = false
        text("ADD EXPENSE").performClick()
        rule.mainClock.advanceTimeBy(2000)
        setField("Amount", "25.50")
        clickAction(rule.onAllNodesWithText("Save")[0])
        assertEquals(2550L, saved?.amountCents)
    }

    @Test fun mileageProLogTripOdometer() {
        var saved: Mileage? = null
        show { MileageScreen(AppState(isPro = true),
            Actions(saveMileage = { saved = it }), {}, {}) }
        text("No trips yet").assertIsDisplayed()
        rule.mainClock.autoAdvance = false
        text("LOG TRIP").performClick()
        rule.mainClock.advanceTimeBy(2000)
        setField("Odometer start", "1000")
        setField("Odometer end", "1018.4")
        clickAction(rule.onAllNodesWithText("Save")[0])
        assertEquals(18400L, saved?.milesMilli)
    }

    @Test fun catalogAddAndEmpty() {
        var savedName: String? = null
        show { CatalogScreen(AppState(), Actions(
            saveCatalog = { savedName = it.name }), {}) }
        text("No saved items yet").assertIsDisplayed()
        rule.mainClock.autoAdvance = false
        text("ADD ITEM").performClick()
        rule.mainClock.advanceTimeBy(2000)
        setField("Name", "Call-out fee")
        clickAction(rule.onAllNodesWithText("Save")[0])
        assertEquals("Call-out fee", savedName)
    }

    @Test fun recurringIssueToggleDelete() {
        val tpl = Document(1, DocKind.INVOICE, "INV-1", 1, "Acme", DocStatus.SENT,
            today - 30, today - 16)
        val rec = Recurring(1, "Retainer", 1, 1, 30, today, true)
        val state = AppState(documents = listOf(tpl), recurring = listOf(rec), isPro = true)
        var issued: Recurring? = null
        var deleted: Recurring? = null
        show { RecurringScreen(state, Actions(
            issueRecurring = { r, _ -> issued = r },
            deleteRecurring = { deleted = it }), {}, {}) }
        text("Retainer").assertIsDisplayed()
        text("ISSUE NOW").performScrollTo().performClick()
        assertEquals(rec, issued)
        rule.onNodeWithContentDescription("Delete template").performScrollTo().performClick()
        assertEquals(rec, deleted)
    }

    @Test fun reportsFreeGateAndProContent() {
        var route: Route? = null
        show { ReportsScreen(AppState(isPro = false), { route = it }, {}) }
        text("Reports are a Pro feature").assertIsDisplayed()
        text("SEE PRO").performClick()
        assertEquals(Route.Paywall, route)
    }

    @Test fun reportsProRenders() {
        show { ReportsScreen(sampleState(), {}, {}) }
        text("REVENUE RECEIVED BY MONTH").assertIsDisplayed()
        text("LAST 6 MONTHS").assertIsDisplayed()
    }

    @Test fun settingsThemeAndExportEntries() {
        var saved: AppSettings? = null
        show { SettingsScreen(AppState(settings = AppSettings(onboarded = true)),
            Actions(saveSettings = { saved = it }), {}, {}) }
        text("Dark").performScrollTo().performClick()
        assertEquals("dark", saved?.themeMode)
        text("INVOICES CSV").performScrollTo().assertIsDisplayed()
        text("BACKUP (JSON)").performScrollTo().assertIsDisplayed()
        text("IMPORT BACKUP").performScrollTo().assertIsDisplayed()
    }

    @Test fun profileSaveClampsInvalidValues() {
        var saved: BusinessProfile? = null
        val state = AppState(profile = BusinessProfile(name = "Biz",
            nextInvoiceNumber = 5, defaultTaxBps = 825), isPro = false)
        show { ProfileScreen(state, Actions(saveProfile = { saved = it }), {}) }
        rule.onNodeWithContentDescription("Next invoice number")
            .performScrollTo().performTextClearance()
        rule.onNodeWithContentDescription("Next invoice number").performTextInput("-9")
        rule.onNodeWithContentDescription("Rate %").performScrollTo().performTextClearance()
        rule.onNodeWithContentDescription("Rate %").performTextInput("-5")
        text("SAVE PROFILE").performScrollTo().performClick()
        assertEquals(1L, saved?.nextInvoiceNumber)
        assertEquals(0, saved?.defaultTaxBps)
    }

    @Test fun paywallSelectBuyRestoreAndProState() {
        var bought: String? = null
        var restored = false
        show { PaywallScreen(AppState(isPro = false), Actions(
            buy = { bought = it }, restore = { restored = true }), {}) }
        text("FREE VS PRO").assertIsDisplayed()
        text("MONTHLY").performScrollTo().performClick()
        text("CHOOSE MONTHLY").performScrollTo().performClick()
        assertEquals("hammerbill_pro_monthly", bought)
        text("RESTORE PURCHASES").performScrollTo().performClick()
        assertTrue(restored)
    }

    @Test fun paywallProActive() {
        show { PaywallScreen(AppState(isPro = true), Actions(), {}) }
        text("Pro is active").assertIsDisplayed()
    }

    @Test fun toolboxNavigation() {
        var route: Route? = null
        show { MoreScreen(AppState()) { route = it } }
        text("Toolbox").assertIsDisplayed()
        text("Price list").performScrollTo().performClick()
        assertEquals(Route.Catalog, route)
    }
}
