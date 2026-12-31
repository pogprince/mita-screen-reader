package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class ProbeTest {
    private val source = Source(7, CHATGPT)
    private val probe = Probe(source)
    private fun frame(value: String) = Frame(source, value, "")

    @Test fun clippedLinesExcludeEarlierAndLaterText() {
        val raw = "before\nvisible words\nafter"
        assertEquals("visible words", clipToViewport(raw, raw.length) { it in 7..19 && it != 14 })
        assertEquals("", clipToViewport(raw, raw.length) { false })
        assertNull(clipToViewport(raw, 2) { true })
    }

    @Test fun clippedEmojiRemainsAWholeCharacter() {
        assertEquals("🌍", clipToViewport("x🌍y", 4) { it == 2 })
        assertEquals("🌍", clipToViewport("x🌍y", 4) { it == 1 })
    }

    @Test fun startsAtFirstSampleAndFlagsClippedText() {
        assertNull(probe.accept(frame("visible fragment").copy(uncertainStart = true)))
        assertEquals("visible fragment", probe.text)
        assertTrue(probe.uncertain)
    }

    @Test fun normalizesWhitespaceForMatchingOnly() {
        assertEquals(" four\n\nfive", continuation("zero one two\nthree", "one  two three four\n\nfive"))
    }

    @Test fun retainsRepeatedParagraphOutsideAdjacentOverlap() {
        val repeated = "This line repeats."
        assertNull(probe.accept(frame("$repeated First distinct bridge.")))
        assertNull(probe.accept(frame("First distinct bridge.\n\nSecond distinct bridge.")))
        assertNull(probe.accept(frame("Second distinct bridge.\n\n$repeated")))
        assertEquals("$repeated First distinct bridge.\n\nSecond distinct bridge.\n\n$repeated", probe.text)
    }

    @Test fun joinsManyUnequalViewportsExactlyOnce() {
        val all = (1..600).map { "Line-$it" }
        for (start in 0..570 step 10) {
            assertNull(probe.accept(frame(all.subList(start, start + 30).joinToString(" "))))
        }
        assertEquals(all, probe.text.split(Regex("""\s+""")))
        assertEquals(58, probe.pages)
    }

    @Test fun rejectsAmbiguousOverlapAndSmallCoincidences() {
        assertNull(continuation("a b c a b c", "a b c d"))
        assertNull(continuation("a b c", "a b c d a b c e"))
        assertNull(continuation("a b c", "b c d"))
        assertNull(continuation("a b c a b c", "a b c a b c end"))
    }

    @Test fun gapStopsBeforeUnverifiedText() {
        assertNull(probe.accept(frame("a b c")))
        assertEquals("No reliable overlap", probe.accept(frame("d e f")))
        assertEquals("Stopped", probe.accept(frame("a b c d")))
        assertEquals("a b c", probe.text)
    }

    @Test fun unchangedOrContainedPageCannotAdvance() {
        assertEquals("", continuation("zero one two three", "one two three"))
        assertNull(probe.accept(frame("a b c")))
        assertEquals("No new text", probe.accept(frame("a b c")))
        assertEquals(1, probe.pages)
    }

    @Test fun sourceSwitchStopsWithoutAppending() {
        for (other in listOf(Source(8, CHATGPT), Source(7, "other"))) {
            val session = Probe(source)
            session.accept(frame("one two three"))
            assertEquals("Source changed", session.accept(frame("one two three four").copy(source = other)))
            assertEquals("one two three", session.text)
        }
    }

    @Test fun cancelClearsAndRejectsLateSamples() {
        probe.accept(frame("sample"))
        probe.cancel()
        assertEquals("", probe.text)
        assertEquals("Stopped", probe.accept(frame("late")))
        assertEquals("", probe.text)
    }

    @Test fun capsAndBlankStopSafely() {
        assertEquals("Safety limit", probe.accept(frame("x".repeat(MAX_CHARS + 1))))
        assertEquals("No eligible text", Probe(source).accept(frame("  ")))
        val session = Probe(source)
        for (i in 0..MAX_MOVES) {
            assertNull(session.accept(frame("$i ${i+1} ${i+2} ${i+3}")))
        }
        assertEquals("Safety limit", session.accept(frame("121 122 123 124")))
    }

    @Test fun recognizedRolesOnlyAndNoRawLinks() {
        assertEquals("Image omitted.", marker("android.widget.ImageView"))
        assertEquals("Graph omitted.", marker("Chart"))
        assertEquals("Table omitted.", marker("table"))
        assertEquals("Code block omitted.", marker("code block"))
        assertNull(marker("Prose about a chart"))
        assertEquals("See label  today", clean(" See label https://example.org today "))
    }

    @Test fun speechChunksReassembleWithoutBreakingSurrogates() {
        val input = "abcde🌍 word one two three ".repeat(100)
        val output = StringBuilder()
        while (output.length < input.length) {
            val end = chunkEnd(input, output.length, 6)
            assertTrue(end in output.length + 1..output.length + 6)
            assertFalse(input[end - 1].isHighSurrogate())
            output.append(input.substring(output.length, end))
        }
        assertEquals(input, output.toString())
    }

    @Test fun retainProseWhenAChildOnlyContainsTheInlineLink() {
        assertTrue(hasSurroundingProse("Open the guide before continuing.", listOf("guide")))
        assertTrue(hasSurroundingProse("Try red or blue today.", listOf("red", "blue")))
        assertFalse(hasSurroundingProse("Open the guide.", listOf("Open the", "guide")))
        assertFalse(hasSurroundingProse("red then blue", listOf("blue", "red")))
        assertFalse(hasSurroundingProse("red then blue", listOf("red", "red")))
        assertFalse(hasSurroundingProse("red then blue", listOf("red", "missing")))
    }

    @Test fun detachedClosingPunctuationIsNotAWordOrProofOfContinuity() {
        assertNull(continuation("Earlier text ) ] .", ") ] . Something else"))
        assertNull(continuation("Earlier text here ) .", "here ) . Something else"))
        assertEquals("\n\n). More", continuation("Open the example", "Open the example\n\n). More"))
        val split = "Read the full example (including all the steps\n\n)."
        val combined = "(including all the steps)."
        val tail = "\n\nThen open the guide\n\n)."
        assertEquals(tail, continuation(split, combined + tail))
        assertEquals(tail, continuation(combined, "(including all the steps\n\n)\n\n." + tail))
    }
}
