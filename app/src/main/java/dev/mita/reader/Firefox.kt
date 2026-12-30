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

    // Only trim repeated, stationary links near the edge of both web views.
    // A unique prose overlap is still required before any change is committed.
    fun pinned(previous: WebPage?, header: Boolean): String {
        if (previous == null) return ""
        fun edge(page: WebPage): List<WebBlock> =
            (if (header) page.blocks else page.blocks.asReversed()).take(6).takeWhile {
                it.link && it.value.length <= 60 &&
                    if (header) it.bottom <= page.height / 5 else it.top >= page.height * 4 / 5
            }
        val matched = edge(this).zip(edge(previous)).takeWhile { (a, b) ->
            a.value == b.value && kotlin.math.abs(a.top - b.top) <= 3 &&
                kotlin.math.abs(a.bottom - b.bottom) <= 3
        }.map { it.first.value }
        if (matched.isEmpty()) return ""
        return if (header) matched.joinToString("\n\n", postfix = "\n\n")
            else matched.asReversed().joinToString("\n\n", prefix = "\n\n")
    }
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
