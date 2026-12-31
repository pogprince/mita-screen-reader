package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class TargetsTest {
    private val src = Source(15, CHATGPT)
    private val viewport = Bounds(0, 0, 400, 1000)
    private fun row(y: Int) = Bounds(10, y, 390, y+70)
    private fun response(y: Int, text: String, id: String) =
        Fragment(text, row(y), TargetRegion(y, Kind.RESPONSE, id, row(y)))

    @Test fun twoAnswersAreSeparateAndRequireATap() {
        val found = targets(src, listOf(response(20, "First", "1"), response(120, "Other", "2")), viewport)
        assertEquals(2, candidates(found, Kind.RESPONSE).size)
        val sample = Sample(Frame(src, "First Other", ""), Move.SWIPE) { error("Unexpected scroll") }
        val result = TargetTracker(found[1]).constrain(sample, found)
        assertEquals("Other", result.frame.text)
        assertEquals(Move.END, result.move)
        assertNull(result.advance)
    }

    @Test fun longAnswerFollowsOnlyStableIdentityAndOverlappingWords() {
        val one = Target(src, Kind.RESPONSE, viewport, "First shared words are here", "one", true)
        val two = one.copy(text = "shared words are here last", endKnown = true)
        val unrelated = two.copy(text = "Another response", id = "two")
        var moves = 0
        val tracker = TargetTracker(one)
        val result = Scan(src, {
            val sample = Sample(Frame(src, "whole screen", ""), Move.SWIPE) { moves++; true }
            tracker.constrain(sample, listOf(if (moves == 0) one else two, unrelated))
        }, { 0L }, {}).run {}
        assertTrue(result.reachedEnd)
        assertEquals("First shared words are here last", result.text)
        assertEquals(1, moves)
    }

    @Test fun staleChangedAndUncertainChoicesNeverBecomeWholeScreen() {
        val target = Target(src, Kind.RESPONSE, row(10), "Only this")
        val tracker = TargetTracker(target)
        val sample = Sample(Frame(src, "Only this and more", ""), Move.SWIPE) { error("Unsafe scroll") }
        assertEquals(Move.NONE, tracker.constrain(sample, listOf(target)).move)
        assertThrows(Halt::class.java) { tracker.constrain(sample, listOf(target.copy(text = "Changed"))) }
        assertThrows(Halt::class.java) { tracker.constrain(sample.copySource(), listOf(target)) }
    }

    private fun Sample.copySource() = Sample(frame.copy(source = Source(1, CHATGPT)), move)

    @Test fun chromeStopsAtRelatedStoriesAndXDoesNotMixPosts() {
        val chrome = "com.android.chrome"
        assertEquals(Kind.ARTICLE, semanticKind(chrome, "article"))
        assertTrue(excludedRole("comments_section"))
        val article = TargetRegion(1, Kind.ARTICLE, "a", viewport)
        val list = targets(Source(1, chrome), listOf(Fragment("Body", row(45), article),
            Fragment("Related articles", row(180), article, true), Fragment("Other", row(250), article)), viewport)
        assertEquals("Body", list.single().text)
        assertFalse(list.single().startKnown)
        assertEquals(Kind.POST, semanticKind("com.twitter.android", "tweet"))
        assertNull(semanticKind("com.twitter.android", "timeline"))
        assertTrue(candidates(list, Kind.THREAD).isEmpty())
    }

    @Test fun neighboringPostCannotReplaceSelectedPostAfterScroll() {
        val source = Source(16, "com.twitter.android")
        val post = TargetRegion(1, Kind.POST, "selected", Bounds(0, 60, 390, 1200))
        val neighbor = TargetRegion(2, Kind.POST, "other", row(700))
        val items = targets(source, listOf(
            Fragment("Selected post", row(75), post),
            Fragment("Another post", row(700), neighbor)), viewport)
        assertEquals(2, candidates(items, Kind.POST).size)
        val tracker = TargetTracker(items.first())
        val sample = Sample(Frame(source, "Two posts", ""), Move.SWIPE) { true }
        val first = tracker.constrain(sample, items)
        assertEquals("Selected post", first.frame.text)
        assertTrue(first.advance!!.invoke())
        assertThrows(Halt::class.java) { tracker.constrain(sample, items.drop(1)) }
    }

    @Test fun manualBandNeverSpillsIntoNearbyBlocks() {
        val all = targets(src, listOf(10, 100, 200, 300).map { Fragment("Line $it", row(it), null) }, viewport)
        val selected = band(all, 250, 110)!!
        assertEquals("Line 100\n\nLine 200", selected.text)
        assertEquals(Kind.SECTION, selected.kind)
        assertFalse(selected.endKnown)
        assertNull(band(all, 500, 600))
    }
}
