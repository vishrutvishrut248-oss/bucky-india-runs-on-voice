package com.bucky.companion.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun activeEmergencyTapOpensItWithoutStartingAnotherAlert() {
        var started = 0
        var opened = 0
        compose.setContent {
            BuckyTheme {
                FriendContent(
                    FriendUi(emergencyOn = true),
                    FriendActions(onSos = { started++ }, onOpenEmergency = { opened++ }),
                    orbAt = 0.2f,
                )
            }
        }

        compose.onNodeWithContentDescription("Emergency active. Tap to open.").performClick()
        compose.runOnIdle {
            assertEquals(1, opened)
            assertEquals(0, started)
        }
    }

    @Test fun idleEmergencyLongPressStartsAnAlert() {
        var started = 0
        compose.setContent {
            BuckyTheme {
                FriendContent(FriendUi(), FriendActions(onSos = { started++ }), orbAt = 0.2f)
            }
        }

        compose.onNodeWithContentDescription("SOS. Hold to alert your emergency circle.").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1, started) }
    }

    @Test fun customToggleExposesToggleSemanticsAndChangesState() {
        var checked by mutableStateOf(false)
        compose.setContent {
            BuckyTheme { Toggle(checked, onChange = { checked = it }, modifier = Modifier.testTag("test-toggle")) }
        }

        compose.onNodeWithTag("test-toggle").assertIsToggleable().performClick()
        compose.runOnIdle { assertTrue(checked) }
    }

    @Test fun segmentedChoiceChangesSelection() {
        var selected by mutableStateOf("Auto")
        compose.setContent {
            BuckyTheme {
                Choice(
                    options = listOf("Auto" to "Auto", "English" to "English"),
                    selected = selected,
                    onSelect = { selected = it },
                )
            }
        }

        compose.onNodeWithText("English").performClick()
        compose.runOnIdle { assertEquals("English", selected) }
    }
}
