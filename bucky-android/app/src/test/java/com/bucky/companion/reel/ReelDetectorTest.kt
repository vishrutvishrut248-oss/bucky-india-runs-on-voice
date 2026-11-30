package com.bucky.companion.reel

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelDetectorTest {
    private fun n(id: String? = null, text: String? = null, desc: String? = null, top: Int = 400, cls: String = "android.widget.TextView", selected: Boolean = false) =
        ScreenNode(id?.let { "com.instagram.android:id/$it" }, text, desc, cls, 0, top, 1080, top + 60, selected)

    private fun reel(handle: String = "@cat_vibes", caption: String = "He did it again #cat", extra: List<ScreenNode> = emptyList()) = ScreenTree("com.instagram.android", 1080, 2340, listOf(
        n("clips_viewer_view_pager", cls = "androidx.viewpager2.widget.ViewPager2", top = 0),
        n("clips_author_username", handle, top = 1800), n("clips_caption_component", caption, top = 1900), n("clips_audio_attribution", "Original audio · cat_vibes", top = 2000),
        n("like_button", desc = "Like", top = 1200), n("comment_button", desc = "Comment", top = 1350), n("direct_share_button", desc = "Share", top = 1500),
        n(text = "Follow", top = 1800), n(text = "1.2M", top = 1260), n(text = "8,412", top = 1410), n(text = "me at 3am", top = 900), n(text = "Reels", top = 120),
    ) + extra)

    @Test fun `a reel is recognised and read`() {
        val r = ReelDetector.read(reel())!!
        assertEquals("cat_vibes", r.handle)
        assertEquals("He did it again #cat", r.caption)
        assertEquals("Original audio · cat_vibes", r.audio)
        assertEquals(listOf("me at 3am"), r.texts)                                          // the chrome (Follow, Reels, counts) is not "words on the screen"
    }

    @Test fun `it is the same reel until the person swipes`() {
        val a = ReelDetector.read(reel())!!
        assertEquals(a.signature, ReelDetector.read(reel(extra = listOf(n(text = "a new comment appeared", top = 700))))!!.signature)
        assertNotEquals(a.signature, ReelDetector.read(reel("@other", "Different caption"))!!.signature)
    }

    @Test fun `only Instagram, and only a reel`() {
        assertNull(ReelDetector.read(reel().copy(packageName = "com.whatsapp")))
        assertNull(ReelDetector.read(ScreenTree("com.instagram.android", 1080, 2340, emptyList())))
        val inbox = ScreenTree("com.instagram.android", 1080, 2340, listOf(n("row_inbox_username", "rahul", top = 300), n("row_inbox_container", "hey are you coming", top = 360), n(text = "Messages", top = 120)))
        assertNull("a list of messages is not a reel, and must not be read", ReelDetector.read(inbox))
        val feed = ScreenTree("com.instagram.android", 1080, 2340, listOf(n("feed_item", text = "a post", top = 400), n("like_button", desc = "Like", top = 900)))
        assertNull(ReelDetector.read(feed))
    }

    @Test fun `without the ids, the buttons and the selected reels tab are enough`() {
        val tree = ScreenTree("com.instagram.android", 1080, 2340, listOf(
            n(desc = "Reels", selected = true, top = 2200), n(desc = "Like", top = 1200), n(desc = "Comment", top = 1350), n(desc = "Share", top = 1500),
            n(text = "tea_and_toast", top = 1800), n(text = "Morning chai first, everything else later #chai", top = 1900),
        ))
        val r = ReelDetector.read(tree)!!
        assertEquals("tea_and_toast", r.handle)                                             // the first thing that looks like a username
        assertTrue(r.texts.any { it.startsWith("Morning chai") })
    }

    @Test fun `a reel with no words is still a reel, with a signature that says so`() {
        val bare = ScreenTree("com.instagram.android", 1080, 2340, listOf(n("clips_viewer_view_pager", top = 0)))
        assertEquals("viewer-without-words", ReelDetector.read(bare)!!.signature)
    }

    @Test fun `the dump has what is needed to fix the ids, and cuts long text`() {
        val tree = reel(caption = "x".repeat(500))
        val o = JSONObject(ReelDetector.dump(tree))
        assertEquals("com.instagram.android", o.getString("package"))
        assertEquals(tree.nodes.size, o.getJSONArray("nodes").length())
        val ids = (0 until o.getJSONArray("nodes").length()).map { o.getJSONArray("nodes").getJSONObject(it).optString("id") }
        assertTrue("clips_viewer_view_pager" in ids && "like_button" in ids)
        assertTrue(o.getJSONArray("nodes").getJSONObject(2).getString("text").length <= 60)
        assertNotNull(ReelDetector.dump(tree))
    }
}
