package com.bucky.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.bucky.companion.emergency.EmergencyState
import com.bucky.companion.emergency.Line
import com.bucky.companion.emergency.Trigger
import com.bucky.companion.net.AlertView
import com.bucky.companion.net.CircleView
import com.bucky.companion.net.Fix
import com.bucky.companion.net.Member
import com.bucky.companion.net.Person
import com.bucky.companion.net.Place
import com.bucky.companion.net.Recipient
import com.bucky.companion.talk.Latency
import com.bucky.companion.talk.Sound
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The other screens of the app, each in the states a person will meet, drawn by the real composables from fake values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensShotTest {
    @get:Rule val compose = createComposeRule()

    private val asha = Person("u_1", "asha", "Asha")
    private val rahul = Person("u_2", "rahul.k", "Rahul")
    private val meera = Person("u_3", "meera_99", "Meera")
    private val circle = CircleView(
        guardians = listOf(Member(rahul, 0, 0.0), Member(meera, 0, 0.0)),
        protecting = listOf(Member(Person("u_4", "papa", "Papa"), 0, 0.0)),
        outgoing = listOf(Member(Person("u_5", "dev", "Dev"), 7, 0.0)),
        incoming = listOf(Member(Person("u_6", "tanvi", "Tanvi"), 9, 0.0)),
    )

    @Config(sdk = [34], qualifiers = "w411dp-h2000dp-xhdpi")
    @Test fun circle() = Shots.takeAll(compose, "circle") { Scroll { CircleContent(CircleUi(circle, myHandle = "asha"), CircleActions()) } }

    @Config(sdk = [34], qualifiers = "w411dp-h1100dp-xhdpi")
    @Test fun circleEmpty() = Shots.takeAll(compose, "circle_empty") { Scroll { CircleContent(CircleUi(CircleView.Empty, myHandle = "asha"), CircleActions()) } }

    @Config(sdk = [34], qualifiers = "w411dp-h3300dp-xhdpi")
    @Test fun settings() = Shots.takeAll(compose, "settings") {
        Scroll { SettingsContent(SettingsUi(story = "You hit me in 2nd standard and we still joke about it.", language = "hinglish", cloud = "hard", wakeOn = true, reelsOn = true, readerOn = true, reelSound = true, soundState = Sound.Speech,
            checks = listOf(SetupItem("Microphone", true), SetupItem("Location, for the emergency", true), SetupItem("Notifications", true), SetupItem("Alerts over the lock screen", false), SetupItem("Not put to sleep by the battery saver", false)),
            account = "Asha (@asha) on https://bucky.example.com"), SettingsActions()) }
    }

    @Config(sdk = [34], qualifiers = "w411dp-h1500dp-xhdpi")
    @Test fun log() = Shots.takeAll(compose, "log") {
        val recent = listOf(Latency(1, 288, 0, 2, 702, 992, "local:english"), Latency(2, 288, 0, 485, 484, 1257, "local:english"), Latency(3, 288, 382, 484, 568, 1722, "local:hinglish", true), Latency(4, 288, 0, 9, 910, 1207, "local:english", looked = true), Latency(5, 288, 120, 120, 640, 1168, "local:hinglish", true))
        Scroll { LogContent(LogUi(recent, "12:01:02 session: Idle -> Listening\n12:01:05 ears: heard: \"aaj india mein kya hua\" (hinglish) in 212 ms, recognised while you paused\n12:01:06 chat: rule (Read out from the news sources)", "Position 18.52040, 73.85670, accurate to about 12 m"), LogActions()) }
    }

    @Config(sdk = [34], qualifiers = "w411dp-h1100dp-xhdpi")
    @Test fun logWithNothingYet() = Shots.takeAll(compose, "log_empty") { Scroll { LogContent(LogUi(), LogActions()) } }

    @Config(sdk = [34], qualifiers = "w411dp-h900dp-xxhdpi")
    @Test fun signIn() = Shots.takeAll(compose, "signin") { Scroll { SignInContent(SignInUi("https://bucky.example.com", "Asha", "asha", "", false, true), SignInActions()) } }

    @Test fun emergencyCountdown() = Shots.take(compose, "emergency_countdown") { EmergencyContent(EmergencyState.Countdown(10_000, Trigger.Voice, "c1"), 6_500, null, EmergencyActions()) }

    @Test fun emergencyActive() = Shots.take(compose, "emergency_active") {
        EmergencyContent(EmergencyState.Active("a_1", 2, Fix(18.5204, 73.8567, 12.0, 0), 0, mapOf("Rahul" to "coming", "Meera" to "seen")), 0, Line.Told, EmergencyActions())
    }

    @Test fun emergencySending() = Shots.take(compose, "emergency_sending") {
        EmergencyContent(EmergencyState.Sending("c1", Trigger.Button, null, 2, true, false, false), 0, Line.Retrying, EmergencyActions())
    }

    private val sos = AlertView("a_9", "emergency", "active", asha, "", System.currentTimeMillis() / 1000.0 - 240, 0.0, Place(18.5204, 73.8567, 12.0, System.currentTimeMillis() - 9_000), 31,
        listOf(Recipient(rahul, "coming", 0.0), Recipient(meera, "", null)))

    @Test fun incomingEmergency() = Shots.take(compose, "incoming_emergency") { IncomingContent(sos, System.currentTimeMillis(), "", "u_3", IncomingActions()) }

    @Test fun incomingTest() = Shots.take(compose, "incoming_test") { IncomingContent(sos.copy(kind = "test", message = ""), System.currentTimeMillis(), "", "u_3", IncomingActions()) }

    @Config(sdk = [34], qualifiers = "w411dp-h100dp-xxhdpi")
    @Test fun navigation() = Shots.take(compose, "navigation") { BottomNav(Tab.Circle, {}) }
}

@androidx.compose.runtime.Composable
private fun Scroll(content: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSizeBg().padding14()) { content() }
}

private fun androidx.compose.ui.Modifier.fillMaxSizeBg() = this.then(androidx.compose.ui.Modifier.fillMaxWidth().background(Ink.Bg))
private fun androidx.compose.ui.Modifier.padding14() = this.then(androidx.compose.ui.Modifier.padding(14.dp))
