package com.singhsec.forgebill.wear

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w192dp-h192dp-xhdpi-round")
class WearScreenshotTest {
    @get:Rule val composeRule = createComposeRule()

    @Test fun watch01TimerRunning() {
        composeRule.setContent {
            WearApp(initial = WearState.Snapshot(
                outstandingText = "$2,431.08",
                clients = listOf(1L to "Maple Street Bakery", 4L to "Café Lumen"),
                todayJobs = listOf("INV-1042 · Maple Street Bakery"),
                isPro = true, timerRunning = false, timerElapsedSec = 47 * 60 + 12,
                timerLabel = "Maple Street Bakery · Panel upgrade",
            ))
        }
        composeRule.onRoot().captureRoboImage()
    }

    @Test fun watch02Start() {
        composeRule.setContent {
            WearApp(initial = WearState.Snapshot(
                outstandingText = "$2,431.08",
                clients = listOf(1L to "Maple Street Bakery"),
                todayJobs = listOf("EST-0218 · Café Lumen"),
                isPro = true,
            ))
        }
        composeRule.onRoot().captureRoboImage()
    }
}
