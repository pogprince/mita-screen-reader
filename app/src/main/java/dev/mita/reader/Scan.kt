package dev.mita.reader

internal data class Result(val summary: String, val text: String, val reachedEnd: Boolean = false)

internal enum class Move(val label: String) {
    GRANULAR("Short scroll"), SWIPE("Short swipe"), END("Possible end"), NONE("No scroll area")
}

// A snapshot and a one-use action. The closure owns this sample's Android node only.
internal class Sample(val frame: Frame, val move: Move, val advance: (() -> Boolean)? = null)

internal class Scan(
    private val source: Source,
    private val read: (() -> Unit) -> Sample,
    private val clock: () -> Long,
    private val waitFor: (Long) -> Unit = Thread::sleep,
    private val moved: () -> Boolean = { false },
    private val committed: (String) -> Unit = {}
) {
    private val deadline = clock() + 180_000

    private fun check() {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        if (clock() >= deadline) throw Halt("Time limit")
    }

    // Wait out stale accessibility caches without issuing a second scroll. Tree counts
    // may fluctuate while the actual text and available scroll action stay unchanged.
    private fun settled(lastText: String?): Sample {
        var previous: Sample? = null
        for (attempt in 0..8) {
            check()
            val sample = read(::check)
            if (sample.frame.source != source) throw Halt("Window changed")
            val stable = previous?.frame?.text == sample.frame.text && previous?.move == sample.move &&
                previous?.frame?.web == sample.frame.web
            val stale = sample.frame.text == lastText || sample.frame.text.isBlank()
            if (stable && (!stale || attempt == 8)) return sample
            previous = sample
            if (attempt < 8) waitFor(240)
        }
        throw Halt("Screen still changing")
    }

    fun run(progress: (Int) -> Unit): Result {
        val probe = Probe(source)
        var details = ""
        var lastText: String? = null
        var previousWeb: WebPage? = null
        var moves = 0
        var same = 0
        var resampled = false
        var firstWords = 0
        var method = "No movement"
        fun result(reason: String, end: Boolean = false): Result {
            val start = if (probe.uncertain) "\nCheck clipped start" else ""
            val words = countWords(probe.text)
            val stations = stationReport(probe.text)?.let { "\n$it" }.orEmpty()
            val summary = "$reason$stations\n$firstWords → $words words · ${probe.pages} views"
            return Result("$summary\n$method × $moves$start\n$details", probe.text, end)
        }
        try {
            while (true) {
                val sample = settled(lastText)
                details = sample.frame.details
                check()
                val web = sample.frame.web.takeIf { source.packageName == FIREFOX }
                val prior = lastText
                val alreadyRead = sample.frame.text == prior ||
                    (web != null && prior != null && sample.frame.text.isNotBlank() &&
                        prior.endsWith("\n\n" + sample.frame.text))
                val rejection = if (alreadyRead) null else probe.accept(sample.frame, retryWeb = web != null)
                if (web != null && rejection == "No reliable overlap" && !resampled) {
                    // Firefox can publish a temporary layout twice. Keep the last
                    // committed page and the movement signal. Do not swipe again.
                    resampled = true
                    waitFor(400)
                    continue
                }
                resampled = false
                val advanced = moved() || web?.movedFrom(previousWeb) == true
                val checkedBottom = !advanced && web?.backwardOnly == true && web == previousWeb
                previousWeb = web
                if (alreadyRead || (web != null && rejection == "No new text")) {
                    // One accessibility node may span several screens. Never duplicate it.
                    // Require fresh movement for each retry, even if dispatch succeeded.
                    if (sample.move == Move.END || checkedBottom) return result("Possible end · same text", true)
                    if (!advanced) return result("Partial · No new text")
                    if (++same > (if (web == null) 2 else 5)) return result("Partial · same text after scrolling")
                } else {
                    rejection?.let { return result("Partial · $it") }
                    committed(probe.text)
                    if (probe.pages == 1) firstWords = countWords(probe.text)
                    same = 0
                    lastText = sample.frame.text
                }
                progress(moves)
                when (sample.move) {
                    Move.NONE -> return result("Partial · viewport only")
                    Move.END -> return result("Possible end · verify", true)
                    else -> method = sample.move.label
                }
                if (moves >= MAX_MOVES) return result("Partial · scroll limit")
                check()
                if (sample.advance?.invoke() != true) return result("Partial · scroll refused")
                moves++
                waitFor(350)
            }
        } catch (e: Halt) {
            return result("Partial · ${e.reason}")
        } finally {
            probe.cancel()
        }
    }
}
