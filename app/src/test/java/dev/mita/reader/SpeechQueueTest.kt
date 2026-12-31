package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class SpeechQueueTest {
    private val reply = (1..120).joinToString(" ") { "Word$it" }
    private val reading = Reading(reply, 1f)
    private val queue = SpeechQueue(reading)

    @Test fun eachPresetUsesTheNewBaselineExactlyOnce() {
        val expected = listOf(1.25f, 1.5625f, 1.875f, 2.5f)
        val rates = speeds.map { speed ->
            SpeechQueue(Reading(reply, speed)).next(4000)!!.engineRate
        }
        assertEquals(expected, rates)
    }

    @Test fun continuousRateTapsKeepAdvancingEvenWithoutWordCallbacks() {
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

    @Test fun newestRateWinsAtNextSubmissionAndPrefetchNeverReplays() {
        val part = queue.next(4000)!!
        queue.mark(part.id, 10)
        reading.change(speed = 1.25f)
        reading.change(speed = 2f)
        assertFalse(queue.nearEnd())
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
}
