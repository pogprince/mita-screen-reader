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

    @Test fun changingNavigationAndClippedLinkStillReadEntireArticle() {
        val intro = (1..160).joinToString(" ") { "intro$it" }
        val sentence = "Review your device preferences before changing any important account settings."
        val sections = (1..120).map { "step$it" }
        fun section(from: Int, to: Int) = sections.subList(from, to).joinToString(" ")
        val frames = listOf(
            page(WebBlock(intro, 0, 800), WebBlock(sentence.dropLast(5), 810, 1010)),
            page(WebBlock("Help center", 0, 60), WebBlock("Review your device", 65, 120),
                WebBlock("preferences", 120, 180, true),
                WebBlock("before changing any important account settings.", 180, 350),
                WebBlock(section(0, 40), 360, 990)),
            page(WebBlock("Search help", 0, 60), WebBlock(section(10, 80), 65, 990)),
            page(WebBlock("More help", 0, 60), WebBlock(section(45, 120), 65, 990))
        )
        assertEquals(170, countWords(frames.first().text))
        var moves = 0
        val result = Scan(source, {
            Sample(frames[moves], if (moves == frames.lastIndex) Move.END else Move.SWIPE) { moves++; true }
        }, { 0L }, {}).run {}
        assertEquals(3, moves)
        assertTrue(result.reachedEnd)
        assertEquals("$intro\n\n$sentence\n\n${section(0, 120)}", result.text)
    }

    @Test fun punctuationAndLinkBoundariesDoNotDuplicateWords() {
        val old = "Open the menu, then select your device’s display preferences."
        val next = "Help\n\nthe menu then select\n\nyour device's display\u00a0preferences.\n\nContinue here."
        assertEquals("\n\nContinue here.", firefoxContinuation(old, next))
        assertNull(continuation(old, next))
        val other = Probe(Source(21, CHATGPT))
        other.accept(Frame(Source(21, CHATGPT), old, ""))
        assertEquals("No reliable overlap", other.accept(Frame(Source(21, CHATGPT), next, "")))
    }

    @Test fun nonClickableFooterTracksTheLowerEdgeWhenToolbarCloses() {
        val footer = WebBlock("Feedback", 950, 990)
        val first = page(WebBlock("Start", 0, 100), WebBlock(shared, 400, 800), footer)
        val second = page(WebBlock(shared, 120, 520), WebBlock("End", 580, 900),
            footer.copy(top = 1050, bottom = 1090))
        val session = Probe(source)
        session.accept(first)
        assertNull(session.accept(second.copy(web = second.web!!.copy(height = 1100))))
        assertEquals("Start\n\n$shared\n\nEnd", session.text)
    }

    @Test fun rejectsAmbiguousAnchorsAndMismatchedLastWords() {
        assertNull(firefoxContinuation(shared, "Menu $shared More $shared End"))
        assertNull(firefoxContinuation("$shared More $shared", "Menu $shared End"))
        assertNull(firefoxContinuation("$shared Missing prose", "Menu $shared Next item"))
        assertNull(firefoxContinuation(shared, "Menu ${shared.dropLast(8)}something different"))
        assertNull(firefoxContinuation("one two one two one two one two one",
            "Menu one two one two one two one two one End"))
    }

    @Test fun changedHeadingWithNoNewProseRequiresMovementToContinue() {
        for (moving in listOf(true, false)) {
            var moves = 0
            val result = Scan(source, {
                val article = WebBlock(shared, if (moving && moves > 0) 100 else 320,
                    if (moving && moves > 0) 550 else 770)
                val frame = when (moves) {
                    0 -> page(article)
                    1 -> page(WebBlock("Help menu", 0, 50), article)
                    else -> page(article, WebBlock("Finish", 780, 980))
                }
                Sample(frame, if (moves == 2) Move.END else Move.SWIPE) { moves++; true }
            }, { 0L }, {}).run {}
            assertEquals(if (moving) 2 else 1, moves)
            assertEquals(moving, result.reachedEnd)
            assertEquals(if (moving) "$shared\n\nFinish" else shared, result.text)
        }
    }

    @Test fun waitsAtTheSamePositionForDelayedArticleOrStopsAtRealGap() {
        for (delayed in listOf(true, false)) {
            var moves = 0
            var reads = 0
            val result = Scan(source, {
                val current = when {
                    moves == 0 -> shared
                    ++reads <= 2 || !delayed -> "Unrelated temporary layout"
                    else -> "Page heading\n\n$shared\n\nEnd"
                }
                Sample(page(WebBlock(current, 0, 900)), if (moves == 0) Move.SWIPE else Move.END) {
                    moves++; true
                }
            }, { 0L }, {}).run {}
            assertEquals(1, moves)
            assertEquals(4, reads)
            assertEquals(delayed, result.reachedEnd)
            assertEquals(if (delayed) "$shared\n\nEnd" else shared, result.text)
        }
    }
}
