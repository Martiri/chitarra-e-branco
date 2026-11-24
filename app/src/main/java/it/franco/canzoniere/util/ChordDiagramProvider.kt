package it.franco.canzoniere.util

import androidx.compose.runtime.Immutable

/**
 * Guitar chord diagram fingering data for Italian chord names.
 * frets: 6 strings from Low E (6th) to High E (1st); -1 = muted (X), 0 = open (O), >0 = fret number.
 */
@Immutable
data class ChordFingering(
    val name: String,
    val frets: List<Int>,
    val startFret: Int = 1,
    val barreFret: Int? = null,
)

object ChordDiagramProvider {

    private val ENHARMONIC_EQUIV = mapOf(
        "Reb" to "Do#", "Rebm" to "Do#m", "Reb7" to "Do#7",
        "Re#" to "Mib", "Re#m" to "Mibm", "Re#7" to "Mib7",
        "Solb" to "Fa#", "Solbm" to "Fa#m", "Solb7" to "Fa#7",
        "Lab" to "Sol#", "Labm" to "Sol#m", "Lab7" to "Sol#7",
        "La#" to "Sib", "La#m" to "Sibm", "La#7" to "Sib7",
    )

    private val CHORDS = mapOf(
        // DO
        "Do" to ChordFingering("Do", listOf(-1, 3, 2, 0, 1, 0)),
        "Do7" to ChordFingering("Do7", listOf(-1, 3, 2, 3, 1, 0)),
        "Domaj7" to ChordFingering("Domaj7", listOf(-1, 3, 2, 0, 0, 0)),
        "Doadd9" to ChordFingering("Doadd9", listOf(-1, 3, 2, 0, 3, 0)),
        "Dom" to ChordFingering("Dom", listOf(-1, 3, 5, 5, 4, 3), startFret = 3, barreFret = 3),
        "Do#" to ChordFingering("Do#", listOf(-1, 4, 6, 6, 6, 4), startFret = 4, barreFret = 4),
        "Do#m" to ChordFingering("Do#m", listOf(-1, 4, 6, 6, 5, 4), startFret = 4, barreFret = 4),
        "Do#7" to ChordFingering("Do#7", listOf(-1, 4, 6, 4, 6, 4), startFret = 4, barreFret = 4),
        // RE
        "Re" to ChordFingering("Re", listOf(-1, -1, 0, 2, 3, 2)),
        "Re7" to ChordFingering("Re7", listOf(-1, -1, 0, 2, 1, 2)),
        "Remaj7" to ChordFingering("Remaj7", listOf(-1, -1, 0, 2, 2, 2)),
        "Re4" to ChordFingering("Re4", listOf(-1, -1, 0, 2, 3, 3)),
        "Resus4" to ChordFingering("Resus4", listOf(-1, -1, 0, 2, 3, 3)),
        "Resus2" to ChordFingering("Resus2", listOf(-1, -1, 0, 2, 3, 0)),
        "Rem" to ChordFingering("Rem", listOf(-1, -1, 0, 2, 3, 1)),
        "Rem7" to ChordFingering("Rem7", listOf(-1, -1, 0, 2, 1, 1)),
        "Mib" to ChordFingering("Mib", listOf(-1, 6, 8, 8, 8, 6), startFret = 6, barreFret = 6),
        "Mibm" to ChordFingering("Mibm", listOf(-1, 6, 8, 8, 7, 6), startFret = 6, barreFret = 6),
        // MI
        "Mi" to ChordFingering("Mi", listOf(0, 2, 2, 1, 0, 0)),
        "Mi7" to ChordFingering("Mi7", listOf(0, 2, 0, 1, 0, 0)),
        "Mi4" to ChordFingering("Mi4", listOf(0, 2, 2, 2, 0, 0)),
        "Misus4" to ChordFingering("Misus4", listOf(0, 2, 2, 2, 0, 0)),
        "Mim" to ChordFingering("Mim", listOf(0, 2, 2, 0, 0, 0)),
        "Mim7" to ChordFingering("Mim7", listOf(0, 2, 2, 0, 3, 0)),
        // FA
        "Fa" to ChordFingering("Fa", listOf(1, 3, 3, 2, 1, 1), barreFret = 1),
        "Fa7" to ChordFingering("Fa7", listOf(1, 3, 1, 2, 1, 1), barreFret = 1),
        "Famaj7" to ChordFingering("Famaj7", listOf(-1, -1, 3, 2, 1, 0)),
        "Fam" to ChordFingering("Fam", listOf(1, 3, 3, 1, 1, 1), barreFret = 1),
        "Fam7" to ChordFingering("Fam7", listOf(1, 3, 1, 1, 1, 1), barreFret = 1),
        "Fa#" to ChordFingering("Fa#", listOf(2, 4, 4, 3, 2, 2), startFret = 2, barreFret = 2),
        "Fa#7" to ChordFingering("Fa#7", listOf(2, 4, 2, 3, 2, 2), startFret = 2, barreFret = 2),
        "Fa#m" to ChordFingering("Fa#m", listOf(2, 4, 4, 2, 2, 2), startFret = 2, barreFret = 2),
        "Fa#m7" to ChordFingering("Fa#m7", listOf(2, 4, 2, 2, 2, 2), startFret = 2, barreFret = 2),
        // SOL
        "Sol" to ChordFingering("Sol", listOf(3, 2, 0, 0, 0, 3)),
        "Sol7" to ChordFingering("Sol7", listOf(3, 2, 0, 0, 0, 1)),
        "Solmaj7" to ChordFingering("Solmaj7", listOf(3, 2, 0, 0, 0, 2)),
        "Sol4" to ChordFingering("Sol4", listOf(3, 3, 0, 0, 1, 3)),
        "Solm" to ChordFingering("Solm", listOf(3, 5, 5, 3, 3, 3), startFret = 3, barreFret = 3),
        "Solm7" to ChordFingering("Solm7", listOf(3, 5, 3, 3, 3, 3), startFret = 3, barreFret = 3),
        "Sol#" to ChordFingering("Sol#", listOf(4, 6, 6, 5, 4, 4), startFret = 4, barreFret = 4),
        "Sol#m" to ChordFingering("Sol#m", listOf(4, 6, 6, 4, 4, 4), startFret = 4, barreFret = 4),
        // LA
        "La" to ChordFingering("La", listOf(-1, 0, 2, 2, 2, 0)),
        "La7" to ChordFingering("La7", listOf(-1, 0, 2, 0, 2, 0)),
        "Lamaj7" to ChordFingering("Lamaj7", listOf(-1, 0, 2, 1, 2, 0)),
        "La4" to ChordFingering("La4", listOf(-1, 0, 2, 2, 3, 0)),
        "Lasus4" to ChordFingering("Lasus4", listOf(-1, 0, 2, 2, 3, 0)),
        "La7sus4" to ChordFingering("La7sus4", listOf(-1, 0, 2, 0, 3, 0)),
        "Lam" to ChordFingering("Lam", listOf(-1, 0, 2, 2, 1, 0)),
        "Lam7" to ChordFingering("Lam7", listOf(-1, 0, 2, 0, 1, 0)),
        // SI
        "Sib" to ChordFingering("Sib", listOf(-1, 1, 3, 3, 3, 1), barreFret = 1),
        "Sib7" to ChordFingering("Sib7", listOf(-1, 1, 3, 1, 3, 1), barreFret = 1),
        "Sibm" to ChordFingering("Sibm", listOf(-1, 1, 3, 3, 2, 1), barreFret = 1),
        "Si" to ChordFingering("Si", listOf(-1, 2, 4, 4, 4, 2), startFret = 2, barreFret = 2),
        "Si7" to ChordFingering("Si7", listOf(-1, 2, 1, 2, 0, 2)),
        "Sim" to ChordFingering("Sim", listOf(-1, 2, 4, 4, 3, 2), startFret = 2, barreFret = 2),
        "Sim7" to ChordFingering("Sim7", listOf(-1, 2, 4, 2, 3, 2), startFret = 2, barreFret = 2),
    )

    fun getFingering(chordName: String): ChordFingering? {
        val base = ItalianChordConverter.convertChordToItalian(chordName)
            .substringBefore("/")
            .trim('(', ')')
        CHORDS[base]?.let { return it }
        ENHARMONIC_EQUIV[base]?.let { eq -> CHORDS[eq]?.let { return it.copy(name = base) } }
        // Fallback stripping extension like add9 / sus2 / 9
        val simplified = base.replace(Regex("(add\\d|sus\\d|maj\\d|\\d+)$"), "")
        CHORDS[simplified]?.let { return it.copy(name = base) }
        ENHARMONIC_EQUIV[simplified]?.let { eq -> CHORDS[eq]?.let { return it.copy(name = base) } }
        return null
    }
}
