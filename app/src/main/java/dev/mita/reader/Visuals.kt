package dev.mita.reader

internal enum class Origin { PROSE, SOURCE_LABEL, LOCAL_DESCRIPTION, OMISSION }
internal data class ContentBlock(val id: Int, val origin: Origin, val text: String)
internal data class Document(val source: Source, val complete: Boolean, val blocks: List<ContentBlock>) {
    val speech get() = blocks.joinToString("\n\n") { it.text }
}

internal data class Visual(val omission: String, val label: String?, val stableId: String?)
internal data class Evidence(val labels: List<Pair<String, Float>>, val lines: List<Pair<String, Float>>)
internal fun interface DescriptionProvider {
    fun describe(visual: Visual, evidence: Evidence): String?
}

private val generic = Regex("(?i)(image|photo|picture|chart|graph|diagram|illustration|figure|icon|untitled)( [0-9]+)?")
private val sentenceBreak = Regex("""(?<=[.!?])\s+""")
internal fun brief(raw: String?): String? {
    val value = raw?.takeIf { it.length <= 2048 && !masked(it) }?.let(::clean)
        ?.replace(Regex("""\s+"""), " ")?.split(sentenceBreak, 2)?.firstOrNull() ?: return null
    if (value.length !in 3..200 || !hasWords(value) || generic.matches(value.trimEnd('.')) ||
        value.endsWith(".png", true) || value.endsWith(".jpg", true)) return null
    return value
}

internal object LocalDescription : DescriptionProvider {
    override fun describe(visual: Visual, evidence: Evidence): String? {
        val words = evidence.lines.asSequence().filter { it.second >= 0.80f }
            .mapNotNull { brief(it.first) }.filter { it.length <= 75 && it.any(Char::isLetter) }
            .distinct().take(2).toList()
        val chart = visual.omission == "Graph omitted." || visual.omission == "Diagram omitted."
        if (words.isNotEmpty()) {
            val subject = if (chart) "Visible labels" else "Words in the image"
            return "$subject include “${words.joinToString("” and “")}”."
        }
        if (chart) return null
        val label = evidence.labels.filter { it.second >= 0.9f }
            .sortedByDescending { it.second }.mapNotNull { brief(it.first) }
            .firstOrNull { it.lowercase() !in setOf("person", "face", "man", "woman", "girl",
                "boy", "child", "skin", "human", "font", "text", "product", "event", "art") }
        return label?.let { "Possible image subject, $it." }
    }
}

// Only in-memory, session-specific keys pass through the existing overlap
// algorithm. Keep model output out of the text used to decide continuity.
internal class VisualCatalog {
    private val token = Regex("\uE000([0-9]+)\uE001")
    private val keys = mutableMapOf<Visual, String>()
    private val visuals = mutableMapOf<String, Visual>()
    @Synchronized fun mark(visual: Visual): String = keys.getOrPut(visual) {
        if (keys.size >= 128) return visual.omission
        val key = "\uE000${keys.size}\uE001"
        visuals[key] = visual
        key
    }

    @Synchronized fun get(key: String) = visuals[key]

    fun document(source: Source, raw: String, complete: Boolean, derived: String? = null): Document {
        val blocks = mutableListOf<ContentBlock>()
        val seen = mutableSetOf<String>()
        fun add(origin: Origin, body: String) {
            if (body.isNotBlank()) blocks += ContentBlock(blocks.size, origin, body.trim())
        }
        var start = 0
        for (match in token.findAll(raw)) {
            add(Origin.PROSE, raw.substring(start, match.range.first))
            start = match.range.last + 1
            val visual = get(match.value) ?: continue
            if (visual.stableId != null && !seen.add(match.value)) continue
            val label = visual.label
            val following = raw.substring(start, minOf(raw.length, start + 220)).trimStart()
            val duplicate = label != null && (following.startsWith(label, true) ||
                blocks.lastOrNull()?.text?.endsWith(label, true) == true)
            when {
                duplicate -> Unit
                label != null -> add(Origin.SOURCE_LABEL, "Image description. $label")
                derived != null && match.value == raw -> add(Origin.LOCAL_DESCRIPTION, derived)
                else -> add(Origin.OMISSION, visual.omission)
            }
        }
        add(Origin.PROSE, raw.substring(start))
        return Document(source, complete, blocks)
    }
}
