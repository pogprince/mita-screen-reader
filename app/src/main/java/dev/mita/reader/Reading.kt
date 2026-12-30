package dev.mita.reader

import java.text.BreakIterator
import java.util.Locale

internal const val DEFAULT_SPEED = 1f
internal val speeds = listOf(DEFAULT_SPEED, 1.25f, 1.5f, 2f)
internal fun Float.label() = toString().removeSuffix(".0") + "×"

internal data class PlayerState(val index: Int, val total: Int, val playing: Boolean, val speed: Float)

// Paragraph indices are local to the session. Never serialize the document.
internal class Reading(text: String, speed: Float) {
    val paragraphs = text.split(Regex("""\n[ \t]*\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
    init { require(paragraphs.isNotEmpty()) }

    var state = PlayerState(0, paragraphs.size, true, speed.takeIf { it in speeds } ?: DEFAULT_SPEED)
        private set
    var offset = 0
        private set
    var generation = 0
        private set

    fun change(playing: Boolean = state.playing, target: Int? = null, speed: Float = state.speed) {
        // Playback callbacks stay valid across rate-only changes.
        if (target != null || playing != state.playing) generation++
        if (target != null) offset = 0
        state = state.copy(index = (target ?: state.index).coerceIn(paragraphs.indices),
            playing = playing, speed = speed.takeIf { it in speeds } ?: state.speed)
    }

    fun entered(token: Int, paragraph: Int, start: Int) {
        if (generation != token || !state.playing || paragraph !in paragraphs.indices) return
        state = state.copy(index = paragraph)
        offset = start
    }

    fun resumeOffset(): Int {
        if (offset == 0) return 0
        val sentence = BreakIterator.getSentenceInstance(Locale.ENGLISH)
        val paragraph = paragraphs[state.index]
        sentence.setText(paragraph)
        val boundary = sentence.preceding((offset + 1).coerceAtMost(paragraph.length))
        return if (boundary < 0 || offset - boundary > 1200) offset else boundary
    }
}
