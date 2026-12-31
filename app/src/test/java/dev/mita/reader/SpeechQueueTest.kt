package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class SpeechQueueTest {
    private val reply = (1..360).joinToString(" ") { "Word$it" }
    private val reading = Reading(reply, 1f)
    private val queue = SpeechQueue(reading)

    @Test fun eachPresetUsesTheNewBaselineExactlyOnce() {
        val expected = listOf(1.25f, 1.5625f, 1.875f, 2.5f)
        val rates = speeds.map { speed ->
            SpeechQueue(Reading(reply, speed)).next(4000)!!.engineRate
        }
        assertEquals(expected, rates)
    }

    @Test fun continuousRateTapsKeepAdvancing() {
        val spoken = StringBuilder()
        var taps = 0
        while (!queue.finished) {
            val part = requireNotNull(queue.next(4000))
            assertTrue(queue.mark(part.id, 0))
            assertEquals(spoken.length, part.start)
            assertEquals(reading.state.speed * 1.25f, part.engineRate)
            repeat(17) {
                reading.change(speed = speeds[++taps % speeds.size])
                assertTrue(queue.contains(part.id))
                assertNull(queue.next(4000))
            }
            assertTrue(queue.mark(part.id, 1))
            assertEquals(part.start + 1, reading.offset)
            spoken.append(part.text)
            assertTrue(queue.complete(part.id))
            assertFalse(queue.complete(part.id))
        }
        assertTrue(taps > 100)
        assertEquals(reply, spoken.toString())
    }

    @Test fun normalSentencesFlowPastTheOldCutoffWithPunctuationIntact() {
        val question = "“Have you ever noticed how much easier a story is to follow when the narrator lets the whole thought finish, even after a comma?” "
        val answer = "Yes! It's much easier."
        val parts = SpeechQueue(Reading(question + answer, 1f))
        val first = parts.next(4000)!!
        assertEquals(question, first.text)
        parts.complete(first.id)
        assertEquals(answer, parts.next(4000)!!.text)
    }

    @Test fun anEngineWithoutWordCallbacksGetsOnlyOnePhraseAhead() {
        val parts = SpeechQueue(Reading("First.\n\nSecond.\n\nThird.\n\nLast.", 1f))
        val first = parts.next(4000)!!
        parts.mark(first.id, 0)
        assertFalse(parts.canPrefetch())
        parts.complete(first.id)
        val second = parts.next(4000)!!
        assertNull(parts.next(4000))
        parts.mark(second.id, 0)
        assertTrue(parts.canPrefetch())
        val third = parts.next(4000)!!
        assertEquals("Third.", third.text)
        assertNull(parts.next(4000))
        parts.complete(second.id)
        assertNull(parts.next(4000))
        parts.mark(third.id, 0)
        val last = parts.next(4000)!!
        assertEquals("Last.", last.text)
        parts.complete(third.id)
        parts.complete(last.id)
        assertTrue(parts.finished)
    }

    @Test fun fragmentedInlineTextFlowsTogetherAndParagraphsStaySeekable() {
        val document = Reading("Overview\n\nOpen the\n\nprivacy settings\n\n, then tap the switch\n\n.\n\nNext steps", 1f)
        assertEquals(listOf("Overview", "Open the privacy settings, then tap the switch.", "Next steps"),
            document.paragraphs)
        document.change(target = 2)
        val parts = SpeechQueue(document)
        parts.reset()
        assertEquals("Next steps", parts.next(4000)!!.text)
    }

    @Test fun smallEngineLimitsStillPreserveContent() {
        val parts = SpeechQueue(Reading(reply, 1f))
        val result = StringBuilder()
        while (!parts.finished) {
            val part = parts.next(45)!!
            assertTrue(part.text.length in 1..45)
            result.append(part.text)
            parts.complete(part.id)
        }
        assertEquals(reply, result.toString())
    }

    @Test fun newestRateWinsAtNextSubmissionAndPrefetchNeverReplays() {
        val part = queue.next(4000)!!
        queue.mark(part.id, 10)
        reading.change(speed = 1.25f)
        reading.change(speed = 2f)
        assertFalse(queue.canPrefetch())
        queue.mark(part.id, part.text.length - 5)
        val ahead = queue.next(4000)!!
        assertEquals(2.5f, ahead.engineRate)
        assertEquals(part.text.length, ahead.start)
        reading.change(speed = 1.5f)
        assertNull(queue.next(4000))
        assertTrue(queue.complete(part.id))
        assertFalse(queue.mark(part.id, 1))
        assertTrue(queue.mark(ahead.id, 0))
        assertTrue(queue.complete(ahead.id))
        val next = queue.next(4000)!!
        assertEquals(1.875f, next.engineRate)
        assertEquals(part.text.length + ahead.text.length, next.start)
    }

    @Test fun pauseAndSeekInvalidateOldPartsAndApplyNewSpeedOnResume() {
        val document = Reading("First paragraph\n\nSecond paragraph", 1f)
        val parts = SpeechQueue(document)
        val first = parts.next(4000)!!
        document.change(playing = false, target = 1)
        parts.reset()
        document.change(speed = 1.5f)
        assertNull(parts.next(4000))
        document.change(playing = true)
        parts.reset()
        val next = parts.next(4000)!!
        assertFalse(parts.complete(first.id))
        assertEquals("Second paragraph", next.text)
        assertEquals(1.875f, next.engineRate)
        assertTrue(parts.complete(next.id))
        assertTrue(parts.finished)
    }

    @Test fun neverSubmitsBracketNamesOrIsolatedPunctuation() {
        val text = ").\n\nStart (with the guide\n\n).\n\n[Second] (try).\n\n---\n\nDone\n\n."
        val parts = SpeechQueue(Reading(text, 1f))
        val spoken = mutableListOf<String>()
        while (!parts.finished) {
            val part = parts.next(4000)!!
            spoken += part.text
            parts.complete(part.id)
        }
        assertEquals(listOf("Start with the guide.", "Second try.", "Done."), spoken)
        assertTrue(speechParagraphs("( ).\n\n…\n\n)").isEmpty())
    }

    @Test fun keepsDecimalsApostrophesAndTheWordsInsideParentheses() {
        val text = "Don't pay 1.25 twice (including tax). Try red(blue)green ."
        assertEquals(listOf("Don't pay 1.25 twice including tax. Try red blue green."), speechParagraphs(text))
    }

    @Test fun punctuationBetweenChunksCannotBecomeAnUtterance() {
        val parts = SpeechQueue(Reading("Open " + "-".repeat(800) + " now", 1f))
        val spoken = mutableListOf<String>()
        while (!parts.finished) {
            val part = parts.next(50) ?: break
            assertTrue(hasWords(part.text))
            spoken += part.text.trim()
            parts.complete(part.id)
        }
        assertEquals(listOf("Open", "now"), spoken)
        assertTrue(parts.finished)
    }
}
