package com.singhsec.forgebill.wear

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Watch logic QA. Pairing/Data Layer delivery itself is device-only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w192dp-h240dp-xhdpi")
class QaWearTest {
    @get:Rule val rule = createComposeRule()

    @Test fun wearStateRoundTripAndNewlineSafety() {
        val ctx = RuntimeEnvironment.getApplication()
        WearState.save(ctx, WearState.Snapshot(
            outstandingText = "$1,234.00",
            clients = listOf(1L to "Acme\nInjected", 2L to "Beta|Pipe Co"),
            todayJobs = listOf("INV-1 · Acme\nINV-2 · Fake"),
            isPro = true, timerRunning = true, timerElapsedSec = 3661,
            timerLabel = "Acme · Panel", timerUpdatedMs = 12345))
        val s = WearState.load(ctx)
        assertEquals("$1,234.00", s.outstandingText)
        assertEquals(2, s.clients.size)
        assertEquals("Acme Injected", s.clients[0].second)
        assertEquals("Beta|Pipe Co", s.clients[1].second)
        assertEquals(1, s.todayJobs.size)
        assertTrue(s.isPro); assertTrue(s.timerRunning)
        assertEquals(3661L, s.timerElapsedSec)
        WearState.saveLocalTimer(ctx, false, 0, "")
        val cleared = WearState.load(ctx)
        assertFalse(cleared.timerRunning)
        assertEquals(0L, cleared.timerElapsedSec)
        assertEquals("$1,234.00", cleared.outstandingText) // rest preserved
    }

    @Test fun wearFormatDuration() {
        assertEquals("00:00", formatDuration(0))
        assertEquals("00:00", formatDuration(-10))
        assertEquals("01:05", formatDuration(65))
        assertEquals("26:00:00", formatDuration(26 * 3600))
    }

    @Test fun wearProStartFlow() {
        rule.setContent {
            WearApp(initial = WearState.Snapshot(outstandingText = "$10",
                clients = listOf(1L to "Acme"), isPro = true))
        }
        rule.onNodeWithText("OUTSTANDING").assertIsDisplayed()
        rule.onNodeWithText("START TIMER").performScrollTo().performClick()
        rule.onNodeWithText("Start timer for").assertIsDisplayed()
        rule.onNodeWithText("Acme").performScrollTo().assertIsDisplayed()
    }

    @Test fun wearRunningTimerControls() {
        rule.setContent {
            WearApp(initial = WearState.Snapshot(outstandingText = "$10",
                isPro = false, timerRunning = true, timerElapsedSec = 600,
                timerLabel = "Acme · Panel",
                timerUpdatedMs = System.currentTimeMillis()))
        }
        // Open timer stays controllable even when Pro has lapsed.
        rule.onNodeWithText("ON THE CLOCK", substring = true).assertIsDisplayed()
        rule.onNodeWithText("PAUSE").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("STOP & SAVE").performScrollTo().assertIsDisplayed()
    }

    @Test fun wearPausedTimerResume() {
        rule.setContent {
            WearApp(initial = WearState.Snapshot(isPro = true,
                timerRunning = false, timerElapsedSec = 600, timerLabel = "Acme"))
        }
        rule.onNodeWithText("PAUSED", substring = true).assertIsDisplayed()
        rule.onNodeWithText("RESUME").performScrollTo().assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("START TIMER")
            .fetchSemanticsNodes().size)
    }
}
