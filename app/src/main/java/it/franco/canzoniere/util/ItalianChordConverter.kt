package it.franco.canzoniere.util

import java.text.Normalizer
import java.util.Locale

data class ChordLyricSegment(
    val chord: String?,
    val lyric: String,
)

object ItalianChordConverter {

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val CHROMATIC_SHARP = listOf(
        "Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"
    )
    private val CHROMATIC_FLAT = listOf(
        "Do", "Reb", "Re", "Mib", "Mi", "Fa", "Solb", "Sol", "Lab", "La", "Sib", "Si"
    )

    private val ROOT_TO_INDEX = mapOf(
        "do" to 0, "do#" to 1, "reb" to 1,
        "re" to 2, "re#" to 3, "mib" to 3,
        "mi" to 4, "fab" to 4, "mi#" to 5,
        "fa" to 5, "fa#" to 6, "solb" to 6,
        "sol" to 7, "sol#" to 8, "lab" to 8,
        "la" to 9, "la#" to 10, "sib" to 10,
        "si" to 11, "dob" to 11, "si#" to 0
    )

    private val OCR_FIXES = mapOf(
        "MLM" to "Mim",
        "MIM" to "Mim",
        "ML-" to "Mim",
        "S17" to "Si7",
        "SL7" to "Si7",
        "S1" to "Si",
        "S0L" to "Sol",
        "S0L7" to "Sol7",
        "FA#-" to "Fa#m",
        "DO#-" to "Do#m",
        "SOL#-" to "Sol#m",
        "RE#-" to "Re#m",
        "LA#-" to "La#m"
    )

    private val EN_TO_IT = listOf(
        "C#" to "Do#", "Db" to "Reb", "D#" to "Re#", "Eb" to "Mib",
        "F#" to "Fa#", "Gb" to "Solb", "G#" to "Sol#", "Ab" to "Lab",
        "A#" to "La#", "Bb" to "Sib",
        "C" to "Do", "D" to "Re", "E" to "Mi", "F" to "Fa",
        "G" to "Sol", "A" to "La", "B" to "Si"
    )

    private val IT_CANONICAL_ROOTS = mapOf(
        "DO" to "Do", "RE" to "Re", "MI" to "Mi", "FA" to "Fa",
        "SOL" to "Sol", "LA" to "La", "SI" to "Si"
    )

    private val IT_PART_REGEX = Regex("^(SOL|DO|RE|MI|FA|LA|SI)([#bB]?)(.*)$", RegexOption.IGNORE_CASE)
    private val EN_PART_REGEX = Regex("^([A-G][#b]?)(.*)$")
    private val CHORD_TOKEN_REGEX = Regex(
        """^([/(]?(?:(?:DO|RE|MI|FA|SOL|S0L|LA|SI|ML|S1|SL)[#bB]?(?:m|M|min|maj|dim|aug|sus|add|-)?\d*(?:sus\d|add\d|maj\d|dim\d?)?(?:\+|°)?|[A-G][#b]?(?:m|M|min|maj|dim|aug|sus|add|-)?\d*(?:sus\d|add\d|maj\d|dim\d?)?(?:\+|°)?)(?:/(?:(?:DO|RE|MI|FA|SOL|LA|SI)[#bB]?|[A-G][#b]?))?\)?)$""",
        RegexOption.IGNORE_CASE
    )
    private val CHORDPRO_TAG_REGEX = Regex("\\[([^\\]]+)]")
    private val UG_CH_TAG_REGEX = Regex("\\[ch]([^\\[]+)\\[/ch]", RegexOption.IGNORE_CASE)

    fun normalizeSearchText(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val noAccents = DIACRITICS_REGEX.replace(decomposed, "")
        return NON_ALNUM_REGEX.replace(noAccents.lowercase(Locale.ROOT), " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun normalizeSinglePart(part: String): String {
        val raw0 = part.trim()
        if (raw0.isEmpty()) return raw0
        val upper0 = raw0.uppercase(Locale.ROOT)
        OCR_FIXES[upper0]?.let { return it }

        val raw = when {
            upper0.startsWith("ML") -> "Mi" + raw0.substring(2)
            upper0.startsWith("S1") -> "Si" + raw0.substring(2)
            upper0.startsWith("S0L") -> "Sol" + raw0.substring(3)
            else -> raw0
        }

        val itMatch = IT_PART_REGEX.matchEntire(raw)
        if (itMatch != null) {
            val rootUp = itMatch.groupValues[1].uppercase(Locale.ROOT)
            val accRaw = itMatch.groupValues[2]
            val acc = if (accRaw.equals("B", ignoreCase = true)) "b" else accRaw
            var rest = itMatch.groupValues[3]
            if (rest.startsWith("-")) {
                rest = "m" + rest.substring(1)
            } else if (rest.lowercase(Locale.ROOT).startsWith("min")) {
                rest = "m" + rest.substring(3)
            } else if (rest.lowercase(Locale.ROOT).startsWith("maj")) {
                rest = "maj" + rest.substring(3)
            } else if (rest.startsWith("M") && (rest.length == 1 || rest.substring(1).all { it.isDigit() })) {
                rest = "m" + rest.substring(1)
            }
            return "${IT_CANONICAL_ROOTS[rootUp]}$acc$rest"
        }

        val enMatch = EN_PART_REGEX.matchEntire(raw)
        if (enMatch != null) {
            val enRoot = enMatch.groupValues[1]
            var rest = enMatch.groupValues[2]
            val itRoot = EN_TO_IT.firstOrNull { it.first == enRoot }?.second ?: enRoot
            if (rest.startsWith("-")) {
                rest = "m" + rest.substring(1)
            } else if (rest.startsWith("min")) {
                rest = "m" + rest.substring(3)
            }
            return "$itRoot$rest"
        }

        return raw
    }

    fun convertChordToItalian(chord: String): String {
        var t = chord.trim()
        if (t.isEmpty()) return t
        var prefix = ""
        var suffix = ""
        if (t.startsWith("(")) {
            prefix = "("
            t = t.substring(1)
        }
        if (t.endsWith(")")) {
            suffix = ")"
            t = t.dropLast(1)
        }
        if (t.startsWith("/")) {
            return "$prefix/${normalizeSinglePart(t.substring(1))}$suffix"
        }
        val slashIdx = t.indexOf('/')
        if (slashIdx > 0) {
            val left = normalizeSinglePart(t.substring(0, slashIdx))
            val right = normalizeSinglePart(t.substring(slashIdx + 1))
            return "$prefix$left/$right$suffix"
        }
        return "$prefix${normalizeSinglePart(t)}$suffix"
    }

    private fun transposeSinglePart(part: String, semitones: Int, preferFlat: Boolean): String {
        val itChord = normalizeSinglePart(part)
        val m = IT_PART_REGEX.matchEntire(itChord) ?: return itChord
        val rootKey = (m.groupValues[1] + m.groupValues[2]).lowercase(Locale.ROOT)
        val rest = m.groupValues[3]
        val idx = ROOT_TO_INDEX[rootKey] ?: return itChord
        val targetIdx = ((idx + semitones) % 12 + 12) % 12
        val table = if (preferFlat) CHROMATIC_FLAT else CHROMATIC_SHARP
        return "${table[targetIdx]}$rest"
    }

    fun transposeChord(chord: String, semitones: Int): String {
        val normalized = convertChordToItalian(chord)
        if (semitones % 12 == 0) return normalized
        var t = normalized
        var prefix = ""
        var suffix = ""
        if (t.startsWith("(")) {
            prefix = "("
            t = t.substring(1)
        }
        if (t.endsWith(")")) {
            suffix = ")"
            t = t.dropLast(1)
        }
        val preferFlat = ((semitones % 12 + 12) % 12) in setOf(5, 10, 3, 8, 1)
        if (t.startsWith("/")) {
            return "$prefix/${transposeSinglePart(t.substring(1), semitones, preferFlat)}$suffix"
        }
        val slashIdx = t.indexOf('/')
        if (slashIdx > 0) {
            val left = transposeSinglePart(t.substring(0, slashIdx), semitones, preferFlat)
            val right = transposeSinglePart(t.substring(slashIdx + 1), semitones, preferFlat)
            return "$prefix$left/$right$suffix"
        }
        return "$prefix${transposeSinglePart(t, semitones, preferFlat)}$suffix"
    }

    fun transposeChordPro(chordProText: String, semitones: Int): String {
        if (semitones % 12 == 0) return chordProText
        return CHORDPRO_TAG_REGEX.replace(chordProText) { match ->
            "[${transposeChord(match.groupValues[1], semitones)}]"
        }
    }

    fun extractUniqueChords(chordProText: String): List<String> {
        return CHORDPRO_TAG_REGEX.findAll(chordProText)
            .map { convertChordToItalian(it.groupValues[1]) }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    /**
     * Suggests the best capo fret (1..7) to maximize open guitar chords
     * (Do, Sol, Re, La, Mi, Lam, Mim, Rem).
     */
    fun suggestCapo(chordProText: String, currentTranspose: Int): String? {
        val transposed = transposeChordPro(chordProText, currentTranspose)
        val chords = CHORDPRO_TAG_REGEX.findAll(transposed).map { it.groupValues[1] }.toList()
        if (chords.isEmpty()) return null

        val easyOpen = setOf("Do", "Do7", "Sol", "Sol7", "Re", "Re7", "Rem", "La", "La7", "Lam", "Lam7", "Mi", "Mi7", "Mim", "Mim7")
        fun easyScore(list: List<String>): Int = list.count { ch ->
            val clean = ch.substringBefore("/").trim('(', ')')
            clean in easyOpen
        }

        val baseScore = easyScore(chords)
        if (baseScore == chords.size) return "Capotasto non necessario (accordi aperti)"

        var bestCapo = 0
        var bestScore = baseScore
        for (capo in 1..7) {
            val shapes = chords.map { transposeChord(it, -capo) }
            val sc = easyScore(shapes)
            if (sc > bestScore) {
                bestScore = sc
                bestCapo = capo
            }
        }
        return if (bestCapo > 0) {
            val roman = when (bestCapo) {
                1 -> "I"
                2 -> "II"
                3 -> "III"
                4 -> "IV"
                5 -> "V"
                6 -> "VI"
                7 -> "VII"
                else -> bestCapo.toString()
            }
            "Capotasto al $roman tasto (posizioni facili)"
        } else {
            null
        }
    }

    fun isChordToken(tok: String): Boolean {
        val clean = tok.trim().trim(',', '.', ';', ':')
        if (clean.isEmpty()) return false
        if (clean in setOf("la", "si", "do", "re", "mi", "fa", "sol", "a", "e", "di", "da", "in", "il", "lo", "le", "gli", "un")) {
            return false
        }
        if (clean.uppercase(Locale.ROOT) in OCR_FIXES) return true
        return CHORD_TOKEN_REGEX.matches(clean)
    }

    fun isChordLine(line: String): Boolean {
        val stripped = line.trim().replace(Regex("\\s*/\\s*"), "/")
        if (stripped.isEmpty()) return false
        val cleaned = stripped
            .replace(Regex("\\(\\s*x\\s*\\d+\\s*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(Intro|Rit|Outro|Strum|Stacco|Bridge|Strofa|Verse|Chorus)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
        val tokens = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        val chordCount = tokens.count { isChordToken(it) }
        if (chordCount == tokens.size) {
            if (tokens.size == 1) {
                val t = tokens[0]
                return t.all { !it.isLetter() || it.isUpperCase() } || t.length >= 3 ||
                    t.any { it in "#b-7469m/" } ||
                    t in setOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si")
            }
            return true
        }
        return chordCount >= 2 && chordCount.toFloat() / tokens.size >= 0.72f
    }

    fun mergeChordAndLyricLines(chordLine: String, lyricLine: String): String {
        val fixedChordLine = chordLine.replace(
            Regex("\\b(DO|RE|MI|FA|SOL|LA|SI|C|D|E|F|G|A|B)([#bB]?[-mM]?)\\s+(7|9|4|maj7|sus4)\\b", RegexOption.IGNORE_CASE),
            "$1$2$3"
        )
        val matches = Regex("\\S+").findAll(fixedChordLine).toList()
        val placements = mutableListOf<Pair<Int, String>>()
        val prefix = StringBuilder()

        for (m in matches) {
            val tok = m.value
            if (Regex("^(Intro|Rit|Outro|Strum|Stacco):?$", RegexOption.IGNORE_CASE).matches(tok)) {
                prefix.append(tok).append(' ')
            } else if (isChordToken(tok)) {
                placements.add(m.range.first to convertChordToItalian(tok))
            } else {
                prefix.append(tok).append(' ')
            }
        }
        if (placements.isEmpty()) return lyricLine

        val out = StringBuilder()
        var lyricIdx = 0
        for ((pos, chord) in placements) {
            val target = pos.coerceAtMost(lyricLine.length)
            if (target > lyricIdx) {
                out.append(lyricLine, lyricIdx, target)
                lyricIdx = target
            }
            out.append('[').append(chord).append(']')
        }
        if (lyricIdx < lyricLine.length) {
            out.append(lyricLine, lyricIdx, lyricLine.length)
        }
        val merged = out.toString().replace("][", "] [")
        return (prefix.toString() + merged).trim()
    }

    /**
     * Converts raw copied text from Ultimate Guitar, Chordify, Accordi e Spartiti,
     * or raw ChordPro (English or Italian) into clean normalized Italian ChordPro.
     */
    fun convertRawTextToItalianChordPro(rawText: String): String {
        val normalizedNewlines = rawText.replace("\r\n", "\n").replace("\r", "\n")
        // Handle UG [ch]Am[/ch] tags directly
        val ugConverted = UG_CH_TAG_REGEX.replace(normalizedNewlines) { m ->
            "[${convertChordToItalian(m.groupValues[1])}]"
        }
        // If text already contains [Chord] markers, normalize each chord inside brackets
        val existingBracketCount = CHORDPRO_TAG_REGEX.findAll(ugConverted).count()
        val lines = ugConverted.lines()
        if (existingBracketCount >= 3 && lines.none { isChordLine(it) }) {
            return CHORDPRO_TAG_REGEX.replace(ugConverted) { m ->
                "[${convertChordToItalian(m.groupValues[1])}]"
            }.trim()
        }

        val out = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val curr = lines[i].trimEnd()
            if (curr.isBlank()) {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("")
                i++
                continue
            }
            if (isChordLine(curr)) {
                if (i + 1 < lines.size && lines[i + 1].isNotBlank() && !isChordLine(lines[i + 1])) {
                    out.add(mergeChordAndLyricLines(curr, lines[i + 1].trimEnd()))
                    i += 2
                    continue
                } else {
                    val formatted = curr.trim().split(Regex("\\s+")).joinToString(" ") { tok ->
                        if (isChordToken(tok)) "[${convertChordToItalian(tok)}]" else tok
                    }
                    out.add(formatted)
                    i++
                    continue
                }
            }
            // Also normalize any inline [chords] on lyric lines
            val lineOut = CHORDPRO_TAG_REGEX.replace(curr.trim()) { m ->
                "[${convertChordToItalian(m.groupValues[1])}]"
            }
            out.add(lineOut)
            i++
        }
        return out.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /**
     * Parses a single ChordPro line into aligned (chord, lyric) syllable/word segments
     * so Compose renders chords directly above their target syllables.
     */
    fun parseChordProLine(line: String): List<ChordLyricSegment> {
        if (line.isBlank()) return emptyList()
        val matches = CHORDPRO_TAG_REGEX.findAll(line).toList()
        if (matches.isEmpty()) {
            return listOf(ChordLyricSegment(chord = null, lyric = line))
        }
        val segments = mutableListOf<ChordLyricSegment>()
        var cursor = 0
        for (idx in matches.indices) {
            val m = matches[idx]
            if (m.range.first > cursor) {
                val preText = line.substring(cursor, m.range.first)
                if (preText.isNotEmpty()) {
                    segments.add(ChordLyricSegment(chord = null, lyric = preText))
                }
            }
            val chord = convertChordToItalian(m.groupValues[1])
            val nextStart = if (idx + 1 < matches.size) matches[idx + 1].range.first else line.length
            val lyricSlice = if (m.range.last + 1 <= nextStart) {
                line.substring(m.range.last + 1, nextStart)
            } else ""
            segments.add(ChordLyricSegment(chord = chord, lyric = lyricSlice))
            cursor = nextStart
        }
        return segments
    }
}
