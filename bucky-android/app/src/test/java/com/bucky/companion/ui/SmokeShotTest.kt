package com.bucky.companion.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The toolchain: a real Compose screen drawn by Android's own graphics code on the JVM, saved as a picture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SmokeShotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theme() {
        compose.setContent { BuckyTheme { Section("Hello") { Note("The screens of the real app are drawn here.") } } }
        compose.onRoot().captureRoboImage("${System.getProperty("bucky.shots", "build")}/smoke.png")
    }
}
