"""Allineatore armonico-sillabico deterministico (solo libreria standard).

Condiviso da build_database.py e fetch_faithful_classics.py.
Porting Kotlin 1:1: app/.../util/HarmonicLyricsAligner.kt
"""

from __future__ import annotations

import itertools
import re

VOWELS = "aeiouàèéìíòóùúAEIOUÀÈÉÌÒÙ"
CHORD_RE = re.compile(r"\[([^\]]+)\]")
REPEAT_MARK_RE = re.compile(r"\(\s*(?:\d+\s*v\.?|\d+\s*vo/?l?te|x\s*\d+|bis)\s*\.?\s*\)", re.IGNORECASE)
RIT_PREFIX_RE = re.compile(r"^\s*\.?\s*(?:Rit\.?|Ritornello|Coro)\s*:?\s*", re.IGNORECASE)
APOSTROPHES = "'’‛`"
DIGRAPHS = ("ch", "gh", "gl", "gn", "sc", "qu")


# --------------------------------------------------------------------------
# Sillabazione e snapping
# --------------------------------------------------------------------------
def _is_vowel(c: str) -> bool:
    return c in VOWELS


def syllable_starts(word: str) -> list[int]:
    """Indici di inizio sillaba (euristica italiana) dentro una parola."""
    n = len(word)
    nuclei: list[tuple[int, int]] = []
    i = 0
    while i < n:
        if _is_vowel(word[i]):
            j = i
            while j + 1 < n and _is_vowel(word[j + 1]) and _same_diphthong(word[j], word[j + 1]):
                j += 1
            nuclei.append((i, j))
            i = j + 1
        else:
            i += 1
    if not nuclei:
        return [0]
    starts = [0]
    for (_, e1), (s2, _) in itertools.pairwise(nuclei):
        cons = word[e1 + 1:s2]
        k = len(cons)
        if k == 0:
            cut = s2
        elif k == 1:
            cut = e1 + 1
        else:
            # doppie: separa; s+cons o digrammi/gruppi muta+liquida restano uniti
            if cons[0].lower() == cons[1].lower():
                cut = e1 + 2
            elif cons[0].lower() == "s" or cons[-2:].lower() in DIGRAPHS or _muta_liquida(cons[-2:]):
                cut = s2 - (2 if (cons[-2:].lower() in DIGRAPHS or _muta_liquida(cons[-2:])) else 1)
                cut = max(cut, e1 + 1)
            else:
                cut = e1 + 2
            cut = min(cut, s2)
        if cut > starts[-1]:
            starts.append(cut)
    return starts


def _same_diphthong(a: str, b: str) -> bool:
    a, b = a.lower(), b.lower()
    return (a in "iu" and b in "aeiouàèéòóù") or (b in "iu" and a in "aeoàèéòó" and a not in "àèéòó") or (a in "iu" and b in "iu")


def _muta_liquida(pair: str) -> bool:
    p = pair.lower()
    return len(p) == 2 and p[0] in "bcdfgpt" and p[1] in "lr"


def _repeat_or_label_spans(line: str) -> list[tuple[int, int]]:
    spans = [m.span() for m in REPEAT_MARK_RE.finditer(line)]
    m = RIT_PREFIX_RE.match(line)
    if m and m.end() > 0:
        spans.append((0, m.end()))
    return spans


def snap_chord_to_syllable(lyric_line: str, target_idx: int) -> int:
    """Restituisce l'indice di inserimento valido piu' vicino a target_idx.

    Mai dentro (2v.)/(x2)/Rit.; mai dentro punteggiatura; parole brevi/apostrofate -> inizio parola.
    """
    n = len(lyric_line)
    if n == 0:
        return 0
    target = max(0, min(n, target_idx))
    forbidden = _repeat_or_label_spans(lyric_line)
    for s, e in forbidden:
        if s <= target < e:
            target = e
    # primo carattere utile dopo eventuali spazi
    while target < n and not lyric_line[target].isalnum():
        target += 1
    if target >= n:
        # nessuna lettera dopo: aggancia all'ultima parola fuori da forbidden
        m = [x for x in re.finditer(r"[^\W\d_]+", lyric_line) if not any(s <= x.start() < e for s, e in forbidden)]
        return m[-1].start() if m else 0
    # trova la parola che contiene target
    ws = target
    while ws > 0 and (lyric_line[ws - 1].isalnum() or lyric_line[ws - 1] in APOSTROPHES):
        ws -= 1
    we = target
    while we < n and (lyric_line[we].isalnum() or lyric_line[we] in APOSTROPHES):
        we += 1
    word = lyric_line[ws:we]
    off = target - ws
    # contrazione apostrofata: c'è, l'alba, un'onda
    ap = max((word.find(a) for a in APOSTROPHES if a in word), default=-1)
    if ap != -1 and off <= ap + 1:
        rest = word[ap + 1:]
        return ws + ap + 1 if len(rest) >= 4 and off > 0 else ws
    letters = re.sub(r"[^\w]", "", word)
    if len(letters) <= 4 or off <= 1:
        return ws
    core = word
    starts = syllable_starts(core)
    best = ws
    for st in starts:
        # niente code di sole consonanti, niente < 2 caratteri a inizio parola
        tail = core[st:]
        if st < 2 or not any(_is_vowel(c) for c in tail):
            continue
        if abs(st - off) < abs((best - ws) - off):
            best = ws + st
    return best


# --------------------------------------------------------------------------
# PDF: a-capo spuri e posizionamento geometrico X
# --------------------------------------------------------------------------
def rejoin_pdf_soft_wraps(raw_items: list[dict], right_margin_ratio: float = 0.82) -> list[dict]:
    """Ricompone gli a-capo tipografici spuri.

    Ogni item: {"text", "x0", "x1", "y0", "col", "chars": [(ch, x0, x1)], "is_chord": bool}.
    Una riga corta (<= 22 car., minuscola, non-accordi) che segue una riga lunga quasi a margine
    destro viene accodata alla precedente (le coordinate X dei caratteri restano coerenti: la parte
    accodata viene traslata dopo la fine della precedente).
    """
    out: list[dict] = []
    for it in raw_items:
        prev = out[-1] if out else None
        txt = it["text"].strip()
        if (
            prev is not None
            and not it.get("is_chord")
            and not prev.get("is_chord")
            and it.get("col") == prev.get("col")
            and txt
            and len(txt) <= 22
            and txt[0].islower()
            and prev["text"].strip()
            and not CHORD_RE.search(txt)
            and prev["x1"] >= prev.get("col_x0", prev["x0"]) + right_margin_ratio * prev.get("col_w", 200.0)
            and prev["text"].rstrip()[-1] not in ".!?"
        ):
            merged = dict(prev)
            gap = " "
            merged["text"] = prev["text"].rstrip() + gap + txt
            shift = prev["x1"] + 2.5 - it["chars"][0][1] if it.get("chars") else 0.0
            chars = list(prev.get("chars", []))
            chars.append((" ", prev["x1"], prev["x1"] + 2.5))
            chars.extend((c, a + shift, b + shift) for c, a, b in it.get("chars", []))
            merged["chars"] = chars
            merged["x1"] = chars[-1][2] if chars else prev["x1"]
            out[-1] = merged
            continue
        out.append(dict(it))
    return out


def merge_x_positioned_chords(chords: list[tuple[float, str]], lyric_chars: list[tuple[str, float, float]]) -> str:
    """Inserisce ogni accordo (x, nome) sul carattere del verso la cui bbox contiene x.

    lyric_chars: [(char, x0, x1), ...] della riga testo. Poi snap sillabico grammaticale.
    """
    text = "".join(c for c, _, _ in lyric_chars)
    if not chords:
        return text
    if not text.strip():
        return " ".join(f"[{c}]" for _, c in chords)
    positions: list[tuple[int, str]] = []
    for x, name in chords:
        idx = len(text)
        for i, (_, a, b) in enumerate(lyric_chars):
            if x < b - (b - a) * 0.5:
                idx = i
                break
        positions.append((snap_chord_to_syllable(text, idx), name))
    # separa accordi che collidono sullo stesso indice
    return _insert_chords(text, positions)


def _insert_chords(text: str, positions: list[tuple[int, str]]) -> str:
    res: list[str] = []
    cur = 0
    for pos, name in sorted(positions, key=lambda p: p[0]):
        pos = max(cur, min(len(text), pos))
        res.append(text[cur:pos])
        res.append(f"[{name}]")
        cur = pos
    res.append(text[cur:])
    return re.sub(r"\]\[", "] [", "".join(res)).strip()


# --------------------------------------------------------------------------
# Propagazione metrica sulle strofe
# --------------------------------------------------------------------------
def _vowel_groups(text: str) -> list[int]:
    return [m.start() for m in re.finditer(rf"[{VOWELS}]+", text)]


def _line_pattern(line: str) -> list[tuple[int, str]]:
    """[(indice vocalico relativo, accordo)] + n vocali totali."""
    clean = CHORD_RE.sub("", line)
    groups = _vowel_groups(clean)
    pat: list[tuple[int, str]] = []
    removed = 0
    for m in CHORD_RE.finditer(line):
        pos = m.start() - removed
        removed += len(m.group(0))
        k = sum(1 for g in groups if g < pos)
        pat.append((k, m.group(1)))
    return pat, len(groups)  # type: ignore[return-value]


def _is_continuation(line: str, prev: str | None) -> bool:
    s = line.strip()
    return bool(prev and s and len(s) <= 22 and s[0].islower() and not CHORD_RE.search(s))


def _is_label_only(line: str) -> bool:
    s = CHORD_RE.sub("", line).strip()
    if not s:
        return True
    if re.match(r"^(?:Rit\.?|Ritornello|Intro|Outro|Strum|Stacco|Bridge|Fine\.?|Capotasto.*)\s*:?$", s, re.IGNORECASE):
        return True
    if s.startswith("(") and s.endswith(")") and len(s) <= 60:
        return True
    return sum(c.isalpha() for c in s) < 2


def apply_syllable_pattern(line: str, pattern: list[tuple[int, str]], n_ref: int) -> str:
    """Applica un pattern (indice vocalico relativo) a una riga senza accordi."""
    s = line.strip()
    prefix = ""
    m = RIT_PREFIX_RE.match(s)
    if m and m.end() < len(s):
        prefix, s = s[:m.end()], s[m.end():]
    groups = _vowel_groups(s)
    if not groups or not pattern:
        return line.strip()
    n = len(groups)
    chosen = pattern
    if n < 4:
        chosen = pattern[:1]
    elif n < 8 and len(pattern) > 2:
        chosen = [pattern[0], pattern[-1]]
    positions: list[tuple[int, str]] = []
    used: set[int] = set()
    for k, name in chosen:
        k2 = 0 if k == 0 else round(k * n / max(1, n_ref))
        k2 = max(0, min(n - 1, k2))
        idx = snap_chord_to_syllable(s, groups[k2])
        if idx in used:
            continue
        used.add(idx)
        positions.append((idx, name))
    if not positions:
        positions = [(snap_chord_to_syllable(s, 0), chosen[0][1])]
    return prefix + _insert_chords(s, positions)


def propagate_stanza_chords_metric(chordpro_text: str, fallback: list[str] | None = None) -> str:
    """Propaga le progressioni verso/ritornello alle righe senza accordi, strofa per strofa.

    L'indice di riga si azzera a ogni strofa; le righe-continuazione (a-capo spuri) e le etichette
    non ricevono accordi.
    """
    stanzas: list[list[str]] = []
    cur: list[str] = []
    for raw in chordpro_text.splitlines():
        if raw.strip():
            cur.append(raw)
        elif cur:
            stanzas.append(cur)
            cur = []
    if cur:
        stanzas.append(cur)

    def is_chorus(st: list[str]) -> bool:
        return bool(RIT_PREFIX_RE.match(st[0])) and bool(re.match(r"^\s*(?:Rit|Coro)", st[0], re.IGNORECASE))

    verse_tpl: list[list[tuple[int, str]]] = []
    chorus_tpl: list[list[tuple[int, str]]] = []
    for st in stanzas:
        tpl_list = chorus_tpl if is_chorus(st) else verse_tpl
        if tpl_list:
            continue
        for ln in st:
            if CHORD_RE.search(ln) and not _is_label_only(ln):
                pat, nv = _line_pattern(ln)
                tpl_list.append((pat, nv))  # type: ignore[arg-type]
    if not verse_tpl and not chorus_tpl and fallback:
        pairs = [fallback[i:i + 2] for i in range(0, len(fallback), 2)]
        verse_tpl = [([(0, p[0])] + ([(99, p[1])] if len(p) > 1 else []), 100) for p in pairs]  # type: ignore[misc]
    if not verse_tpl:
        verse_tpl = list(chorus_tpl)
    if not chorus_tpl:
        chorus_tpl = list(verse_tpl)

    out: list[str] = []
    for si, st in enumerate(stanzas):
        tpl = chorus_tpl if is_chorus(st) else verse_tpl
        li = 0
        prev: str | None = None
        out_st: list[str] = []
        for ln in st:
            if _is_label_only(ln) or _is_continuation(ln, prev):
                out_st.append(ln.strip())
            elif CHORD_RE.search(ln):
                out_st.append(ln.strip())
                li += 1
            elif tpl:
                pat, nv = tpl[li % len(tpl)]  # type: ignore[misc]
                out_st.append(apply_syllable_pattern(ln, pat, nv))
                li += 1
            else:
                out_st.append(ln.strip())
            prev = ln
        out.extend(out_st)
        if si != len(stanzas) - 1:
            out.append("")
    return "\n".join(out)


# --------------------------------------------------------------------------
# Giro accordi + testo (LRCLIB)
# --------------------------------------------------------------------------
LRC_TS_RE = re.compile(r"^\s*\[(\d{1,2}):(\d{2}(?:\.\d+)?)\]\s*")


def parse_lyrics_or_lrc(text: str) -> list[tuple[float | None, str]]:
    rows: list[tuple[float | None, str]] = []
    for raw in text.splitlines():
        m = LRC_TS_RE.match(raw)
        if m:
            t = int(m.group(1)) * 60 + float(m.group(2))
            rows.append((t, raw[m.end():].strip()))
        else:
            rows.append((None, raw.strip()))
    return rows


def align_progression_to_lyrics(
    lyrics_or_lrc: str,
    verse_chords: list[str],
    chorus_chords: list[str] | None = None,
    bpm: int = 100,
    time_signature: str = "4/4",
) -> str:
    """Associa un giro di accordi a un testo fedele (con o senza timestamp LRC).

    Con LRC: accordi per verso = battute reali (durata*bpm/60/beats_per_bar), almeno 1.
    Senza LRC: 2 accordi per verso lungo (>= 8 sillabe vocaliche), 1 per versi corti.
    I ritornelli (>= 2 occorrenze identiche) usano chorus_chords (se presente).
    """
    if not verse_chords:
        return "\n".join(t for _, t in parse_lyrics_or_lrc(lyrics_or_lrc))
    try:
        beats = max(1, int(time_signature.split("/")[0]))
    except ValueError:
        beats = 4
    rows = parse_lyrics_or_lrc(lyrics_or_lrc)
    norm = lambda s: re.sub(r"\W+", " ", s.lower()).strip()
    counts: dict[str, int] = {}
    for _, t in rows:
        if t:
            counts[norm(t)] = counts.get(norm(t), 0) + 1
    chorus = chorus_chords or []
    vi = ci = 0
    out: list[str] = []
    for i, (ts, text) in enumerate(rows):
        if not text:
            if out and out[-1] != "":
                out.append("")
            continue
        repeated = counts.get(norm(text), 0) >= 2 and bool(chorus)
        pool, ref = (chorus, "c") if repeated else (verse_chords, "v")
        n_v = len(_vowel_groups(text))
        k = 1 if n_v < 8 else 2
        if ts is not None:
            nxt = next((r[0] for r in rows[i + 1:] if r[0] is not None), None)
            if nxt is not None and nxt > ts:
                bars = (nxt - ts) * bpm / 60.0 / beats
                k = max(1, min(4, round(bars) or 1, max(1, n_v // 3)))
        names = []
        for _ in range(k):
            if ref == "c":
                names.append(pool[ci % len(pool)])
                ci += 1
            else:
                names.append(pool[vi % len(pool)])
                vi += 1
        groups = _vowel_groups(text)
        if not groups:
            out.append(text)
            continue
        positions: list[tuple[int, str]] = []
        used: set[int] = set()
        for j, name in enumerate(names):
            gi = min(len(groups) - 1, round(j * len(groups) / len(names)))
            idx = snap_chord_to_syllable(text, groups[gi])
            if idx in used:
                continue
            used.add(idx)
            positions.append((idx, name))
        out.append(_insert_chords(text, positions))
    while out and out[-1] == "":
        out.pop()
    return "\n".join(out)


# --------------------------------------------------------------------------
# Verifica qualita'
# --------------------------------------------------------------------------
BAD_CHORD_PLACEMENTS = (
    re.compile(r"\(\s*(?:\d+\s*v\.?|\d+\s*vo/?l?te|x\s*\d+|bis)\s*[^)\]]*\[[^\]]+\]", re.IGNORECASE),  # accordo dentro (2v.)
    re.compile(r"\w'?\[[^\]]+\]'\w"),  # c[Sim]'è
    re.compile(r"\b\w{1,2}\[[^\]]+\]\w{1,2}\b(?![^\[]*\])"),  # Sign[La]ore con coda < 3 (euristica)
)
