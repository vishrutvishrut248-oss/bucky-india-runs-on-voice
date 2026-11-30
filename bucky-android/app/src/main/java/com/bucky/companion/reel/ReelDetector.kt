package com.bucky.companion.reel

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/** One thing on the screen as the accessibility service sees it: enough to find a Reel and read who posted it, without holding on to Android's own objects. */
data class ScreenNode(
    val viewId: String?, val text: String?, val desc: String?, val className: String?,
    val left: Int, val top: Int, val right: Int, val bottom: Int, val selected: Boolean = false, val clickable: Boolean = false,
) {
    val label: String get() = (text?.takeIf { it.isNotBlank() } ?: desc ?: "").trim()
    val shortId: String get() = viewId?.substringAfter(":id/")?.substringAfter('/') ?: ""
}

data class ScreenTree(val packageName: String, val width: Int, val height: Int, val nodes: List<ScreenNode>)

/** What was read off a Reel: the words, and a signature that is the same while the same Reel is on screen and changes when the person swipes to the next. */
data class ReelRead(val handle: String, val caption: String, val audio: String, val texts: List<String>, val signature: String)

/**
 * Finds out whether the screen is an Instagram Reel and reads the words off it. Instagram's view ids are not documented and change from one release to the next (other apps that detect Reels
 * say so: NoReel, Scrollhalt); this file is the one place that knows them, and it does not depend on any one of them: a Reel is recognised by its own ids when they are there, and otherwise by
 * what every Reel has (Like, Comment and Share buttons next to a username, on the Reels tab). The first job on a real phone is to dump the screen (the app can: Diagnostics) and read the ids.
 * Nothing here is verified against a real Instagram.
 */
object ReelDetector {
    const val INSTAGRAM = "com.instagram.android"

    private val viewerIds = listOf("clips_viewer", "clips_video", "clips_media", "reel_viewer")
    private val authorIds = listOf("clips_author_username", "author_username", "clips_username", "username")
    private val captionIds = listOf("clips_caption", "caption_text", "caption")
    private val audioIds = listOf("clips_audio", "audio_attribution", "music_attribution", "audio_name")
    private val buttonWords = listOf("like", "comment", "share", "send", "save", "more", "audio")
    private val chrome = setOf("like", "comment", "share", "send", "save", "more", "follow", "following", "reels", "home", "search", "messages", "profile", "create", "reel", "instagram", "mute", "unmute",
        "pause", "play", "remix", "gift", "options", "back", "camera", "turn off", "see translation", "more options", "liked", "unlike", "share to", "add to story")

    fun read(tree: ScreenTree): ReelRead? {
        if (tree.packageName != INSTAGRAM || tree.nodes.isEmpty()) return null
        val ids = tree.nodes.map { it.shortId.lowercase() }
        val hasViewer = ids.any { id -> viewerIds.any { id.contains(it) } }
        val buttons = tree.nodes.count { n -> n.desc?.lowercase()?.let { d -> buttonWords.any { d == it || d.startsWith("$it ") || d.startsWith("$it,") } } == true }
        val reelsTabSelected = tree.nodes.any { it.selected && (it.desc?.lowercase()?.startsWith("reels") == true || it.shortId.lowercase().contains("clips_tab")) }
        if (!hasViewer && !(reelsTabSelected && buttons >= 2)) return null

        fun byId(candidates: List<String>): String = candidates.firstNotNullOfOrNull { c -> tree.nodes.firstOrNull { it.shortId.lowercase().contains(c) && it.label.isNotBlank() }?.label }.orEmpty()
        var handle = byId(authorIds).trim().removePrefix("@")
        val caption = byId(captionIds)
        val audio = byId(audioIds)
        val seen = LinkedHashSet<String>()
        val mid = tree.nodes.filter { it.bottom > it.top && it.top >= 0 && it.top < tree.height * 0.93 && it.text?.isNotBlank() == true }
        for (n in mid) {
            val t = n.text!!.trim()
            if (t.length < 3 || t.lowercase() in chrome || t.removePrefix("@") == handle || t == caption || t == audio || t.matches(Regex("[\\d.,]+[KMkm]?"))) continue
            seen += t.take(120)
            if (seen.size >= 10) break
        }
        if (handle.isEmpty()) handle = seen.firstOrNull { it.matches(Regex("@?[A-Za-z0-9._]{3,30}")) }?.removePrefix("@").orEmpty()
        if (handle.isEmpty() && caption.isEmpty() && seen.isEmpty()) return ReelRead("", "", "", emptyList(), "viewer-without-words")
        return ReelRead(handle, caption, audio, seen.filter { it != handle }, signature(handle, caption, seen))
    }

    private fun signature(handle: String, caption: String, texts: Collection<String>): String {
        val basis = "$handle|${caption.take(80)}|${if (caption.isEmpty()) texts.take(2).joinToString("|") else ""}"
        return MessageDigest.getInstance("SHA-256").digest(basis.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }

    /** The whole tree as JSON: what to send somebody when the detector does not recognise a Reel, so that its ids can be fixed. Text is cut to 60 characters. */
    fun dump(tree: ScreenTree): String = JSONObject().put("package", tree.packageName).put("w", tree.width).put("h", tree.height).put("nodes", JSONArray().also { a ->
        tree.nodes.forEach { n -> a.put(JSONObject().put("id", n.shortId).put("text", n.text?.take(60)).put("desc", n.desc?.take(60)).put("cls", n.className?.substringAfterLast('.')).put("b", JSONArray(listOf(n.left, n.top, n.right, n.bottom))).put("sel", n.selected)) }
    }).toString(1)
}
