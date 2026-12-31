package dev.mita.reader

internal enum class Kind { RESPONSE, POST, ARTICLE, MESSAGE, THREAD, VISUAL, SECTION }

internal data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(x: Int, y: Int) = x in left until right && y in top until bottom
    fun union(b: Bounds) = Bounds(minOf(left, b.left), minOf(top, b.top),
        maxOf(right, b.right), maxOf(bottom, b.bottom))
}

internal data class TargetRegion(val order: Int, val kind: Kind, val id: String?, val bounds: Bounds)
internal data class Fragment(val text: String, val bounds: Bounds, val region: TargetRegion?,
                             val heading: Boolean = false, val visual: Boolean = false, val cropAllowed: Boolean = false)
internal data class Target(val source: Source, val kind: Kind, val bounds: Bounds, val text: String,
                           val id: String? = null, val startKnown: Boolean = false,
                           val endKnown: Boolean = false, val band: Pair<Int, Int>? = null,
                           val cropAllowed: Boolean = false)

private val articleEnd = Regex("(?i)^(comments?|related (articles|stories|posts)|recommended for you|more stories|you may also like|leave a reply)\\b.*")
private val excluded = Regex("(^|_)(comments?|replies|reply|recommendations?|related|footer|navigation|navbar|toolbar|composer|actions|advertisement|promoted|sponsored|ad)(_|$)")
internal fun excludedRole(role: String) = excluded.containsMatchIn(role)

// Exact semantic hints only. Unknown layouts need an explicit tap on a
// bounded fragment. A linked card or a scrolling list is not a post.
internal fun semanticKind(app: String, role: String): Kind? = when {
    app == CHATGPT && role in setOf("assistant", "assistant_message", "assistant_response",
        "response", "response_body", "chatgpt_response", "assistant_message_content") -> Kind.RESPONSE
    app == "com.twitter.android" && role in setOf("tweet", "post", "tweet_container",
        "tweet_row", "status_content", "article") -> Kind.POST
    app in browsers && role in setOf("article", "article_body", "article_content", "post_content") -> Kind.ARTICLE
    role in setOf("message_bubble", "message_body", "message_text", "chat_message") -> Kind.MESSAGE
    else -> null
}

internal fun targets(source: Source, parts: List<Fragment>, viewport: Bounds): List<Target> {
    val out = mutableListOf<Target>()
    for ((region, group) in parts.groupBy { it.region }) {
        if (region == null) continue
        val body = group.takeWhile { !(region.kind == Kind.ARTICLE && it.heading &&
            articleEnd.matches(it.text.trim())) }
        if (body.isEmpty()) continue
        val bounds = body.map { it.bounds }.reduce(Bounds::union)
        out += Target(source, region.kind, bounds, body.joinToString("\n\n") { it.text }, region.id,
            region.bounds.top > viewport.top + 2 && bounds.top > viewport.top + 2,
            body.size < group.size || (region.bounds.bottom < viewport.bottom - 2 &&
                bounds.bottom < viewport.bottom - 2))
    }
    for (part in parts) {
        if (part.visual) out += Target(source, Kind.VISUAL, part.bounds, part.text,
            startKnown = true, endKnown = true, cropAllowed = part.cropAllowed)
        else if (part.region == null && hasWords(part.text))
            out += Target(source, Kind.SECTION, part.bounds, part.text)
    }
    return out.sortedBy { it.bounds.top }
}

internal fun candidates(all: List<Target>, kind: Kind?): List<Target> {
    if (kind == null) return all
    val explicit = all.filter { it.kind == kind }
    if (explicit.isNotEmpty() || kind == Kind.VISUAL || kind == Kind.THREAD) return explicit
    return all.filter { it.kind == Kind.SECTION }
}

// Before the first movement require the same bounds AND content. Later
// require a stable semantic identity plus Scan's independent text overlap.
internal class TargetTracker(private val chosen: Target) {
    private var advanced = false

    fun constrain(original: Sample, available: List<Target>): Sample {
        if (original.frame.source != chosen.source) throw Halt("Window changed")
        val pool = chosen.band?.let { listOfNotNull(band(available, it.first, it.second)) } ?: available
        val match = pool.singleOrNull {
            it.source == chosen.source && it.kind == chosen.kind &&
                if (advanced) chosen.id != null && chosen.id == it.id else it == chosen
        } ?: throw Halt("Selection changed. Select again.")
        val frame = Frame(chosen.source, match.text, "Selected section", !chosen.startKnown)
        if (chosen.kind == Kind.SECTION) return Sample(frame, Move.NONE)
        if (match.endKnown) return Sample(frame, if (chosen.startKnown) Move.END else Move.NONE)
        if (chosen.id == null || original.advance == null ||
            available.count { it.id == chosen.id && it.kind == chosen.kind } != 1)
            return Sample(frame, Move.NONE)
        return Sample(frame, original.move) {
            original.advance.invoke().also { if (it) advanced = true }
        }
    }
}

// Dragging selects complete visible fallback blocks whose centres lie in
// the chosen vertical band. Never silently expand into another container.
internal fun band(all: List<Target>, from: Int, to: Int): Target? {
    val selected = all.filter { it.kind == Kind.SECTION &&
        (it.bounds.top + it.bounds.bottom) / 2 in minOf(from, to)..maxOf(from, to) }
    if (selected.isEmpty()) return null
    return Target(selected.first().source, Kind.SECTION,
        selected.map { it.bounds }.reduce(Bounds::union),
        selected.joinToString("\n\n") { it.text }, band = from to to)
}
