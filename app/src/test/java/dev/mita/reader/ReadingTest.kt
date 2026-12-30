package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class ReadingTest {
    private val reading = Reading("First line. Next phrase.\n\nSecond\n\nLast", 1f)

    @Test fun remembersRelativeSpeedsAndDefaultsToOne() {
        assertEquals(listOf("1×", "1.25×", "1.5×", "2×"), speeds.map { it.label() })
        assertEquals(1f, DEFAULT_SPEED)
        for (value in speeds) assertEquals(value, Reading("One", value).state.speed)
    }

    @Test fun speedAndPauseKeepPosition() {
        reading.entered(0, 0, 18)
        reading.change(playing = false)
        assertEquals(12, reading.resumeOffset())
        reading.change(speed = 1.5f)
        assertFalse(reading.state.playing)
        assertEquals(12, reading.resumeOffset())
        reading.change(playing = true)
        assertEquals(1.5f, reading.state.speed)
    }

    @Test fun oldCallbacksCannotUndoSeek() {
        reading.change(target = 2)
        reading.entered(0, 0, 7)
        assertEquals(2, reading.state.index)
        assertEquals(0, reading.resumeOffset())
        reading.change(playing = false, target = 1)
        reading.entered(reading.generation, 2, 1)
        assertEquals(1, reading.state.index)
    }

    @Test fun clampsTargetsAndRejectsUnknownSpeeds() {
        reading.change(target = 100, speed = 5f)
        assertEquals(PlayerState(2, 3, true, 1f), reading.state)
        reading.change(target = -5)
        assertEquals(0, reading.state.index)
        assertEquals(1f, Reading("One", Float.NaN).state.speed)
    }
}
