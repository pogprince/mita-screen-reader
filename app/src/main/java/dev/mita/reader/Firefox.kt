package dev.mita.reader

internal const val FIREFOX = "org.mozilla.firefox"

// Firefox can expose a whole paragraph even when just its bottom is visible.
// Retain only geometry and the already eligible strings for adjacent samples.
internal data class WebBlock(val value: String, val top: Int, val bottom: Int, val link: Boolean = false)
internal data class WebPage(
    val height: Int,
    val blocks: List<WebBlock>,
    val backwardOnly: Boolean = false
) {
    fun movedFrom(previous: WebPage?): Boolean {
        if (previous == null) return false
        fun anchors(page: WebPage) = page.blocks.filter { !it.link && it.value.length >= 32 }
            .groupBy { it.value }.mapValues { it.value.singleOrNull() }
        val old = anchors(previous)
        return anchors(this).any { (value, item) ->
            val before = old[value]
            item != null && before != null && before.top - item.top >= 16 &&
                before.bottom - item.bottom >= 16
        }
    }

    // Compare distances to the nearest edge because the toolbar can collapse.
    // For plain labels, require independent movement of the article behind them.
    // A unique prose overlap is still required before any change is committed.
    fun pinned(previous: WebPage?, header: Boolean): String {
        if (previous == null) return ""
        val articleMoved = movedFrom(previous)
        fun edge(page: WebPage): List<WebBlock> =
            (if (header) page.blocks else page.blocks.asReversed()).take(6).takeWhile {
                (it.link || articleMoved) && it.value.length <= 60 &&
                    if (header) it.bottom <= page.height / 5 else it.top >= page.height * 4 / 5
            }
        val matched = edge(this).zip(edge(previous)).takeWhile { (a, b) ->
            val shift = if (header) 0 else height - previous.height
            a.value == b.value && kotlin.math.abs(a.top - b.top - shift) <= 3 &&
                kotlin.math.abs(a.bottom - b.bottom - shift) <= 3
        }.map { it.first.value }
        if (matched.isEmpty()) return ""
        return if (header) matched.joinToString("\n\n", postfix = "\n\n")
            else matched.asReversed().joinToString("\n\n", prefix = "\n\n")
    }
}

private val webWords = Regex("""[\p{L}\p{M}\p{N}]+""")

// Gecko may repeat navigation above the article, split links into nodes or
// clip the last word. Match the previous tail, never an arbitrary middle
// passage. Keep the original text and separators for speech.
internal fun firefoxContinuation(previous: String, next: String): String? {
    val before = webWords.findAll(previous).toList()
    val after = webWords.findAll(next).toList()
    val size = 9
    if (before.size < size || after.size < size) return null
    val tail = before.takeLast(size)
    val anchor = tail.dropLast(1).map { it.value.lowercase() }
    if (anchor.distinct().size < 5 || anchor.sumOf { it.length } < 25) return null

    // The eight complete words must occur exactly once on each screen.
    fun uniqueStart(tokens: List<MatchResult>): Int? =
        (0..tokens.size - anchor.size).asSequence().filter { offset ->
            anchor.indices.all { tokens[offset + it].value.equals(anchor[it], ignoreCase = true) }
        }.singleOrNull()
    uniqueStart(before) ?: return null
    val start = uniqueStart(after) ?: return null
    val end = after.getOrNull(start + anchor.size) ?: return null
    val old = tail.last()
    if (end.value.equals(old.value, ignoreCase = true)) {
        val punctuation = previous.substring(old.range.last + 1)
        val rest = next.substring(end.range.last + 1)
        return rest.removePrefix(punctuation)
    }
    // Extend a clipped word only from its exact prefix at the very edge.
    if (old.range.last != previous.lastIndex || !end.value.startsWith(old.value) ||
        !old.value.all { it.isLetter() }) return null
    return next.substring(end.range.first + old.value.length)
}

internal fun stopExplanation(reason: String): String = when (reason.removePrefix("Partial · ")) {
    "No reliable overlap" -> "I lost my place between screens."
    "No new text", "same text after scrolling" -> "The page showed no new text."
    "Swipe area covered", "Window partly covered" -> "Something is covering the page."
    "viewport only", "scroll refused" -> "Only this screen was available."
    "Scroller changed", "Screen still changing" -> "The page changed while reading."
    "Window changed", "Source changed" -> "The active window changed."
    else -> "Reading stopped early."
}
