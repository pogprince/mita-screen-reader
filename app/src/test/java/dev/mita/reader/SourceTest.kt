package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class SourceTest {
    @Test fun optInAndProtectedSurfaces() {
        assertTrue(eligible(CHATGPT, false))
        for (id in listOf("com.android.chrome", "com.google.android.gm", "com.twitter.android", "new.reader")) {
            assertFalse(eligible(id, false))
            assertTrue(eligible(id, true))
        }
        for (id in listOf("android", "com.android.systemui", "dev.mita.reader", "com.android.settings")) {
            assertFalse(eligible(id, true))
        }
        assertTrue(masked("Account ••••1234"))
    }

    @Test fun cannotMixTwoEnabledAppsEvenWithSameWindowId() {
        val chrome = Source(5, "com.android.chrome")
        val session = Probe(chrome)
        assertNull(session.accept(Frame(chrome, "a public article", "")))
        assertEquals("Source changed", session.accept(Frame(Source(5, CHATGPT), "a public article continued", "")))
        assertEquals("a public article", session.text)
    }

    @Test fun interruptedReadExposesOnlyTheLastCommittedSnapshot() {
        val source = Source(1, CHATGPT)
        var saved = ""
        var moved = false
        val scan = Scan(source, {
            if (moved) throw Halt("Window changed")
            Sample(Frame(source, "first page", ""), Move.SWIPE) { moved = true; true }
        }, { 0L }, {}, committed = { saved = it })
        val result = scan.run {}
        assertEquals("first page", saved)
        assertFalse(result.reachedEnd)
    }

    @Test fun endSignalIndependentOfDebugLabels() {
        val source = Source(1, CHATGPT)
        for (mode in listOf(Move.END, Move.NONE)) {
            val result = Scan(source, { Sample(Frame(source, "a paragraph", ""), mode) }, { 0L }, {}).run {}
            assertEquals(mode == Move.END, result.reachedEnd)
        }
    }
}
