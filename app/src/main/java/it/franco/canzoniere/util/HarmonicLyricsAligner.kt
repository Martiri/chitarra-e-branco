package it.franco.canzoniere.util

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Allineatore armonico-sillabico deterministico (porting 1:1 di tools/harmonic_aligner.py).
 */
object HarmonicLyricsAligner {

    private const val VOWELS = "aeiouàèéìíòóùúAEIOUÀÈÉÌÒÙ"
    private const val APOSTROPHES = "'’‛`"
    private val DIGRAPHS = setOf("ch", "gh", "gl", "gn", "sc", "qu")

    private val CHORD_RE = Regex("""\[([^\]]+)]""")
    private val REPEAT_MARK_RE = Regex("""\(\s*(?:\d+\s*v\.?|\d+\s*vo/?l?te|x\s*\d+|bis)\s*\.?\s*\)""", RegexOption.IGNORE_CASE)
    private val RIT_PREFIX_RE = Regex("""^\s*\.?\s*(?:Rit\.?|Ritornello|Coro)\s*:?\s*""", RegexOption.IGNORE_CASE)
    private val LRC_TS_RE = Regex("""^\s*\[(\d{1,2}):(\d{2}(?:\.\d+)?)]\s*""")
    private val VOWEL_GROUP_RE = Regex("""[$VOWELS]+""")
    private val WORD_RE = Regex("""[\p{L}]+""")

    private fun isVowel(c: Char): Boolean = c in VOWELS

    private fun sameDiphthong(a: Char, b: Char): Boolean {
        val la = a.lowercaseChar()
        val lb = b.lowercaseChar()
        return (la in "iu" && lb in "aeiouàèéòóù") ||
            (lb in "iu" && la in "aeoàèéòó") ||
            (la in "iu" && lb in "iu")
    }

    private fun mutaLiquida(pair: String): Boolean {
        if (pair.length != 2) return false
        val p = pair.lowercase()
        return p[0] in "bcdfgpt" && p[1] in "lr"
    }

    fun syllableStarts(word: String): List<Int> {
        val n = word.length
        val nuclei = mutableListOf<Pair<Int, Int>>()
        var i = 0
        while (i < n) {
            if (isVowel(word[i])) {
                var j = i
                while (j + 1 < n && isVowel(word[j + 1]) && sameDiphthong(word[j], word[j + 1])) {
                    j++
                }
                nuclei.add(i to j)
                i = j + 1
            } else {
                i++
            }
        }
        if (nuclei.isEmpty()) return listOf(0)
        val starts = mutableListOf(0)
        for (idx in 0 until nuclei.size - 1) {
            val e1 = nuclei[idx].second
            val s2 = nuclei[idx + 1].first
            val cons = word.substring(e1 + 1, s2)
            val k = cons.length
            var cut = when (k) {
                0 -> s2
                1 -> e1 + 1
                else -> {
                    val last2 = cons.takeLast(2).lowercase()
                    if (cons[0].lowercaseChar() == cons[1].lowercaseChar()) {
                        e1 + 2
                    } else if (cons[0].lowercaseChar() == 's' || last2 in DIGRAPHS || mutaLiquida(last2)) {
                        val back = if (last2 in DIGRAPHS || mutaLiquida(last2)) 2 else 1
                        max(s2 - back, e1 + 1)
                    } else {
                        e1 + 2
                    }
                }
            }
            cut = min(cut, s2)
            if (cut > starts.last()) starts.add(cut)
        }
        return starts
    }

    private fun forbiddenSpans(line: String): List<IntRange> {
        val spans = mutableListOf<IntRange>()
        REPEAT_MARK_RE.findAll(line).forEach { spans.add(it.range) }
        RIT_PREFIX_RE.find(line)?.let {
            if (it.range.last >= 0) spans.add(0..it.range.last)
        }
        return spans
    }

    fun snapChordToSyllable(lyricLine: String, targetIdx: Int): Int {
        val n = lyricLine.length
        if (n == 0) return 0
        var target = targetIdx.coerceIn(0, n)
        val forbidden = forbiddenSpans(lyricLine)
        for (span in forbidden) {
            if (target in span) {
                target = span.last + 1
            }
        }
        while (target < n && !lyricLine[target].isLetterOrDigit()) {
            target++
        }
        if (target >= n) {
            val validWords = WORD_RE.findAll(lyricLine)
                .filter { m -> forbidden.none { m.range.first in it } }
                .toList()
            return validWords.lastOrNull()?.range?.first ?: 0
        }

        var ws = target
        while (ws > 0 && (lyricLine[ws - 1].isLetterOrDigit() || lyricLine[ws - 1] in APOSTROPHES)) {
            ws--
        }
        var we = target
        while (we < n && (lyricLine[we].isLetterOrDigit() || lyricLine[we] in APOSTROPHES)) {
            we++
        }
        val word = lyricLine.substring(ws, we)
        val off = target - ws

        val ap = APOSTROPHES.map { word.indexOf(it) }.filter { it >= 0 }.maxOrNull() ?: -1
        if (ap != -1 && off <= ap + 1) {
            val rest = word.substring(ap + 1)
            return if (rest.length >= 4 && off > 0) ws + ap + 1 else ws
        }
        val lettersCount = word.count { it.isLetterOrDigit() }
        if (lettersCount <= 4 || off <= 1) return ws

        val starts = syllableStarts(word)
        var best = ws
        for (st in starts) {
            val tail = word.substring(st)
            if (st < 2 || tail.none { isVowel(it) }) continue
            if (abs(st - off) < abs((best - ws) - off)) {
                best = ws + st
            }
        }
        return best
    }

    private fun insertChords(text: String, positions: List<Pair<Int, String>>): String {
        val sb = StringBuilder()
        var cur = 0
        for ((rawPos, name) in positions.sortedBy { it.first }) {
            val pos = rawPos.coerceIn(cur, text.length)
            sb.append(text, cur, pos)
            sb.append("[").append(name).append("]")
            cur = pos
        }
        sb.append(text, cur, text.length)
        return sb.toString().replace("][", "] [").trim()
    }

    private fun vowelGroups(text: String): List<Int> =
        VOWEL_GROUP_RE.findAll(text).map { it.range.first }.toList()

    private fun linePattern(line: String): Pair<List<Pair<Int, String>>, Int> {
        val clean = CHORD_RE.replace(line, "")
        val groups = vowelGroups(clean)
        val pat = mutableListOf<Pair<Int, String>>()
        var removed = 0
        for (m in CHORD_RE.findAll(line)) {
            val pos = m.range.first - removed
            removed += m.value.length
            val k = groups.count { it < pos }
            pat.add(k to m.groupValues[1])
        }
        return pat to groups.size
    }

    private fun isContinuation(line: String, prev: String?): Boolean {
        val s = line.trim()
        return prev != null && s.isNotEmpty() && s.length <= 22 && s[0].isLowerCase() && !CHORD_RE.containsMatchIn(s)
    }

    private fun isLabelOnly(line: String): Boolean {
        val s = CHORD_RE.replace(line, "").trim()
        if (s.isEmpty()) return true
        if (Regex("""^(?:Rit\.?|Ritornello|Intro|Outro|Strum|Stacco|Bridge|Fine\.?|Capotasto.*)\s*:?$""", RegexOption.IGNORE_CASE).matches(s)) {
            return true
        }
        if (s.startsWith("(") && s.endsWith(")") && s.length <= 60) return true
        return s.count { it.isLetter() } < 2
    }

    private fun applySyllablePattern(line: String, pattern: List<Pair<Int, String>>, nRef: Int): String {
        var s = line.trim()
        var prefix = ""
        val m = RIT_PREFIX_RE.find(s)
        if (m != null && m.range.last + 1 < s.length) {
            val end = m.range.last + 1
            prefix = s.substring(0, end)
            s = s.substring(end)
        }
        val groups = vowelGroups(s)
        if (groups.isEmpty() || pattern.isEmpty()) return line.trim()
        val n = groups.size
        val chosen = when {
            n < 4 -> pattern.take(1)
            n < 8 && pattern.size > 2 -> listOf(pattern.first(), pattern.last())
            else -> pattern
        }
        val positions = mutableListOf<Pair<Int, String>>()
        val used = mutableSetOf<Int>()
        for ((k, name) in chosen) {
            val k2 = (if (k == 0) 0 else (k.toDouble() * n / max(1, nRef)).roundToInt()).coerceIn(0, n - 1)
            val idx = snapChordToSyllable(s, groups[k2])
            if (used.add(idx)) positions.add(idx to name)
        }
        if (positions.isEmpty()) {
            positions.add(snapChordToSyllable(s, 0) to chosen.first().second)
        }
        return prefix + insertChords(s, positions)
    }

    fun propagateChordsMetrically(chordProText: String, fallback: List<String>? = null): String {
        val stanzas = mutableListOf<List<String>>()
        var cur = mutableListOf<String>()
        for (raw in chordProText.lines()) {
            if (raw.isNotBlank()) {
                cur.add(raw)
            } else if (cur.isNotEmpty()) {
                stanzas.add(cur)
                cur = mutableListOf()
            }
        }
        if (cur.isNotEmpty()) stanzas.add(cur)
        if (stanzas.isEmpty()) return chordProText

        fun isChorus(st: List<String>): Boolean =
            Regex("""^\s*(?:Rit|Coro)""", RegexOption.IGNORE_CASE).containsMatchIn(st.first())

        var verseTpl = mutableListOf<Pair<List<Pair<Int, String>>, Int>>()
        var chorusTpl = mutableListOf<Pair<List<Pair<Int, String>>, Int>>()
        for (st in stanzas) {
            val target = if (isChorus(st)) chorusTpl else verseTpl
            if (target.isNotEmpty()) continue
            for (ln in st) {
                if (CHORD_RE.containsMatchIn(ln) && !isLabelOnly(ln)) {
                    target.add(linePattern(ln))
                }
            }
        }
        if (verseTpl.isEmpty() && chorusTpl.isEmpty() && !fallback.isNullOrEmpty()) {
            for (i in fallback.indices step 2) {
                val p = mutableListOf(0 to fallback[i])
                if (i + 1 < fallback.size) p.add(99 to fallback[i + 1])
                verseTpl.add(p to 100)
            }
        }
        if (verseTpl.isEmpty()) verseTpl = chorusTpl.toMutableList()
        if (chorusTpl.isEmpty()) chorusTpl = verseTpl.toMutableList()

        val out = mutableListOf<String>()
        stanzas.forEachIndexed { si, st ->
            val tpl = if (isChorus(st)) chorusTpl else verseTpl
            var li = 0
            var prev: String? = null
            for (ln in st) {
                when {
                    isLabelOnly(ln) || isContinuation(ln, prev) -> out.add(ln.trim())
                    CHORD_RE.containsMatchIn(ln) -> {
                        out.add(ln.trim())
                        li++
                    }
                    tpl.isNotEmpty() -> {
                        val (pat, nv) = tpl[li % tpl.size]
                        out.add(applySyllablePattern(ln, pat, nv))
                        li++
                    }
                    else -> out.add(ln.trim())
                }
                prev = ln
            }
            if (si != stanzas.lastIndex) out.add("")
        }
        return out.joinToString("\n")
    }

    fun associateProgressionWithLyrics(
        lyricsOrLrc: String,
        verseChords: List<String>,
        chorusChords: List<String> = emptyList(),
        bpm: Int = 100,
        timeSignature: String = "4/4",
    ): String {
        val rows = lyricsOrLrc.lines().map { raw ->
            val m = LRC_TS_RE.find(raw)
            if (m != null) {
                val t = m.groupValues[1].toInt() * 60.0 + m.groupValues[2].toDouble()
                t to raw.substring(m.range.last + 1).trim()
            } else {
                null to raw.trim()
            }
        }
        if (verseChords.isEmpty()) return rows.joinToString("\n") { it.second }
        val beats = timeSignature.split("/").firstOrNull()?.toIntOrNull()?.coerceAtLeast(1) ?: 4
        fun norm(s: String) = s.lowercase().replace(Regex("""\W+"""), " ").trim()
        val counts = mutableMapOf<String, Int>()
        for ((_, t) in rows) if (t.isNotEmpty()) counts[norm(t)] = (counts[norm(t)] ?: 0) + 1

        var vi = 0
        var ci = 0
        val out = mutableListOf<String>()
        rows.forEachIndexed { i, (ts, text) ->
            if (text.isEmpty()) {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("")
                return@forEachIndexed
            }
            val repeated = (counts[norm(text)] ?: 0) >= 2 && chorusChords.isNotEmpty()
            val pool = if (repeated) chorusChords else verseChords
            val groups = vowelGroups(text)
            if (groups.isEmpty()) {
                out.add(text)
                return@forEachIndexed
            }
            val nv = groups.size
            var k = if (nv < 8) 1 else 2
            if (ts != null) {
                val nxt = rows.drop(i + 1).firstOrNull { it.first != null }?.first
                if (nxt != null && nxt > ts) {
                    val bars = (nxt - ts) * bpm / 60.0 / beats
                    k = max(1, min(4, min(bars.roundToInt().coerceAtLeast(1), max(1, nv / 3))))
                }
            }
            val names = List(k) {
                if (repeated) pool[ci++ % pool.size] else pool[vi++ % pool.size]
            }
            val positions = mutableListOf<Pair<Int, String>>()
            val used = mutableSetOf<Int>()
            names.forEachIndexed { j, name ->
                val gi = min(groups.size - 1, (j.toDouble() * groups.size / names.size).roundToInt())
                val idx = snapChordToSyllable(text, groups[gi])
                if (used.add(idx)) positions.add(idx to name)
            }
            out.add(insertChords(text, positions))
        }
        while (out.isNotEmpty() && out.last().isEmpty()) out.removeAt(out.lastIndex)
        return out.joinToString("\n")
    }

    fun tryConvertSeparatedChordsAndLyrics(
        rawText: String,
        bpm: Int = 100,
        timeSignature: String = "4/4",
    ): String? {
        val lines = rawText.lines()
        val chords = mutableListOf<String>()
        val lyrics = mutableListOf<String>()
        for (ln in lines) {
            val t = ln.trim()
            if (t.isEmpty()) {
                if (lyrics.isNotEmpty() && lyrics.last().isNotEmpty()) lyrics.add("")
                continue
            }
            if (ItalianChordConverter.isChordLine(t)) {
                t.split(Regex("""\s+"""))
                    .filter { ItalianChordConverter.isChordToken(it) }
                    .forEach { chords.add(ItalianChordConverter.normalizeChord(it)) }
            } else {
                lyrics.add(t)
            }
        }
        if (chords.isEmpty() || lyrics.isEmpty()) return null
        return associateProgressionWithLyrics(lyrics.joinToString("\n"), chords, emptyList(), bpm, timeSignature)
    }
}
