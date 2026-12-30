package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class LongBlockTest {
    private val source = Source(42, CHATGPT)
    private val signal = ScrollSignal()
    private var moves = 0
    private var now = 0L
    private val block = "Station 8 begins a journey through space"

    private fun runScan(events: Set<Int>, finish: Int = 10): Result {
        return Scan(source, {
            if (moves == finish) {
                Sample(Frame(source, "journey through space Station 9 arrives", ""), Move.END)
            } else {
                Sample(Frame(source, block, ""), Move.SWIPE) {
                    signal.arm(source, now)
                    if (++moves in events) signal.observe(source.window, now + 100, 180)
                    true
                }
            }
        }, { now }, { now += it }, signal::consume).run {}
    }

    @Test fun continuesAcrossLargeBlockWithoutReadingItTwice() {
        val result = runScan(setOf(1, 2), 3)
        assertEquals(3, moves)
        assertEquals("$block\n\nStation 9 arrives", result.text)
        assertTrue(result.summary.contains("Stations 8–9 in order"))
        assertTrue(result.summary.contains("7 → 10 words · 2 views"))
    }

    @Test fun ignoresReplayedMovementAndRetainsFirstBlock() {
        val result = runScan(setOf(1))
        assertEquals(2, moves)
        assertEquals(block, result.text)
        assertTrue(result.summary.startsWith("Partial · No new text"))
    }

    @Test fun boundsRetriesEvenIfEverySwipeMoves() {
        val result = runScan((1..10).toSet())
        assertEquals(3, moves)
        assertEquals(block, result.text)
        assertTrue(result.summary.startsWith("Partial · same text after scrolling"))
    }

    @Test fun rejectsUnrelatedStaleAndBackwardEvents() {
        signal.arm(source, 300)
        signal.observe(41, 400, 240)
        signal.observe(42, 299, 240)
        signal.observe(42, 400, -42)
        signal.observe(42, 401, 2)
        assertFalse(signal.consume())
        signal.observe(42, 402, 240)
        assertFalse(signal.consume())
    }

    @Test fun identifiesMissingAndRepeatedMarkersWithoutQuotingProse() {
        assertNull(stationReport("ordinary prose"))
        assertEquals("Stations · gap or repeat", stationReport("Station 8 prose Station 10"))
        assertEquals("Stations · gap or repeat", stationReport("Station 8 prose Station 8"))
        val fixture = (8..24).joinToString("\n") { "**Station $it**. Sample" }
        assertEquals("Stations 8–24 in order", stationReport(fixture))
    }
}
