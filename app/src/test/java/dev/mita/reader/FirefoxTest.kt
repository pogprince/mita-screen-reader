package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class FirefoxTest {
    private val source = Source(21, FIREFOX)
    private val shared = "The article has a shared paragraph visible on both screens."
    private fun page(vararg rows: WebBlock) = Frame(source,
        rows.joinToString("\n\n") { it.value }, "", web = WebPage(1000, rows.toList()))

    @Test fun stickyLinksDoNotBreakContinuity() {
        val menu = WebBlock("Section menu", 0, 60, true)
        val share = WebBlock("Share", 950, 1000, true)
        val session = Probe(source)
        assertNull(session.accept(page(menu, WebBlock("Introduction", 90, 320),
            WebBlock(shared, 400, 940), share)))
        assertNull(session.accept(page(menu, WebBlock(shared, 90, 630),
            WebBlock("This is the second section.", 650, 940), share)))
        assertNull(session.accept(page(menu, WebBlock("This is the second section.", 70, 300),
            WebBlock("End of article", 400, 900), share)))
        assertEquals("Section menu\n\nIntroduction\n\n$shared\n\nThis is the second section.\n\nEnd of article", session.text)
    }

    @Test fun stickyLinksAloneCannotBridgeGap() {
        val footer = WebBlock("Share this article", 940, 1000, true)
        val session = Probe(source)
        val first = page(WebBlock("old article content", 20, 800), footer)
        session.accept(first)
        assertEquals("No reliable overlap",
            session.accept(page(WebBlock("another article", 20, 800), footer)))
        assertEquals(first.text, session.text)
    }

    @Test fun continuesPastAlreadyReadSuffixWithoutScrollEvents() {
        var moves = 0
        val result = Scan(source, {
            val sample = when (moves) {
                0 -> page(WebBlock("Start", 0, 150), WebBlock(shared, 220, 970))
                1 -> page(WebBlock(shared, 80, 830))
                2 -> page(WebBlock(shared, -60, 690))
                else -> page(WebBlock(shared, -120, 630), WebBlock("End", 650, 800))
            }
            Sample(sample, if (moves == 3) Move.END else Move.SWIPE) { moves++; true }
        }, { 0L }, {}).run {}
        assertEquals(3, moves)
        assertEquals("Start\n\n$shared\n\nEnd", result.text)
        assertTrue(result.reachedEnd)
    }

    @Test fun stationaryPagesStopEvenIfDispatchSucceeds() {
        var moves = 0
        val result = Scan(source, {
            Sample(page(WebBlock(shared, 0, 800)), Move.SWIPE) { moves++; true }
        }, { 0L }, {}).run {}
        assertEquals(1, moves)
        assertFalse(result.reachedEnd)
        assertEquals(shared, result.text)
    }

    @Test fun verifiesBackwardOnlyPageWithOneStationarySwipe() {
        var moves = 0
        val frame = page(WebBlock(shared, 0, 800))
        val bottom = frame.copy(web = frame.web!!.copy(backwardOnly = true))
        val result = Scan(source, {
            Sample(bottom, Move.SWIPE) { moves++; true }
        }, { 0L }, {}).run {}
        assertEquals(1, moves)
        assertTrue(result.reachedEnd)
        assertEquals(shared, result.text)
    }

    @Test fun duplicateOrReversedBlocksCannotProveMovement() {
        val original = WebBlock(shared, 100, 220)
        val before = WebPage(1000, listOf(original))
        val after = WebBlock(shared, 160, 280)
        assertFalse(WebPage(1000, listOf(after)).movedFrom(before))
        assertFalse(before.movedFrom(WebPage(1000, listOf(original, after))))
    }
}
