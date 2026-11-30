package com.bucky.companion.core

/** Time as a thing that can be replaced: the emergency rules, the wake word and the Reel gate all depend on how long ago something happened, and are tested by moving this by hand. */
fun interface Clock {
    fun nowMs(): Long

    companion object {
        val System = Clock { java.lang.System.currentTimeMillis() }
    }
}

class ManualClock(var now: Long = 1_800_000_000_000L) : Clock {
    override fun nowMs() = now
    fun advance(ms: Long) { now += ms }
}
