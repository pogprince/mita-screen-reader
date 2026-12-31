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
        reading.entered(part.token, part.paragraph, part.start + offset.coerceIn(0, part.text.lastIndex))
        return true
    }

    // Some offline engines never provide word callbacks. Their next phrase is
    // submitted on completion. Otherwise prefetch only near the last word.
    fun nearEnd(): Boolean {
        val part = pending.singleOrNull() ?: return false
        return reading.state.index == part.paragraph &&
            reading.offset > part.start && part.start + part.text.length - reading.offset <= 10
    }

    fun complete(id: String): Boolean {
        if (pending.firstOrNull()?.id != id) return false
        pending.removeFirst()
        return true
    }

    fun next(engineLimit: Int): Part? {
        if (!reading.state.playing || paragraph >= reading.paragraphs.size) return null
        if (pending.isNotEmpty() && !nearEnd()) return null
        val text = reading.paragraphs[paragraph]
        val start = cursor
        cursor = chunkEnd(text, start, minOf(engineLimit, 76))
        val part = Part((++sequence).toString(), reading.generation, paragraph, start,
            text.substring(start, cursor), reading.state.speed * BASE_SPEECH_RATE)
        pending.addLast(part)
        if (cursor == text.length) {
            paragraph++
            cursor = 0
        }
        return part
    }
}
