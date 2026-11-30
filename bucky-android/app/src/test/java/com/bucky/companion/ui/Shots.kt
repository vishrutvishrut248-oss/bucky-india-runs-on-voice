package com.bucky.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File

/** Where the pictures of the screens go (docs/ui, set by the build) and how they are taken: a 411 x 891 dp phone, the way the real screens are drawn, not a mock-up. */
object Shots {
    val dir: File get() = File(System.getProperty("bucky.shots", "build/shots")).also { it.mkdirs() }

    fun take(rule: ComposeContentTestRule, name: String, content: @Composable () -> Unit) {
        rule.setContent { BuckyTheme { Box(Modifier.fillMaxSize()) { content() } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png").path)
    }

    /** A long screen: the window is made tall enough for all of it, and only the screen itself (what is tagged "shot") is saved, so that there is no empty space below it. */
    fun takeAll(rule: ComposeContentTestRule, name: String, content: @Composable () -> Unit) {
        rule.setContent { BuckyTheme { Box(Modifier.fillMaxSize().background(Ink.Bg)) { Box(Modifier.testTag("shot")) { content() } } } }
        rule.waitForIdle()
        rule.onNodeWithTag("shot").captureRoboImage(File(dir, "$name.png").path)
    }
}
