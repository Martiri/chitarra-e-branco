package it.franco.canzoniere

import it.franco.canzoniere.util.ChordDiagramProvider
import it.franco.canzoniere.util.ChordFetcherService
import it.franco.canzoniere.util.HarmonicLyricsAligner
import it.franco.canzoniere.util.ItalianChordConverter
import org.jsoup.Jsoup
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

    @Test
    fun snapChordToSyllableRespectsRepeatMarkersAndApostrophes() {
        val repeatLine = "(2v.) mar e cielo"
        val snappedRepeat = HarmonicLyricsAligner.snapChordToSyllable(repeatLine, 2)
        assertTrue("Chord must not land inside (2v.): $snappedRepeat", snappedRepeat >= 6)

        val apostropheLine = "c'è una luce"
        val snappedApos = HarmonicLyricsAligner.snapChordToSyllable(apostropheLine, 2)
        assertEquals(0, snappedApos)
    }

    @Test
    fun associateProgressionWithLrcAndPlainLyrics() {
        val lrc = """
            [00:10.00] Seguir con gli occhi un airone sopra il fiume
            [00:16.00] e poi ritrovarsi a volare
        """.trimIndent()
        val result = HarmonicLyricsAligner.associateProgressionWithLyrics(
            lyricsOrLrc = lrc,
            verseChords = listOf("Do", "Sol", "Lam", "Fa"),
            bpm = 100,
            timeSignature = "4/4"
        )
        assertTrue(result.contains("[Do]"))
        assertTrue(result.replace(Regex("\\[[^\\]]+]"), "").contains("Seguir con gli occhi"))
        assertTrue(!result.contains("[00:10.00]"))
    }

    @Test
    fun extractFromDocumentSupportsAccordiESpartitiAndCifraClub() {
        val accordiHtml = """
            <html><body><pre><div class="chiave">
            Do          Sol
            Nel blu dipinto di blu
            Lam         Fa
            felice di stare lassù
            Do          Sol
            e volavo volavo felice più in alto del sole
            </div></pre></body></html>
        """.trimIndent()
        val doc1 = Jsoup.parse(accordiHtml, "https://www.accordiespartiti.it/test")
        val extracted1 = ChordFetcherService.extractFromDocument(doc1)
        assertNotNull(extracted1)
        assertTrue(extracted1!!.replace(Regex("\\[[^\\]]+]"), "").contains("Nel blu dipinto di blu"))

        val cifraHtml = """
            <html><body><article data-chord-container="true"><pre data-chord-content="true">
            <div>C           G</div>
            <div>Felicità è un bicchiere di vino</div>
            <div>Am          F</div>
            <div>con un panino, la felicità</div>
            <div>C           G</div>
            <div>Felicità è lasciarsi andare</div>
            </pre></article></body></html>
        """.trimIndent()
        val doc2 = Jsoup.parse(cifraHtml, "https://www.cifraclub.com/test")
        val extracted2 = ChordFetcherService.extractFromDocument(doc2)
        assertNotNull(extracted2)
        assertTrue(extracted2!!.replace(Regex("\\[[^\\]]+]"), "").contains("Felicità"))
    }
}
