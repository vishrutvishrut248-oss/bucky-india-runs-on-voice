package com.bucky.companion.ui

import androidx.compose.ui.test.junit4.createComposeRule
import com.bucky.companion.talk.LineKind
import com.bucky.companion.talk.Latency
import com.bucky.companion.talk.ReelCard
import com.bucky.companion.talk.Sound
import com.bucky.companion.talk.TalkLine
import com.bucky.companion.talk.TalkState
import com.bucky.companion.talk.Who
import com.bucky.companion.voice.Phase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The home screen in every state it can be in, drawn by the real composables from fake values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FriendShotsTest {
    @get:Rule val compose = createComposeRule()

    private val news = listOf(
        TalkLine(1, 1, Who.You, "aaj india mein kya hua"),
        TalkLine(2, 1, Who.Friend, "Abhi ki badi khabrein ye hain. Pehli khabar, The Hindu ke mutabiq: Union Cabinet clears delimitation bill. Doosri khabar, Live Law ke mutabiq: Supreme Court orders lamp lighting at Deepathoon tomorrow. Teesri khabar, BBC ke mutabiq: Sheikh Hasina's planned return from India has Bangladesh on edge. Aur sunni hai?",
            sources = listOf("The Hindu", "Live Law", "BBC"), kind = LineKind.Looked, tookMs = 1260),
    )

    @Test fun idle() = Shots.take(compose, "friend_idle") { FriendContent(FriendUi(wakeOn = true), FriendActions(), orbAt = 0.25f) }

    @Test fun listening() = Shots.take(compose, "friend_listening") {
        FriendContent(FriendUi(wakeOn = true, talk = TalkState(phase = Phase.Listening)), FriendActions(), orbAt = 0.3f)
    }

    @Test fun thinkingAndLookingItUp() = Shots.take(compose, "friend_looking_up") {
        FriendContent(FriendUi(wakeOn = true, talk = TalkState(phase = Phase.Thinking, searching = true, lines = news.take(1))), FriendActions(), orbAt = 0.2f)
    }

    @Test fun speakingTheNews() = Shots.take(compose, "friend_news") {
        FriendContent(FriendUi(wakeOn = true, talk = TalkState(phase = Phase.Speaking, lines = news)), FriendActions(), orbAt = 0.37f)
    }

    @Test fun aFactWithItsSource() = Shots.take(compose, "friend_fact") {
        val lines = listOf(
            TalkLine(1, 1, Who.You, "Chandrayaan 3 kab launch hua tha?"),
            TalkLine(2, 1, Who.Friend, "Wikipedia ke mutabiq Chandrayaan-3 14 July 2023 ko Sriharikota se launch hua tha.", listOf("Wikipedia"), LineKind.Looked, 1840),
            TalkLine(3, 2, Who.You, "aur landing?"),
            TalkLine(4, 2, Who.Friend, "Wikipedia mein landing ki date is hisse mein nahi mili, to main andaaza nahi lagaunga.", listOf("Wikipedia"), LineKind.Looked, 1710),
        )
        FriendContent(FriendUi(wakeOn = true, talk = TalkState(lines = lines)), FriendActions(), orbAt = 0.1f)
    }

    @Test fun watchingAReel() = Shots.take(compose, "friend_reel") {
        val lines = listOf(TalkLine(1, 1, Who.Friend, "Haha, 50 rupaye mein biryani? Ye to mujhe bhi try karna hai.", kind = LineKind.Say, tookMs = 1900))
        val reel = ReelCard("food_with_asha", "Easy biryani recipe", Sound.Speech, "Bhai aaj main aapko dikhaunga ki sirf 50 rupaye mein ghar par biryani kaise banti hai")
        FriendContent(FriendUi(wakeOn = true, reelsOn = true, talk = TalkState(lines = lines, reel = reel)), FriendActions(), orbAt = 0.1f)
    }

    @Test fun setupNeeded() = Shots.take(compose, "friend_setup") {
        FriendContent(FriendUi(wakeOn = false, setup = listOf(SetupItem("Microphone", false), SetupItem("Notifications", false), SetupItem("Location", true))), FriendActions(), orbAt = 0.1f)
    }
}
