package com.bucky.companion.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.Modifier
import com.bucky.companion.net.CircleView
import com.bucky.companion.net.Member
import com.bucky.companion.net.Person
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CircleRequestUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun findByBuckyIdSendRequestAndAcceptAnIncomingRequest() {
        var added = ""
        var accepted: Pair<Long, String>? = null
        val incoming = Member(Person("u_7", "rahul_7", "Rahul"), 42, 0.0)
        compose.setContent {
            BuckyTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CircleContent(
                        CircleUi(circle = CircleView.Empty.copy(incoming = listOf(incoming)), myHandle = "asha"),
                        CircleActions(onAdd = { added = it }, onRespond = { id, action -> accepted = id to action }),
                    )
                }
            }
        }

        compose.onNodeWithText("Their Bucky ID").performTextInput("@Rahul_7")
        compose.onNodeWithText("Send friend request").assertIsEnabled().performClick()
        compose.onNodeWithText("Accept").performClick()

        compose.runOnIdle {
            assertEquals("rahul_7", added)
            assertEquals(42L to "accept", accepted)
        }
    }
}
