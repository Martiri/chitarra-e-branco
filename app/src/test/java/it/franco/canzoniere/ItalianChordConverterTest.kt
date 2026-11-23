package it.franco.canzoniere

import it.franco.canzoniere.util.ChordDiagramProvider
import it.franco.canzoniere.util.ItalianChordConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItalianChordConverterTest {

    @Test
    fun ocrTyposNormalizeToItalian() {
        assertEquals("Lam", ItalianChordConverter.convertChordToItalian("LA-"))
        assertEquals("Mim", ItalianChordConverter.convertChordToItalian("Mlm"))
        assertEquals("Si7", ItalianChordConverter.convertChordToItalian("S17"))
        assertEquals("Sol7", ItalianChordConverter.convertChordToItalian("S0L7"))
        assertEquals("Fa#m", ItalianChordConverter.convertChordToItalian("FA#-"))
        assertEquals("Sib", ItalianChordConverter.convertChordToItalian("SIB"))
    }

    @Test
    fun englishChordsConvertToItalian() {
        assertEquals("Do", ItalianChordConverter.convertChordToItalian("C"))
        assertEquals("Lam7", ItalianChordConverter.convertChordToItalian("Am7"))
        assertEquals("Fa#m", ItalianChordConverter.convertChordToItalian("F#m"))
        assertEquals("Sib", ItalianChordConverter.convertChordToItalian("Bb"))
        assertEquals("Sol/Si", ItalianChordConverter.convertChordToItalian("G/B"))
        assertEquals("Rem", ItalianChordConverter.convertChordToItalian("Dm"))
    }

    @Test
    fun transposeMovesChordsBySemitones() {
        assertEquals("Re", ItalianChordConverter.transposeChord("Do", 2))
        assertEquals("Sol#m", ItalianChordConverter.transposeChord("Lam", -1))
        assertEquals("Mi", ItalianChordConverter.transposeChord("Re", 2))
        assertEquals(
            "[Re]Nel blu [Sim]dipinto di [Mim]blu [La7]",
            ItalianChordConverter.transposeChordPro("[Do]Nel blu [Lam]dipinto di [Rem]blu [Sol7]", 2)
        )
    }

    @Test
    fun rawTwoLineTabConvertsToAlignedItalianChordPro() {
        val raw = """
            C            G       Am          F
            When I find myself in times of trouble
        """.trimIndent()
        val converted = ItalianChordConverter.convertRawTextToItalianChordPro(raw)
        assertTrue(converted.contains("[Do]"))
        assertTrue(converted.contains("[Sol]"))
        assertTrue(converted.contains("[Lam]"))
        assertTrue(converted.contains("[Fa]"))

        val segments = ItalianChordConverter.parseChordProLine(converted)
        assertTrue(segments.any { it.chord == "Do" })
        assertTrue(segments.any { it.chord == "Lam" })
    }

    @Test
    fun accentInsensitiveSearchNormalizationWorks() {
        assertEquals("fabrizio de andre", ItalianChordConverter.normalizeSearchText("Fabrizio De André"))
        assertEquals("canoni di taize", ItalianChordConverter.normalizeSearchText("Canoni di Taizé"))
    }

    @Test
    fun chordDiagramsExistForCoreItalianChords() {
        listOf("Do", "Lam", "Sol", "Re", "Mim", "Fa", "Sib", "Fa#m", "Si7").forEach { chord ->
            assertNotNull("Expected fingering for $chord", ChordDiagramProvider.getFingering(chord))
        }
    }

    @Test
    fun multiStanzaSongPropagatesChordsToAllUnchordedLines() {
        val raw = """
            C                  G
            Prima riga della prima strofa
            Am                 F
            Seconda riga della prima strofa

            Prima riga della seconda strofa
            Seconda riga della seconda strofa
        """.trimIndent()
        val converted = ItalianChordConverter.convertRawTextToItalianChordPro(raw)
        val lyricLines = converted.lines().filter { it.isNotBlank() }
        assertEquals(4, lyricLines.size)
        lyricLines.forEach { line ->
            assertTrue("Expected chord on line: $line", line.contains("[") && line.contains("]"))
        }
        assertTrue(lyricLines[2].contains("[Do]"))
        assertTrue(lyricLines[3].contains("[Lam]"))
    }
}
