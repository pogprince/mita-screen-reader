package dev.mita.reader

// Player state and preferences use multiples of MITA's normal listening pace.
// Convert once when preparing a phrase for the Android speech engine.
private const val BASE_SPEECH_RATE = 1.25f

internal class SpeechQueue(private val reading: Reading) {
    internal class Part(val id: String, val token: Int, val paragraph: Int,
                        val start: Int, val text: String, val engineRate: Float)

    private var paragraph = 0
    private var cursor = 0
    private var sequence = 0
    private var started: String? = null
    private var completedOnce = false
    private var reportsWords = false
    private val pending = ArrayDeque<Part>()
    val finished get() = paragraph == reading.paragraphs.size && pending.isEmpty()

    fun clear() = pending.clear()

    // Only a transport command (seek, pause or resume) may reposition speech.
    fun reset() {
        clear()
        paragraph = reading.state.index
        cursor = if (reading.state.playing) reading.resumeOffset() else 0
    }

    fun contains(id: String) = pending.any { it.id == id }

    fun mark(id: String, offset: Int): Boolean {
        val part = pending.firstOrNull() ?: return false
        if (id != part.id || part.token != reading.generation) return false
        started = id
        if (offset > 0) reportsWords = true
        reading.entered(part.token, part.paragraph, part.start + offset.coerceIn(0, part.text.lastIndex))
        return true
    }

    // Queue at most one successor. Learn whether this engine reports word
    // positions during the first phrase. If not, prepare on subsequent starts
    // instead of leaving the engine idle between every pair of utterances.
    fun canPrefetch(): Boolean {
        val part = pending.singleOrNull() ?: return false
        if (started != part.id) return false
        if (!reportsWords) return completedOnce
        return reading.state.index == part.paragraph &&
            reading.offset > part.start && part.start + part.text.length - reading.offset <= 24
    }

    fun complete(id: String): Boolean {
        if (pending.firstOrNull()?.id != id) return false
        pending.removeFirst()
        completedOnce = true
        return true
    }

    fun next(engineLimit: Int): Part? {
        if (!reading.state.playing || paragraph >= reading.paragraphs.size) return null
        if (pending.isNotEmpty() && !canPrefetch()) return null
        while (paragraph < reading.paragraphs.size) {
            val index = paragraph
            val text = reading.paragraphs[index]
            val start = cursor
            val end = chunkEnd(text, start, minOf(engineLimit, 360), target = 90)
            cursor = end
            if (cursor == text.length) {
                paragraph++
                cursor = 0
            }
            val phrase = text.substring(start, end)
            if (!hasWords(phrase)) continue
            val part = Part((++sequence).toString(), reading.generation, index, start,
                phrase, reading.state.speed * BASE_SPEECH_RATE)
            pending.addLast(part)
            return part
        }
        return null
    }
}
