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

    @Test fun home() {
        composeRule.setContent { WearHome() }
        composeRule.onRoot().captureRoboImage()
    }
}
