package dev.mita.reader

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class PhrasingTest {
    @Test fun scrollMidSentenceDoesNotAddAPause() {
        val source = Source(1, CHATGPT)
        val session = Probe(source)
        session.accept(Frame(source, "Could you tell me how", ""))
        session.accept(Frame(source, "tell me how this works?\n\nAbsolutely.", ""))
        assertEquals("Could you tell me how this works?\n\nAbsolutely.", session.text)
    }

    @Test fun keepsDialogueAndClosingQuotesTogether() {
        val line = "She asked, “Really?” "
        val text = line + "He paused for a very long time."
        assertEquals(line.length, chunkEnd(text, 0, line.length + 12))
    }

    @Test fun avoidsSplittingNamesAndDecimalNumbers() {
        val intro = "Here we go. "
        val text = intro + "Dr. Jones paid 2.50 for the ticket."
        assertEquals(intro.length, chunkEnd(text, 0, intro.length + 22))
    }

    @Test fun prefersParagraphBoundaryNearEnd() {
        val first = "The sky had already turned dark.\n\n"
        val text = first + "She ran. The sound grew even louder."
        assertEquals(first.length, chunkEnd(text, 0, first.length + 15))
    }

    @Test fun fallsBackToClauseForLongSentence() {
        val clause = "If you are interested, "
        val text = clause + "we could take a walk together"
        assertEquals(clause.length, chunkEnd(text, 0, clause.length + 10))
    }

    @Test fun preservesAllCharactersAndOrderAcrossLongReply() {
        val text = "“Are we there yet?” she asked.\n\nYes, we made it! 🌍 ".repeat(400)
        val parts = mutableListOf<String>()
        var offset = 0
        while (offset < text.length) {
            val end = chunkEnd(text, offset, 1200)
            assertTrue(end in offset + 1..offset + 1200)
            parts.add(text.substring(offset, end))
            offset = end
        }
        assertEquals(text, parts.joinToString(""))
        assertTrue(parts.dropLast(1).all { it.endsWith("\n\n") })
    }

    private val base = VoiceOption("base", Locale.US, 300, network = false, installed = true)

    @Test fun neverChoosesNetworkMissingOrNonEnglishVoice() {
        val unsafe = listOf(base.copy(network = true), base.copy(installed = false),
            base.copy(locale = Locale.FRENCH))
        assertTrue(offlineChoices(unsafe, "base", Locale.US).isEmpty())
    }

    @Test fun ranksQualityThenEnginePreferenceThenRegion() {
        val preferred = base.copy(name = "preferred", locale = Locale.CANADA)
        val high = base.copy(name = "high", quality = 500)
        val uk = base.copy(name = "uk", locale = Locale.UK)
        assertEquals(listOf(high, preferred, uk, base),
            offlineChoices(listOf(base, preferred, high, uk), "preferred", Locale.UK))
    }
}
