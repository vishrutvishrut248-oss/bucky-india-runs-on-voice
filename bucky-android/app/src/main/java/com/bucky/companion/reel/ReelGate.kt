package com.bucky.companion.reel

import com.bucky.companion.core.Clock

/**
 * When a friend watching Reels with you says something: not for every Reel you flick past, but for one you have stayed on, and not more often than a person would. The same Reel is reacted to
 * once; a new one needs a few seconds of looking first; there is a breather between two reactions and a cap per hour (every reaction costs a call to a model, and a friend who comments on
 * everything is a friend you mute). Asking ("what is this?", "react") skips the waiting.
 */
class ReelGate(
    private val clock: Clock = Clock.System,
    var dwellMs: Long = 3_500,
    var cooldownMs: Long = 9_000,
    var maxPerHour: Int = 40,
) {
    enum class Decision { Nothing, Wait, React }

    private var current: String? = null
    private var since = 0L
    private var reacted = false
    private var lastReactionAt = -1L
    private val recent = ArrayDeque<Long>()

    /** Time until a look can react: both the dwell and the inter-reaction cooldown must have elapsed. */
    fun msUntilDue(): Long {
        if (current == null || reacted) return -1
        val now = clock.nowMs()
        val dwellRemaining = (since + dwellMs - now).coerceAtLeast(0L)
        val cooldownRemaining = if (lastReactionAt < 0) 0L else (lastReactionAt + cooldownMs - now).coerceAtLeast(0L)
        return maxOf(dwellRemaining, cooldownRemaining)
    }

    fun reset() { current = null; reacted = false }

    /** Called with what the screen shows now: the Reel that is on it, or null when it is not a Reel (the person left). */
    fun look(read: ReelRead?, forced: Boolean = false): Decision {
        val now = clock.nowMs()
        if (read == null) { current = null; reacted = false; return Decision.Nothing }
        if (read.signature != current) { current = read.signature; since = now; reacted = false }
        if (reacted && !forced) return Decision.Nothing
        if (forced) return react(now)
        if (now - since < dwellMs) return Decision.Wait
        if (lastReactionAt >= 0 && now - lastReactionAt < cooldownMs) return Decision.Wait
        while (recent.isNotEmpty() && now - recent.first() > 3_600_000) recent.removeFirst()
        if (recent.size >= maxPerHour) return Decision.Nothing
        return react(now)
    }

    private fun react(now: Long): Decision {
        reacted = true
        lastReactionAt = now
        recent.addLast(now)
        return Decision.React
    }
}
