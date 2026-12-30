package dev.mita.reader

import android.os.SystemClock

internal data class Result(val summary: String, val text: String)

internal class Scan(private val window: WindowProbe) {
    private val deadline = SystemClock.elapsedRealtime() + 180_000

    private fun check() {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        if (SystemClock.elapsedRealtime() >= deadline) throw Halt("Time limit")
    }

    private fun settled(source: Source): WindowProbe.Sample {
        var previous: WindowProbe.Sample? = null
        repeat(4) {
            check()
            val sample = window.sample(source, ::check)
            if (previous?.frame == sample.frame) return sample
            previous = sample
            Thread.sleep(220)
        }
        throw Halt("Screen still changing")
    }

    fun run(progress: (Int) -> Unit): Result {
        val source = window.identify()
        val probe = Probe(source)
        var details = ""
        fun result(reason: String): Result {
            val start = if (probe.uncertain) "\nCheck clipped start" else ""
            return Result("$reason\n${probe.pages} views · ${probe.text.length} chars$start\n$details", probe.text)
        }
        try {
            while (true) {
                val sample = settled(source)
                details = sample.frame.details
                check()
                probe.accept(sample.frame)?.let { return result("Partial · $it") }
                progress(probe.pages)
                if (sample.scroller == null) return result("Partial · viewport only")
                if (sample.action == null) return result("Possible end · verify")
                if (probe.pages > MAX_MOVES) return result("Partial · scroll limit")
                if (!window.advance(sample, ::check)) return result("Partial · scroll refused")
                Thread.sleep(550)
            }
        } catch (e: Halt) {
            return result("Partial · ${e.reason}")
        } finally {
            probe.cancel()
        }
    }
}
