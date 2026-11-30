package com.bucky.companion.talk

import com.bucky.companion.voice.Phase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Who said a line of the conversation on the home screen. */
enum class Who { You, Friend }

/** [Looked]: the friend looked something up for this answer, and the line says where (the sources are shown under it). [Quiet]: nothing was said, and the line says why (for example "the Reel is sensitive"). */
enum class LineKind { Say, Looked, Quiet }

data class TalkLine(val id: Long, val turn: Int, val who: Who, val text: String, val sources: List<String> = emptyList(), val kind: LineKind = LineKind.Say, val tookMs: Int? = null)

/** What the phone could do with the sound of a Reel: why the friend knows (or does not know) what was said in it. */
enum class Sound { Off, NeedsPermission, Waiting, Hearing, Speech, Music, Silent, Blocked }

data class ReelCard(val handle: String, val caption: String, val sound: Sound, val heard: String = "")

/** Where the time of one turn went (server/agent/timeline.py), in milliseconds: the pause, the wait for the words, the brain, the voice, and the sum up to the first sound. */
data class Latency(val turn: Int, val endpoint: Int, val hearing: Int, val brain: Int, val voice: Int, val total: Int, val engine: String = "", val speculated: Boolean = false, val looked: Boolean = false)

data class TalkState(
    val phase: Phase = Phase.Idle,
    val lines: List<TalkLine> = emptyList(),
    val reel: ReelCard? = null,
    val recent: List<Latency> = emptyList(),
    val searching: Boolean = false,
    val heardLast: String = "",
)

/**
 * What the home screen shows of the conversation: the phase (listening, thinking, speaking), the lines said by the person and by the friend (the friend's sentences are added to its line as they
 * arrive, so the screen reads along with the voice), what was looked up and where from, the Reel being watched, and how fast the last answers were. The service writes, the screen reads.
 */
class Talk(private val maxLines: Int = 40, private val maxLatencies: Int = 12) {
    private val _state = MutableStateFlow(TalkState())
    val state: StateFlow<TalkState> get() = _state
    private var nextId = 1L

    fun phase(p: Phase) = _state.update { it.copy(phase = p, searching = if (p == Phase.Thinking) it.searching else false) }

    fun searching(on: Boolean) = _state.update { it.copy(searching = on) }

    /** What the person said, as the server's ears wrote it down. */
    fun heard(turn: Int, text: String) = _state.update { s -> s.copy(lines = (s.lines + TalkLine(nextId++, turn, Who.You, text.trim())).takeLast(maxLines), heardLast = text.trim()) }

    /** One sentence of the friend's answer: joined to the friend's line of this turn, or the start of a new one. */
    fun said(turn: Int, sentence: String) = _state.update { s ->
        val last = s.lines.lastOrNull()
        val lines = if (last != null && last.who == Who.Friend && last.turn == turn) s.lines.dropLast(1) + last.copy(text = (last.text + " " + sentence.trim()).trim())
        else (s.lines + TalkLine(nextId++, turn, Who.Friend, sentence.trim())).takeLast(maxLines)
        s.copy(lines = lines)
    }

    /** The answer of this turn came from what the friend looked up, in these places. */
    fun looked(turn: Int, sources: List<String>) = _state.update { s -> s.copy(lines = s.lines.map { if (it.who == Who.Friend && it.turn == turn) it.copy(kind = LineKind.Looked, sources = sources.distinct().take(6)) else it }) }

    /** The friend had nothing to say about this, and why. */
    fun quiet(turn: Int, why: String) = _state.update { s -> s.copy(lines = (s.lines + TalkLine(nextId++, turn, Who.Friend, why, kind = LineKind.Quiet)).takeLast(maxLines)) }

    fun latency(l: Latency) = _state.update { s ->
        s.copy(recent = (s.recent + l).takeLast(maxLatencies), lines = s.lines.map { if (it.who == Who.Friend && it.turn == l.turn) it.copy(tookMs = l.total) else it })
    }

    fun reel(card: ReelCard?) = _state.update { it.copy(reel = card) }

    fun clear() = _state.update { TalkState(recent = it.recent) }
}
