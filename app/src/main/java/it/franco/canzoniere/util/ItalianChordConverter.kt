package it.franco.canzoniere.util

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale

@Immutable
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
        "LA#-" to "La#m",
        "SIB/5B" to "Sib",
        "LA4/7" to "La7"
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
        """^([/(]?(?:(?:DO|RE|MI|FA|SOL|S0L|LA|SI|ML|S1|SL)[#bB]?(?:m|M|min|maj|dim|aug|sus|add|-)?\d*(?:sus\d|add\d|maj\d|dim\d?)?(?:\+|°)?|[A-G][#b]?(?:m|M|min|maj|dim|aug|sus|add|-)?\d*(?:sus\d|add\d|maj\d|dim\d?)?(?:\+|°)?)(?:/(?:(?:DO|RE|MI|FA|SOL|LA|SI)[#bB]?(?:m|-)?\d*|[A-G][#b]?(?:m|-)?\d*))?\)?)$""",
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

    private fun preprocessChordLine(line: String): String {
        var s = line.replace(Regex("\\s*/\\s*"), "/")
        s = s.replace(
            Regex("\\b(DO|RE|MI|FA|SOL|S0L|LA|SI|ML|S1|C|D|E|F|G|A|B)([#bB]?[-mM]?)\\s+(7|9|4|maj7|sus4)\\b", RegexOption.IGNORE_CASE),
            "$1$2$3"
        )
        s = Regex("\\b(DO|RE|MI|FA|SOL|LA|SI)([#bB]?)7\\+", RegexOption.IGNORE_CASE).replace(s) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}maj7"
        }
        s = Regex("\\b[A-Za-zÀ-ÿ0-9#]+(?:/[A-Za-zÀ-ÿ0-9#]+){2,}\\b").replace(s) { m ->
            m.value.split("/").filter { it.isNotBlank() }.joinToString("  ")
        }
        return s
    }

    fun isChordLine(line: String): Boolean {
        val stripped = preprocessChordLine(line.trim())
        if (stripped.isEmpty()) return false
        val cleaned = stripped
            .replace(Regex("\\(\\s*(?:x\\s*\\d+|\\d+[°o]?\\s*volta|\\d+\\s*volte)\\s*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(Intro|Rit\\.?|Ritornello|Outro|Strum|Stacco|Bridge|Strofa|Verse|Chorus|Fine)\\s*:?\\s*", RegexOption.IGNORE_CASE), "")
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
        return chordCount >= 2 && chordCount.toFloat() / tokens.size >= 0.70f
    }

    fun mergeChordAndLyricLines(chordLine: String, lyricLine: String): String {
        val fixedChordLine = preprocessChordLine(chordLine)
        val matches = Regex("\\S+").findAll(fixedChordLine).toList()
        val placements = mutableListOf<Pair<Int, String>>()
        val prefix = StringBuilder()

        for (m in matches) {
            val tok = m.value
            if (Regex("^(Intro|Rit\\.?|Ritornello|Outro|Strum|Stacco):?$", RegexOption.IGNORE_CASE).matches(tok)) {
                prefix.append(tok).append(' ')
            } else if (isChordToken(tok)) {
                val snapped = HarmonicLyricsAligner.snapChordToSyllable(lyricLine, m.range.first)
                placements.add(snapped to convertChordToItalian(tok))
            } else if (!Regex("^\\(?x\\s*\\d+\\)?$", RegexOption.IGNORE_CASE).matches(tok)) {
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

    private val STRUCTURAL_LINE_REGEX = Regex(
        "^(?:Rit\\.?|Rit:|Ritornello:?|Intro:?|Outro:?|Strum:?|Bridge:?|Fine\\.?|Capotasto.*|\\([^)]{2,60}\\))$",
        RegexOption.IGNORE_CASE
    )

    private fun isStructuralNonLyricLine(line: String): Boolean {
        val s = line.trim()
        if (s.isEmpty() || STRUCTURAL_LINE_REGEX.matches(s)) return true
        val withoutChords = s
            .replace(CHORDPRO_TAG_REGEX, "")
            .replace(Regex("^(?:Intro|Outro|Strum|Stacco|Bridge|Rit\\.?)\\s*:?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(\\s*x\\s*\\d+\\s*\\)", RegexOption.IGNORE_CASE), "")
            .trim()
        return withoutChords.count { it.isLetter() } < 2
    }

    private fun extractLinePattern(chordProLine: String): List<Pair<Float, String>> {
        val cleanText = CHORDPRO_TAG_REGEX.replace(chordProLine, "")
        val totalLen = cleanText.length.coerceAtLeast(1)
        val pattern = mutableListOf<Pair<Float, String>>()
        var removed = 0
        for (m in CHORDPRO_TAG_REGEX.findAll(chordProLine)) {
            val cleanPos = (m.range.first - removed).coerceAtLeast(0)
            val rel = (cleanPos.toFloat() / totalLen).coerceAtMost(0.95f)
            pattern.add(rel to convertChordToItalian(m.groupValues[1]))
            removed += m.value.length
        }
        return pattern
    }

    private fun applyPatternToLyricLine(line: String, pattern: List<Pair<Float, String>>): String {
        val s = line.trim()
        if (s.isEmpty() || pattern.isEmpty()) return s

        val mRit = Regex("^(Rit\\.?\\s+|Ritornello\\s*:?\\s+)(.+)$", RegexOption.IGNORE_CASE).matchEntire(s)
        val prefix = mRit?.groupValues?.get(1) ?: ""
        val body = mRit?.groupValues?.get(2) ?: s

        val n = body.length
        val chosen = when {
            n < 12 -> pattern.take(1)
            n < 28 && pattern.size > 2 -> listOf(pattern.first(), pattern.last())
            else -> pattern.take(4)
        }

        val wordStarts = Regex("\\S+").findAll(body).map { it.range.first }.toList().ifEmpty { listOf(0) }
        val insertions = mutableListOf<Pair<Int, String>>()
        var lastPos = -99

        chosen.forEachIndexed { idx, (rel, chord) ->
            var rawPos = if (idx == 0 && rel <= 0.12f) 0 else kotlin.math.round(rel * n).toInt()
            rawPos = rawPos.coerceIn(0, n)
            var snapped = rawPos
            if (rawPos < n - 3) {
                val nearest = wordStarts.minByOrNull { kotlin.math.abs(it - rawPos) } ?: rawPos
                if (kotlin.math.abs(nearest - rawPos) <= 4) {
                    snapped = nearest
                }
            }
            if (snapped - lastPos < 4) {
                if (idx == chosen.lastIndex && n - lastPos >= 6) {
                    snapped = maxOf(lastPos + 5, n - 2)
                } else if (lastPos >= 0) {
                    return@forEachIndexed
                }
            }
            insertions.add(snapped to chord)
            lastPos = snapped
        }

        if (insertions.isEmpty()) {
            insertions.add(0 to chosen[0].second)
        }

        val out = StringBuilder()
        var cursor = 0
        for ((pos, chord) in insertions) {
            val target = pos.coerceAtMost(body.length)
            if (target > cursor) {
                out.append(body, cursor, target)
                cursor = target
            }
            out.append('[').append(chord).append(']')
        }
        if (cursor < body.length) {
            out.append(body, cursor, body.length)
        }
        val joined = out.toString().replace("][", "] [")
        return "$prefix$joined".trim()
    }

    /**
     * Propagates the song's verse/chorus chord progression onto every unchorded lyric line
     * so all stanzas display chords inline above the text.
     */
    fun normalizeChord(token: String): String = convertChordToItalian(token)

    fun ensureChordsOnEveryLine(chordProText: String): String {
        return HarmonicLyricsAligner.propagateChordsMetrically(chordProText)
    }

    @Suppress("unused")
    private fun legacyEnsureChordsOnEveryLine(chordProText: String): String {
        val lines = chordProText.lines()
        if (lines.isEmpty()) return chordProText

        val versePatterns = mutableListOf<List<Pair<Float, String>>>()
        val chorusPatterns = mutableListOf<List<Pair<Float, String>>>()
        val standaloneChords = mutableListOf<String>()

        var inChorus = false
        for (raw in lines) {
            val s = raw.trim()
            if (s.isEmpty()) {
                inChorus = false
                continue
            }
            if (Regex("^(Rit\\.?|Rit:|Ritornello\\b)", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
                inChorus = true
            }
            if (s.contains('[') && s.contains(']')) {
                if (isStructuralNonLyricLine(s)) {
                    CHORDPRO_TAG_REGEX.findAll(s).forEach { standaloneChords.add(convertChordToItalian(it.groupValues[1])) }
                } else {
                    val pat = extractLinePattern(s)
                    if (pat.isNotEmpty()) {
                        if (inChorus) chorusPatterns.add(pat) else versePatterns.add(pat)
                    }
                }
            }
        }

        if (versePatterns.isEmpty() && chorusPatterns.isEmpty() && standaloneChords.isEmpty()) {
            return chordProText
        }

        val effectiveVerse = versePatterns.toMutableList()
        if (effectiveVerse.isEmpty()) {
            if (chorusPatterns.isNotEmpty()) {
                effectiveVerse.addAll(chorusPatterns)
            } else {
                for (k in standaloneChords.indices step 2) {
                    val c1 = standaloneChords[k]
                    val c2 = standaloneChords[(k + 1) % standaloneChords.size]
                    effectiveVerse.add(listOf(0.0f to c1, 0.62f to c2))
                }
            }
        }
        val effectiveChorus = if (chorusPatterns.isNotEmpty()) chorusPatterns else effectiveVerse

        val outLines = mutableListOf<String>()
        inChorus = false
        var vIdx = 0
        var cIdx = 0

        for (raw in lines) {
            val s = raw.trim()
            if (s.isEmpty()) {
                inChorus = false
                outLines.add("")
                continue
            }
            if (Regex("^(Rit\\.?|Rit:|Ritornello\\b)", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
                inChorus = true
            }
            if (isStructuralNonLyricLine(s)) {
                outLines.add(s)
                continue
            }
            if (s.contains('[') && s.contains(']')) {
                outLines.add(s)
                if (inChorus) cIdx++ else vIdx++
                continue
            }
            val pat = if (inChorus) {
                effectiveChorus[cIdx++ % effectiveChorus.size]
            } else {
                effectiveVerse[vIdx++ % effectiveVerse.size]
            }
            outLines.add(applyPatternToLyricLine(s, pat))
        }

        return outLines.joinToString("\n")
    }

    /**
     * Converts raw copied text from Ultimate Guitar, Chordify, Accordi e Spartiti,
     * or raw ChordPro (English or Italian) into clean normalized Italian ChordPro
     * with chords propagated onto every lyric line.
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
            val normalizedOnly = CHORDPRO_TAG_REGEX.replace(ugConverted) { m ->
                "[${convertChordToItalian(m.groupValues[1])}]"
            }.trim()
            return ensureChordsOnEveryLine(normalizedOnly)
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
                var combined = curr
                var j = i + 1
                while (j < lines.size && isChordLine(lines[j])) {
                    combined = "$combined   ${lines[j].trim()}"
                    j++
                }
                if (j < lines.size && lines[j].isNotBlank() && !isChordLine(lines[j])) {
                    out.add(mergeChordAndLyricLines(combined, lines[j].trimEnd()))
                    i = j + 1
                    continue
                } else {
                    val formatted = preprocessChordLine(combined.trim()).split(Regex("\\s+")).joinToString(" ") { tok ->
                        if (isChordToken(tok)) "[${convertChordToItalian(tok)}]" else tok
                    }
                    out.add(formatted)
                    i = j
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
        val combinedText = out.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
        return ensureChordsOnEveryLine(combinedText)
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
