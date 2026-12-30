package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class ScanTest {
    private val source = Source(12, CHATGPT)
    private var now = 0L
    private var steps = 0
    private var reads = 0
    private val first = "start first shared phrase"
    private val second = "first shared phrase second shared phrase"

    private fun page(text: String, mode: Move = Move.SWIPE) =
        Sample(Frame(source, text, "nodes: ${reads++}"), mode) { steps++; true }

    private fun scan(read: () -> Sample) =
        Scan(source, { read() }, { now }, { now += it }).run {}

    @Test fun delayedUpdatesAndChangingNodeCountsDoNotEndScan() {
        val result = scan {
            when (steps) {
                0 -> page(first)
                1 -> if (reads < 5) page(first) else page(second)
                else -> page("second shared phrase finish", Move.END)
            }
        }
        assertEquals(2, steps)
        assertEquals("start first shared phrase\n\nsecond shared phrase\n\nfinish", result.text)
        assertTrue(result.summary.contains("8 words · 3 views"))
        assertTrue(result.summary.contains("Short swipe × 2"))
        assertTrue(result.summary.startsWith("Possible end"))
    }

    @Test fun stalledTextWaitsButDoesNotTriggerAnotherMovement() {
        val result = scan { page(first, Move.GRANULAR) }
        assertEquals(1, steps)
        assertTrue(now >= 2_000L)
        assertEquals(first, result.text)
        assertTrue(result.summary.startsWith("Partial · No new text"))
    }

    @Test fun skipsTransientEmptyPage() {
        val result = scan {
            when {
                steps == 0 -> page(first)
                reads < 5 -> page("")
                else -> page(second, Move.END)
            }
        }
        assertEquals(1, steps)
        assertTrue(result.text.endsWith("second shared phrase"))
    }

    @Test fun stopsOnGapAndKeepsOnlyCommittedText() {
        val result = scan { page(if (steps == 0) first else "unrelated replacement text") }
        assertEquals(1, steps)
        assertEquals(first, result.text)
        assertTrue(result.summary.startsWith("Partial · No reliable overlap"))
    }

    @Test fun windowChangeNeverInvokesAnotherAction() {
        val result = scan {
            if (steps == 0) page(first) else
                Sample(Frame(Source(13, CHATGPT), second, ""), Move.SWIPE) { error("wrong window") }
        }
        assertEquals(1, steps)
        assertEquals(first, result.text)
        assertTrue(result.summary.startsWith("Partial · Window changed"))
    }

    @Test fun deadlineAtCommitPreventsAnotherScroll() {
        val result = Scan(source, { page(first) }, { now }, { now += it }).run { now = 180_000L }
        assertEquals(0, steps)
        assertTrue(result.summary.startsWith("Partial · Time limit"))
    }

    @Test fun cancellationBeforeDispatchPreventsMovement() {
        try {
            Scan(source, { page(first) }, { now }, { now += it }).run { Thread.currentThread().interrupt() }
            fail("Expected interruption")
        } catch (_: InterruptedException) {
            assertEquals(0, steps)
        } finally {
            Thread.interrupted()
        }
    }
}
