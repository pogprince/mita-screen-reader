package dev.mita.reader

internal const val CHATGPT = "com.openai.chatgpt"
internal const val MAX_CHARS = 80_000
internal const val MAX_MOVES = 120

internal data class Source(val window: Int, val packageName: String)
internal data class Frame(
    val source: Source,
    val text: String,
    val details: String,
    val uncertainStart: Boolean = false,
    val web: WebPage? = null
)

// Character locations are UTF-16 indexed. Null means no usable mapping. An empty
// string means the mapping exists and places the entire node outside the viewport.
internal fun clipToViewport(raw: String, count: Int, visible: (Int) -> Boolean): String? {
    if (count != raw.length) return null
    var first = raw.indices.firstOrNull(visible) ?: return ""
    var last = raw.indices.last(visible)
    if (first > 0 && raw[first].isLowSurrogate()) first--
    if (last < raw.lastIndex && raw[last].isHighSurrogate()) last++
    return raw.substring(first, last + 1)
}

private val urls = Regex("""(?i)\b(?:https?://|www\.)\S+""")
private val words = Regex("""\S+""")

internal fun clean(value: String) = value.replace(urls, "").replace("\uE000", "").replace("\uE001", "").trim()

internal fun marker(role: String): String? {
    val kind = role.lowercase().substringAfterLast('.').trim()
    return when (kind) {
        "image", "imageview", "photo" -> "Image omitted."
        "graph", "chart" -> "Graph omitted."
        "diagram" -> "Diagram omitted."
        "table", "tablelayout" -> "Table omitted."
        "code", "code block", "pre" -> "Code block omitted."
        else -> null
    }
}

private val wordContent = Regex("""[\p{L}\p{N}]""")
internal fun hasWords(text: String) = wordContent.containsMatchIn(text)

// Web links and styled spans can leave closing punctuation in its own
// accessibility node on only one of the two screens. Match it as part of
// the preceding word while retaining the exact source position for appending.
private val overlapPiece = Regex("""\S++(?:\s++[)\]}.!?,;:]++(?=\s|$))*+""")
private val spacing = Regex("""\s+""")
private data class Piece(val value: String, val end: Int)
private fun pieces(text: String, pattern: Regex) = pattern.findAll(text).map {
    Piece(if (pattern === words) it.value else it.value.replace(spacing, ""), it.range.last + 1)
}.toList()

// Adjacent viewports only. KMP computes the longest suffix that starts the next page.
// Do not guess across gaps, a one-word coincidence or a repeated ambiguous anchor.
internal fun continuation(previous: String, next: String): String? {
    return matchTail(previous, next, words) ?: matchTail(previous, next, overlapPiece)
}

private fun matchTail(previous: String, next: String, pattern: Regex): String? {
    val a = pieces(previous, pattern).map { it.value }
    val b = pieces(next, pattern)
    if (a.isEmpty() || b.isEmpty()) return null
    val prefix = IntArray(b.size)
    for (i in 1 until b.size) {
        var j = prefix[i - 1]
        while (j > 0 && b[i].value != b[j].value) j = prefix[j - 1]
        if (b[i].value == b[j].value) j++
        prefix[i] = j
    }
    var matched = 0
    for (token in a) {
        while (matched > 0 && (matched == b.size || token != b[matched].value)) {
            matched = prefix[matched - 1]
        }
        if (token == b[matched].value) matched++
    }
    if (matched == b.size) return ""
    if (matched < 3 || prefix[matched - 1] >= 3) return null
    if (b.subList(0, matched).count { hasWords(it.value) } < 3) return null
    val anchor = a.takeLast(matched).joinToString(" ")
    fun unique(tokens: List<String>): Boolean {
        val line = " " + tokens.joinToString(" ") + " "
        val key = " $anchor "
        return line.indexOf(key) == line.lastIndexOf(key)
    }
    if (!unique(a) || !unique(b.map { it.value })) return null
    // Keep the actual separator after the overlap. A scroll can end mid-sentence.
    return next.substring(b[matched - 1].end)
}

internal class Probe(private val source: Source) {
    private var last = ""
    private var priorWeb: WebPage? = null
    var text = ""
        private set
    var pages = 0
        private set
    var uncertain = false
        private set
    var finished = false
        private set

    fun cancel() {
        finished = true
        text = ""
        last = ""
        priorWeb = null
    }

    // Never commit a rejected frame. The scanner may re-sample an unsettled
    // web view or verify movement through an already collected paragraph.
    fun accept(frame: Frame, retryWeb: Boolean = false): String? {
        fun stop(reason: String): String {
            finished = true
            return reason
        }
        if (finished) return "Stopped"
        if (frame.source != source || !eligible(source.packageName, true)) return stop("Source changed")
        if (frame.text.isBlank()) return stop("No eligible text")
        if (pages > MAX_MOVES || frame.text.length > MAX_CHARS) return stop("Safety limit")
        val web = frame.web.takeIf { source.packageName == FIREFOX }
        val header = web?.pinned(priorWeb, true).orEmpty()
        val footer = web?.pinned(priorWeb, false).orEmpty()
        val incoming = frame.text.removePrefix(header).removeSuffix(footer)
        val previous = last.removeSuffix(footer)
        val addition = if (pages == 0) incoming else continuation(previous, incoming)
            ?: if (web != null && priorWeb != null) firefoxContinuation(previous, incoming) else null
        if (addition.isNullOrBlank()) {
            val reason = if (addition == null) "No reliable overlap" else "No new text"
            return if (web != null && retryWeb) reason else stop(reason)
        }
        val base = if (last.endsWith(footer)) text.removeSuffix(footer) else text
        if (base.length + addition.length > MAX_CHARS) return stop("Text limit")
        if (pages == 0) uncertain = frame.uncertainStart
        text = base + addition
        last = incoming
        priorWeb = web
        pages++
        return null
    }
}

internal fun countWords(text: String) = words.findAll(text).count()

// M0 diagnostic for the public README fixture only. Never affects collection or speech.
// Return bounded marker numbers, never a free-form preview over another app.
internal fun stationReport(text: String): String? {
    val pattern = Regex("""(?i)\bstation\s+([1-9]|1\d|2[0-4])\b""")
    val numbers = pattern.findAll(text).map { it.groupValues[1].toInt() }.toList()
    if (numbers.isEmpty()) return null
    if (numbers.size == 1) return "Station ${numbers.first()} only"
    if (numbers.zipWithNext().any { (a, b) -> b != a + 1 }) return "Stations · gap or repeat"
    return "Stations ${numbers.first()}–${numbers.last()} in order"
}
