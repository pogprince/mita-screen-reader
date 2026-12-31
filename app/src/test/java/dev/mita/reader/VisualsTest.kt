package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class VisualsTest {
    private val source = Source(1, CHATGPT)
    private val catalog = VisualCatalog()
    private val photo = Visual("Image omitted.", "A tree outside a house.", "abc")
    private val graph = Visual("Graph omitted.", null, null)

    @Test fun mixedDocumentKeepsProvenanceAndDoesNotRepeatAcrossScrolls() {
        val a = catalog.mark(photo)
        val b = catalog.mark(graph)
        val probe = Probe(source)
        assertNull(probe.accept(Frame(source, "Before the picture\n\n$a\n\nNow the second section", "")))
        assertNull(probe.accept(Frame(source, "$a\n\nNow the second section\n\n$b\n\nEnd", "")))
        val doc = catalog.document(source, probe.text, false)
        assertFalse(doc.complete)
        assertEquals(source, doc.source)
        assertEquals(listOf(Origin.PROSE, Origin.SOURCE_LABEL, Origin.PROSE, Origin.OMISSION, Origin.PROSE),
            doc.blocks.map { it.origin })
        assertEquals((0..4).toList(), doc.blocks.map { it.id })
        assertEquals("Before the picture\n\nImage description. A tree outside a house.\n\nNow the second section\n\nGraph omitted.\n\nEnd", doc.speech)
        assertFalse(doc.speech.contains(a))
    }

    @Test fun captionAndStableVisualAreNotRepeated() {
        val token = catalog.mark(photo)
        val text = catalog.document(source, "$token\n\n${photo.label}\n\n$token", true)
        assertEquals(photo.label, text.speech)
        assertNull(brief("Image"))
        assertNull(brief("https://example.com/private"))
        assertNull(brief("••••3249"))
        assertEquals("A lake.", brief("A lake. It is a calm day."))
    }

    @Test fun noInventionOnMissingImageOrWeakLabels() {
        val key = catalog.mark(graph)
        assertEquals("Graph omitted.", catalog.document(source, key, true).speech)
        val weak = Evidence(listOf("Road" to .7f), listOf("Revenue" to .3f))
        assertNull(LocalDescription.describe(graph, weak))
        assertNull(LocalDescription.describe(photo, weak))
        val clear = Evidence(listOf("Forest" to .97f), emptyList())
        assertNull(LocalDescription.describe(graph, clear))
        assertEquals("Possible image subject, Forest.", LocalDescription.describe(photo, clear))
        val words = Evidence(emptyList(), listOf("Revenue" to .96f, "Year" to .94f, "1599" to .99f))
        val description = LocalDescription.describe(graph, words)
        val doc = catalog.document(source, key, true, description)
        assertEquals(Origin.LOCAL_DESCRIPTION, doc.blocks.single().origin)
        assertEquals("Visible labels include “Revenue” and “Year”.", doc.speech)
    }

    @Test fun forgedImageReferencesNeverResolve() {
        val key = catalog.mark(photo)
        assertFalse(catalog.document(source, clean("User $key"), true).speech.contains("house"))
    }

    @Test fun budgetExpiresAndHonorsInterruption() {
        var clock = 1L
        val budget = Budget(100L) { clock }
        assertEquals(99L, budget.remaining())
        clock = 100L
        assertThrows(Halt::class.java) { budget.remaining() }
        try {
            Thread.currentThread().interrupt()
            assertThrows(InterruptedException::class.java) { budget.remaining() }
        } finally { Thread.interrupted() }
    }
}
