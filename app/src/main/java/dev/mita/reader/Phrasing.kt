package dev.mita.reader

import java.util.Locale

private val title = Regex("""(?i)\b(?:mr|mrs|ms|dr|prof|sr|jr|st|vs|e\.g|i\.e|[a-z])\.$""")
private const val CLOSERS = "\"'”’)]}"

private val dangling = Regex("""(?i)(?:\b(?:the|a|an|and|or|but|to|of|with|for|from|your|by)|[,;—])$""")
private val leadingPunctuation = Regex("""^[,.;:!?](?:\s|$)""")

private val wordContent = Regex("""[\p{L}\p{N}]""")
private val brackets = Regex("""[()\[\]{}（）【】]""")
private val spaces = Regex("""[\s\u00a0]+""")
private val detachedStop = Regex(""" ([.,!?;:])(?=\s|$)""")

internal fun hasWords(text: String) = wordContent.containsMatchIn(text)

// Some engines speak a standalone ")." as two words. Keep sentence marks
// attached to prose and separate words that touched opposite sides of a bracket.
private fun speechLine(block: String) = block.replace(brackets, " ")
    .replace(spaces, " ").trim().replace(detachedStop, "$1")

// A link, emphasis or punctuation can have its own accessibility node. Rejoin
// clear continuations for speech without altering the captured document.
internal fun speechParagraphs(text: String): List<String> {
    val paragraphs = mutableListOf<String>()
    val current = StringBuilder()
    for (block in text.split(Regex("""\n[ \t]*\n+"""))) {
        val cleaned = speechLine(block)
        if (!hasWords(cleaned)) {
            // Preserve one detached sentence or clause boundary, never an
            // utterance consisting of punctuation or a decorative divider.
            if (current.isNotEmpty() && cleaned.length == 1 &&
                cleaned[0] in ".,!?:;" && current.last() !in ".,!?:;") {
                current.append(cleaned)
            }
            continue
        }
        val line = if (current.isEmpty()) cleaned.replaceFirst(leadingPunctuation, "").trimStart()
            else cleaned
        if (current.isNotEmpty()) {
            when {
                leadingPunctuation.containsMatchIn(line) -> Unit
                line.first().isLowerCase() && dangling.containsMatchIn(current.takeLast(16)) ->
                    current.append(' ')
                else -> {
                    paragraphs.add(current.toString())
                    current.clear()
                }
            }
        }
        current.append(line)
    }
    if (current.isNotEmpty()) paragraphs.add(current.toString())
    return paragraphs
}

// Keep related sentences together. Only fall back to a weaker boundary if a
// whole paragraph or sentence won't fit. The returned chunks preserve every character.
internal fun chunkEnd(text: String, start: Int, limit: Int, target: Int = limit): Int {
    require(limit >= 2)
    val end = minOf(text.length, start + limit)
    if (end == text.length && end - start <= target) return end
    var paragraph = -1
    var sentence = -1
    var clause = -1
    var space = -1
    var i = start
    while (i < end) {
        if (!text[i].isWhitespace()) {
            i++
            continue
        }
        val gap = i
        var lines = 0
        while (i < end && text[i].isWhitespace()) {
            if (text[i] == '\n') lines++
            i++
        }
        if (gap == start) continue
        space = i
        if (lines >= 2) paragraph = i
        var mark = gap - 1
        while (mark > start && text[mark] in CLOSERS) mark--
        when (text[mark]) {
            '?', '!', '…' -> sentence = i
            '.' -> if (!title.containsMatchIn(text.substring(maxOf(start, mark - 10), mark + 1))) {
                sentence = i
            }
            ',', ':', ';', '—', '–' -> clause = i
        }
        // A target is a chance to apply speed changes, never a forced pause.
        if (sentence >= start + target) return sentence
    }
    if (end == text.length) return end
    return when {
        paragraph >= start + limit / 2 -> paragraph
        sentence > start -> sentence
        paragraph > start -> paragraph
        clause > start -> clause
        space > start -> space
        text[end - 1].isHighSurrogate() -> end - 1
        else -> end
    }
}

internal data class VoiceOption(
    val name: String,
    val locale: Locale,
    val quality: Int,
    val network: Boolean,
    val installed: Boolean
)

internal fun offlineChoices(options: List<VoiceOption>, current: String?, locale: Locale): List<VoiceOption> {
    val region = if (locale.language == "en" && locale.country.isNotEmpty()) locale.country else "US"
    return options.filter { it.locale.language == "en" && !it.network && it.installed }
        .sortedWith(compareByDescending<VoiceOption> { it.quality }
            .thenByDescending { it.name == current }
            .thenByDescending { it.locale.country == region }
            .thenBy { it.name })
}
