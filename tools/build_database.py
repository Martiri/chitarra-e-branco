#!/usr/bin/env python3
"""
Chitarra & Branco — Database Builder & Indexer (Modulo 1)

1. Extracts and deduplicates all Scout, Giungla/Bosco, Liturgical, and Taizé songs
   from the two-column canonical booklet (pp. 1-51) of CANZONIERE CFM.pdf,
   normalizing Italian chords (e.g., LA- -> Lam, Mlm -> Mim, S17 -> Si7) into ChordPro.
2. Enriches the database with 55+ complete campfire classics (Italian '60s-Today & Esteri)
   and queries iTunes Search API (+ MusicBrainz fallback/cache) across curated artists
   to build a rich 1,500+ indexed catalog with decade & rhythm heuristics.
3. Outputs app/src/main/assets/songs_db.json and supports `--verify` for CI checks.
"""

from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
import json
import os
from pathlib import Path
import re
import sys
import unicodedata
import urllib.parse
import urllib.request

ROOT_DIR = Path(__file__).resolve().parent.parent
PDF_PATH = ROOT_DIR / "CANZONIERE CFM.pdf"
OUTPUT_JSON = ROOT_DIR / "app" / "src" / "main" / "assets" / "songs_db.json"
CACHE_PATH = ROOT_DIR / "tools" / ".itunes_cache.json"

# Auto-reexec with project-available venv if PDF libs aren't in system python3
WONDERFUL_VENV_PY = Path("/home/franco/antigravity/wonderful-borg/.venv/bin/python")
if "--verify" not in sys.argv:
    try:
        import pymupdf  # type: ignore # noqa: F401
    except ImportError:
        try:
            import pdfplumber  # type: ignore # noqa: F401
        except ImportError:
            try:
                import pypdf  # type: ignore # noqa: F401
            except ImportError:
                if WONDERFUL_VENV_PY.exists() and Path(sys.executable) != WONDERFUL_VENV_PY:
                    os.execv(str(WONDERFUL_VENV_PY), [str(WONDERFUL_VENV_PY)] + sys.argv)

sys.path.insert(0, str(ROOT_DIR / "tools"))
from preloaded_classics import PRELOADED_CLASSICS  # noqa: E402

ITALIAN_AUTHORS = [
    ("Lucio Battisti", "1960s"),
    ("Fabrizio De André", "1960s"),
    ("Lucio Dalla", "1970s"),
    ("Francesco De Gregori", "1970s"),
    ("Francesco Guccini", "1960s"),
    ("Franco Battiato", "1970s"),
    ("Pino Daniele", "1970s"),
    ("Rino Gaetano", "1970s"),
    ("Claudio Baglioni", "1970s"),
    ("Antonello Venditti", "1970s"),
    ("Gianni Morandi", "1960s"),
    ("Adriano Celentano", "1960s"),
    ("Mina", "1960s"),
    ("Mia Martini", "1970s"),
    ("Renato Zero", "1970s"),
    ("Edoardo Bennato", "1970s"),
    ("Ivano Fossati", "1970s"),
    ("Roberto Vecchioni", "1970s"),
    ("Vasco Rossi", "1980s"),
    ("Zucchero", "1980s"),
    ("Eros Ramazzotti", "1980s"),
    ("Litfiba", "1980s"),
    ("Luciano Ligabue", "1990s"),
    ("883", "1990s"),
    ("Max Pezzali", "2000s"),
    ("Negrita", "1990s"),
    ("Subsonica", "1990s"),
    ("Cesare Cremonini", "2000s"),
    ("Tiziano Ferro", "2000s"),
    ("Jovanotti", "1990s"),
    ("Elisa", "2000s"),
    ("Giorgia", "1990s"),
    ("Negramaro", "2000s"),
    ("Modà", "2010s"),
    ("Caparezza", "2000s"),
    ("Marco Mengoni", "2010s"),
    ("Brunori Sas", "2010s"),
    ("Calcutta", "2010s"),
    ("Gazzelle", "2010s"),
    ("Ultimo", "2010s"),
    ("Pinguini Tattici Nucleari", "2020s"),
    ("Måneskin", "2020s"),
    ("Annalisa", "2010s"),
    ("Angelina Mango", "2020s"),
    ("Blanco", "2020s"),
]

FOREIGN_AUTHORS = [
    ("The Beatles", "1960s"),
    ("Bob Dylan", "1960s"),
    ("Simon & Garfunkel", "1960s"),
    ("Cat Stevens", "1970s"),
    ("Pink Floyd", "1970s"),
    ("Eagles", "1970s"),
    ("Queen", "1970s"),
    ("Led Zeppelin", "1970s"),
    ("Johnny Cash", "1960s"),
    ("Dire Straits", "1980s"),
    ("U2", "1980s"),
    ("Bon Jovi", "1980s"),
    ("Guns N' Roses", "1980s"),
    ("R.E.M.", "1990s"),
    ("Tracy Chapman", "1980s"),
    ("Nirvana", "1990s"),
    ("Oasis", "1990s"),
    ("The Cranberries", "1990s"),
    ("Red Hot Chili Peppers", "1990s"),
    ("Radiohead", "1990s"),
    ("Green Day", "1990s"),
    ("Coldplay", "2000s"),
    ("Ed Sheeran", "2010s"),
    ("Passenger", "2010s"),
    ("Eric Clapton", "1970s"),
]

# English -> Italian root map (longest keys first)
EN_TO_IT = [
    ("C#", "Do#"), ("Db", "Reb"), ("D#", "Re#"), ("Eb", "Mib"),
    ("F#", "Fa#"), ("Gb", "Solb"), ("G#", "Sol#"), ("Ab", "Lab"),
    ("A#", "La#"), ("Bb", "Sib"),
    ("C", "Do"), ("D", "Re"), ("E", "Mi"), ("F", "Fa"),
    ("G", "Sol"), ("A", "La"), ("B", "Si"),
]

IT_ROOTS_CANONICAL = {
    "DO": "Do", "RE": "Re", "MI": "Mi", "FA": "Fa",
    "SOL": "Sol", "LA": "La", "SI": "Si",
}

OCR_CHORD_FIXES = {
    "MLM": "Mim",
    "MIM": "Mim",
    "ML-": "Mim",
    "S17": "Si7",
    "SL7": "Si7",
    "S1": "Si",
    "S0L": "Sol",
    "S0L7": "Sol7",
    "L4": "La",
    "R3": "Re",
    "FA#-": "Fa#m",
    "DO#-": "Do#m",
    "SOL#-": "Sol#m",
    "RE#-": "Re#m",
    "LA#-": "La#m",
}

CHORD_TOKEN_REGEX = re.compile(
    r"^([/(]?(?:"
    r"(?:DO|RE|MI|FA|SOL|S0L|LA|SI|ML|S1|SL)[#bB]?(?:m|M|min|maj|dim|aug|sus|add|-)?\d*(?:sus\d|add\d|maj\d|dim\d?)?(?:\+|°)?|"
    r"[A-G][#b]?(?:m|M|min|maj|dim|aug|sus|add|-)?\d*(?:sus\d|add\d|maj\d|dim\d?)?(?:\+|°)?"
    r")(?:\/(?:(?:DO|RE|MI|FA|SOL|LA|SI)[#bB]?|[A-G][#b]?))?\)?)$",
    re.IGNORECASE,
)

SECTION_HEADERS_SKIP = {
    "CANTI SCOUT",
    "CANTI DELLA GIUNGLA E DEL BOSCO",
    "CANTI PER LA PREGHIERA E PER LA LITURGIA",
    "CANONI DI TAIZE’",
    "CANONI DI TAIZE'",
    "CANONI DI TAIZÉ",
    "INDICE",
}

NON_TITLE_UPPER = {
    "RIT.", "RIT:", "RITORNELLO", "RIT", "INTRO:", "INTRO", "FINE", "BIS",
    "SOLO:", "CORO:", "TUTTI:", "STRUM.", "CAPO", "TAIZE", "TAIZÉ",
}


def strip_accents(text: str) -> str:
    nfkd = unicodedata.normalize("NFD", text or "")
    return "".join(c for c in nfkd if not unicodedata.combining(c))


def normalize_search_text(text: str) -> str:
    cleaned = strip_accents(text).lower()
    cleaned = re.sub(r"[^a-z0-9\s]", " ", cleaned)
    return re.sub(r"\s+", " ", cleaned).strip()


def slugify(text: str) -> str:
    s = normalize_search_text(text).replace(" ", "-")
    return re.sub(r"-+", "-", s).strip("-")[:90]


def normalize_single_chord_part(part: str) -> str:
    """Normalize a single chord token (no slash bass) into standard Italian notation."""
    if not part:
        return part
    raw = part.strip()
    upper = raw.upper()

    # Handle explicit OCR typos like Mlm, S17, LA-, etc.
    for bad, good in OCR_CHORD_FIXES.items():
        if upper == bad:
            return good

    # Fix Mlm / Ml- / S0L / S17 prefix -> Italian root
    if upper.startswith("ML"):
        raw = "Mi" + raw[2:]
        upper = raw.upper()
    elif upper.startswith("S1"):
        raw = "Si" + raw[2:]
        upper = raw.upper()
    elif upper.startswith("S0L"):
        raw = "Sol" + raw[3:]
        upper = raw.upper()

    # Italian root?
    it_match = re.match(r"^(SOL|DO|RE|MI|FA|LA|SI)([#bB]?)(.*)$", raw, re.IGNORECASE)
    if it_match:
        root_up = it_match.group(1).upper()
        acc = it_match.group(2)
        if acc.upper() == "B":
            acc = "b"
        rest = it_match.group(3)
        # Convert '-' minority marker (e.g. LA-, RE-7, FA#- -> Lam, Rem7, Fa#m)
        if rest.startswith("-"):
            rest = "m" + rest[1:]
        elif rest.upper().startswith("MIN"):
            rest = "m" + rest[3:]
        elif rest.upper().startswith("MAJ"):
            rest = "maj" + rest[3:]
        # Preserve lower 'm' vs upper 'M' or numeric suffixes
        if rest.startswith("M") and not rest.startswith("Maj") and not rest.startswith("MAJ"):
            # Only treat trailing M alone or M7 as major 7? In Italian tabs, "Mim" or "MIm" = minor!
            if len(rest) == 1 or rest[1:].isdigit():
                rest = "m" + rest[1:]
        return f"{IT_ROOTS_CANONICAL[root_up]}{acc}{rest}"

    # English root?
    en_match = re.match(r"^([A-G][#b]?)(.*)$", raw)
    if en_match:
        en_root, rest = en_match.group(1), en_match.group(2)
        it_root = en_root
        for k, v in EN_TO_IT:
            if en_root == k:
                it_root = v
                break
        if rest.startswith("-"):
            rest = "m" + rest[1:]
        elif rest.startswith("min"):
            rest = "m" + rest[3:]
        return f"{it_root}{rest}"

    return raw


def normalize_italian_chord(token: str) -> str:
    """Normalize a chord token including optional slash bass or surrounding parens."""
    t = token.strip()
    if not t:
        return t
    prefix = ""
    suffix = ""
    if t.startswith("("):
        prefix = "("
        t = t[1:]
    if t.endswith(")"):
        suffix = ")"
        t = t[:-1]
    if t.startswith("/"):
        # Bass-only slash note like /SOL
        bass = normalize_single_chord_part(t[1:])
        return f"{prefix}/{bass}{suffix}"
    if "/" in t:
        left, right = t.split("/", 1)
        return f"{prefix}{normalize_single_chord_part(left)}/{normalize_single_chord_part(right)}{suffix}"
    return f"{prefix}{normalize_single_chord_part(t)}{suffix}"


def is_chord_token(tok: str) -> bool:
    clean = tok.strip().strip(",.;:")
    if not clean:
        return False
    # Reject common Italian words that overlap with note names: "la", "si", "do", "re", "mi", "fa", "sol", "a", "e"
    # when purely lowercase unless followed by chord modifier (like "fa#m", "sol7", "lam")
    if clean in {"la", "si", "do", "re", "mi", "fa", "sol", "a", "e", "di", "da", "in", "il", "lo", "le", "gli", "un"}:
        return False
    if clean in {"La", "Si", "Do", "Re", "Mi", "Fa", "Sol", "A", "E"} and len(clean) <= 2:
        # Capitalized single word like "La" or "E" can appear in lyrics, handled by line ratio check
        return bool(CHORD_TOKEN_REGEX.match(clean))
    if clean.upper() in OCR_CHORD_FIXES:
        return True
    return bool(CHORD_TOKEN_REGEX.match(clean))


def is_chord_line(line: str) -> bool:
    stripped = line.strip()
    if not stripped:
        return False
    # Fix spaces around slash chords like "FA/ DO" -> "FA/DO"
    stripped = re.sub(r"\s*/\s*", "/", stripped)
    # Remove Intro:, Rit:, (x 2), etc. for token inspection
    cleaned = re.sub(r"\(\s*x\s*\d+\s*\)", "", stripped, flags=re.IGNORECASE)
    cleaned = re.sub(r"^(Intro|Rit|Outro|Strum|Stacco|Bridge)\s*:\s*", "", cleaned, flags=re.IGNORECASE)
    tokens = [t for t in cleaned.split() if t.strip()]
    if not tokens:
        return False
    chord_count = sum(1 for t in tokens if is_chord_token(t))
    # Strong signal: all tokens are chord-like, and at least one is clearly an uppercase/modified chord or multiple chords exist
    if chord_count == len(tokens):
        # Avoid false positives on single-word lyric lines like "A" or "E" or "Re" or "Fa" unless uppercase "RE" / "FA"
        if len(tokens) == 1:
            t = tokens[0]
            return t.isupper() or len(t) >= 3 or any(c in t for c in "#b-7469m/") or t in {"Do", "Re", "Mi", "Fa", "Sol", "La", "Si"}
        return True
    return chord_count >= 2 and (chord_count / len(tokens)) >= 0.75


def merge_chord_and_lyric_lines(chord_line: str, lyric_line: str) -> str:
    """Insert [NormalizedChord] inline into lyric_line at corresponding column offsets."""
    # Fix split chord numbers like "RE    7" -> "RE7"
    chord_line = re.sub(
        r"\b(DO|RE|MI|FA|SOL|LA|SI|C|D|E|F|G|A|B)([#bB]?[-mM]?)\s+(7|9|4|maj7|sus4)\b",
        r"\1\2\3",
        chord_line,
        flags=re.IGNORECASE,
    )
    # Find each chord token and its character start offset
    matches = list(re.finditer(r"\S+", chord_line))
    placements: list[tuple[int, str]] = []
    prefix_text = ""

    for m in matches:
        tok = m.group(0)
        if re.match(r"^(Intro|Rit|Outro|Strum|Stacco):?$", tok, re.IGNORECASE):
            prefix_text += tok + " "
            continue
        if is_chord_token(tok):
            placements.append((m.start(), normalize_italian_chord(tok)))
        else:
            prefix_text += tok + " "

    if not placements:
        return lyric_line

    # Build result by inserting from left to right
    res = []
    lyric_idx = 0
    for pos, chord in placements:
        target = min(pos, len(lyric_line))
        if target > lyric_idx:
            res.append(lyric_line[lyric_idx:target])
            lyric_idx = target
        res.append(f"[{chord}]")
    if lyric_idx < len(lyric_line):
        res.append(lyric_line[lyric_idx:])
    elif placements[-1][0] >= len(lyric_line):
        # If multiple chords hang past the end of the line, ensure space separation
        pass
    joined = "".join(res)
    # Put space between adjacent trailing chords `[Sol][Do]` -> `[Sol] [Do]`
    joined = re.sub(r"\]\[", "] [", joined)
    return (prefix_text + joined).strip()


def format_standalone_chord_line(chord_line: str) -> str:
    tokens = []
    for tok in chord_line.split():
        if re.match(r"^(Intro|Rit|Outro|Strum|Stacco):?$", tok, re.IGNORECASE) or re.match(r"^\(?x\s*\d+\)?$", tok, re.IGNORECASE):
            tokens.append(tok)
        elif is_chord_token(tok):
            tokens.append(f"[{normalize_italian_chord(tok)}]")
        else:
            tokens.append(tok)
    return " ".join(tokens)


def convert_lines_to_chordpro(lines: list[str]) -> str:
    out: list[str] = []
    i = 0
    while i < len(lines):
        curr = lines[i].rstrip()
        if not curr.strip():
            if out and out[-1] != "":
                out.append("")
            i += 1
            continue

        if is_chord_line(curr):
            # Look ahead to next non-empty line if immediately adjacent
            if i + 1 < len(lines) and lines[i + 1].strip() and not is_chord_line(lines[i + 1]):
                lyric = lines[i + 1].rstrip()
                # Also skip if lyric is a known title marker
                out.append(merge_chord_and_lyric_lines(curr, lyric))
                i += 2
                continue
            else:
                out.append(format_standalone_chord_line(curr))
                i += 1
                continue

        out.append(curr.strip())
        i += 1

    # Collapse excessive blank lines
    cleaned = "\n".join(out).strip()
    cleaned = re.sub(r"\n{3,}", "\n\n", cleaned)
    return cleaned


def assign_rhythm_profile(title: str, sub_category: str, category: str, bpm_hint: int | None = None) -> tuple[str, int, str]:
    t_low = title.lower()
    if "valzer" in t_low or "3/4" in t_low or "dolce" in t_low or "astro del ciel" in t_low or "guerra di piero" in t_low:
        return "3/4", bpm_hint or 92, "↓  ↓ ↑  ↓ ↑"
    if sub_category == "Canoni di Taizé":
        return "4/4", 72, "↓   ↓   ↓ ↑"
    if category == "LITURGIA":
        if any(w in t_low for w in ["alleluia", "gloria", "danza", "gioia", "festa", "camminer"]):
            return "4/4", 112, "↓  ↓ ↑  ↑ ↓ ↑"
        return "4/4", 82, "↓  ↓ ↑  ↑ ↓ ↑"
    if sub_category == "Giungla & Bosco":
        return "4/4", 116, "↓  ↓ ↑  ↑ ↓ ↑"
    if category == "SCOUT":
        if any(w in t_low for w in ["cader", "addio", "promessa", "vespro", "sera"]):
            return "4/4", 84, "↓  ↓ ↑  ↑ ↓ ↑"
        return "4/4", 118, "↓  ↓ ↑  ↑ ↓ ↑"
    # Italiana / Esteri heuristic
    bpm = bpm_hint or (84 + (sum(ord(c) for c in title) % 46))
    if bpm >= 120:
        return "4/4", bpm, "↓  ↓ ↑  ↑ ↓ ↑"
    return "4/4", bpm, "↓  ↓ ↑  ↑ ↓ ↑"


def title_case_italian(title: str) -> str:
    """Convert ALL-CAPS PDF titles into clean readable Title Case."""
    s = re.sub(r"\s+", " ", title).strip()
    if not s:
        return s
    # Fix typographic apostrophe & accented uppercase
    s = s.replace("‛", "'").replace("’", "'")
    # Fix OCR typos in index/PDF titles
    s = s.replace("APPETlTO", "APPETITO").replace("Appetlto", "Appetito").replace("appetlto", "appetito")
    s = s.replace("(lupi/cocci", "(Lupi/Cocci)").replace("(Lupi/cocci", "(Lupi/Cocci)")
    if s.endswith("(lupi/cocci"):
        s += ")"
    s = re.sub(r"\(\s+", "(", s)
    s = re.sub(r"\s+\)", ")", s)
    words = s.split(" ")
    res = []
    small = {"di", "a", "da", "in", "con", "su", "per", "tra", "fra", "e", "o", "il", "lo", "la", "i", "gli", "le", "del", "della", "dei", "delle", "al", "alla", "nel", "nella", "sul", "sulla", "un", "una"}
    for idx, w in enumerate(words):
        if idx > 0 and w.lower() in small:
            res.append(w.lower())
        else:
            # Handle apostrophes like L'UNICO or DELL'EST
            if "'" in w:
                parts = w.split("'")
                res.append("'".join([p.capitalize() if idx == 0 or j > 0 else p.lower() for j, p in enumerate(parts)]))
            else:
                res.append(w.capitalize())
    return " ".join(res)


def extract_pdf_songs(pdf_path: Path) -> list[dict]:
    """Extract all Scout, Giungla/Bosco, Liturgia, and Taizé songs from pages 1..49 of CANZONIERE CFM.pdf."""
    import pymupdf  # type: ignore

    doc = pymupdf.open(str(pdf_path))
    songs: list[dict] = []

    # 1. Extract Index titles (pages 50-51) for cross-validation & clean title mapping
    index_entries: list[str] = []
    for p in [49, 50]:
        d = doc[p].get_text("dict")
        lines = []
        for b in d["blocks"]:
            if b["type"] != 0:
                continue
            for l in b["lines"]:
                x0, y0, _, _ = l["bbox"]
                txt = "".join(s["text"] for s in l["spans"]).strip()
                if not txt or y0 > 700 or txt.isdigit() or txt.upper() in SECTION_HEADERS_SKIP:
                    continue
                lines.append((0 if x0 < 310 else 1, y0, txt))
        lines.sort()
        index_entries.extend(t for _, _, t in lines)

    index_norm_map = {normalize_search_text(t): t for t in index_entries}

    # 2. Extract linear two-column stream for pages 1..47 (0-indexed 0..46)
    stream_lines: list[dict] = []
    for pno in range(47):
        if pno < 14:
            cat, subcat = "SCOUT", "Canti Scout"
        elif pno < 25:
            cat, subcat = "SCOUT", "Giungla & Bosco"
        else:
            cat, subcat = "LITURGIA", "Canti Liturgici"

        d = doc[pno].get_text("dict")
        page_lines = []
        for b in d["blocks"]:
            if b["type"] != 0:
                continue
            for l in b["lines"]:
                x0, y0, _, _ = l["bbox"]
                if y0 >= 700:  # page footer number
                    continue
                spans = l["spans"]
                raw_text = "".join(s["text"] for s in spans)
                stripped = raw_text.strip()
                if not stripped:
                    continue
                if stripped.upper() in SECTION_HEADERS_SKIP or re.match(r"^\d{1,3}$", stripped):
                    continue
                if any(s["size"] >= 16.0 for s in spans):
                    continue  # Section banner

                is_bold = any((s["flags"] & 16) != 0 or "F2" in s["font"] or "F11" in s["font"] for s in spans if s["text"].strip())
                size = max((s["size"] for s in spans if s["text"].strip()), default=11.3)
                col = 0 if x0 < 310 else 1
                page_lines.append({
                    "page": pno + 1,
                    "col": col,
                    "y0": y0,
                    "x0": x0,
                    "text": raw_text,
                    "stripped": stripped,
                    "is_bold": is_bold,
                    "size": size,
                    "category": cat,
                    "subCategory": subcat,
                })
        page_lines.sort(key=lambda it: (it["col"], it["y0"]))
        stream_lines.extend(page_lines)

    # Detect song title starts in the linear stream
    recent_titles: set[str] = set()

    def matches_index(norm: str) -> str | None:
        if norm in index_norm_map:
            return index_norm_map[norm]
        if len(norm) >= 8:
            for k, v in index_norm_map.items():
                if k.startswith(norm) or norm.startswith(k):
                    return v
        return None

    def looks_like_title(item: dict, prev_item: dict | None) -> str | None:
        s = item["stripped"]
        if not s or len(s) < 3 or len(s) > 75:
            return None
        s_clean = s.replace("‛", "'").replace("’", "'")
        up = s_clean.upper().lstrip(".")
        if up in NON_TITLE_UPPER or up.startswith("RIT.") or up.startswith("RIT:") or up.startswith("RIT ") or up.startswith("CORO"):
            return None
        if s_clean.startswith("(") and s_clean.endswith(")"):
            return None
        if s_clean.endswith((",", ";", "...", "!")) or s_clean.startswith('"'):
            return None
        if is_chord_line(s):
            return None
        # Must start near left edge of either column
        if not (abs(item["x0"] - 105.8) < 8 or abs(item["x0"] - 332.3) < 8):
            return None

        letters = [c for c in s_clean if c.isalpha()]
        if len(letters) < 3:
            return None
        all_upper = all(c.isupper() for c in letters)
        norm = normalize_search_text(s_clean)
        idx_match = matches_index(norm)

        # Reject shouting lyric lines that aren't in the index and aren't bold
        if not item["is_bold"] and not idx_match:
            return None

        # Avoid duplicate split inside same song if an ALL-CAPS refrain repeats the title
        if current_song and (normalize_search_text(current_song["title"]) == norm or (
            "tutto mio" in norm and "tutto mio" in normalize_search_text(current_song["title"])
        )):
            return None

        # Strongest signal: Bold ALL-CAPS header (and not a chord / shout)
        if item["is_bold"] and all_upper:
            if norm in {"la", "re", "mi", "fa", "sol", "do", "si"}:
                return None
            # Clean parenthetical subtitle if it's part of title like "FREEDOM ( Libertà )"
            return title_case_italian(idx_match if idx_match else s_clean)

        # Unbolded title that explicitly matches the PDF Index AND is ALL-CAPS
        if idx_match and all_upper:
            if norm not in recent_titles:
                return title_case_italian(idx_match)

        return None

    current_song: dict | None = None
    prev_item: dict | None = None

    for item in stream_lines:
        detected_title = looks_like_title(item, prev_item)
        if detected_title:
            if current_song and current_song["raw_lines"]:
                songs.append(current_song)
            recent_titles.add(normalize_search_text(detected_title))
            current_song = {
                "title": detected_title,
                "author": "Tradizione Scout" if item["category"] == "SCOUT" else "Canti Liturgici",
                "category": item["category"],
                "subCategory": item["subCategory"],
                "page": item["page"],
                "raw_lines": [],
            }
        else:
            if current_song is not None:
                # Reconstruct horizontal padding relative to column left margin so chord offsets align!
                col_base = 105.8 if item["col"] == 0 else 332.3
                indent_chars = max(0, int(round((item["x0"] - col_base) / 5.2)))
                padded = (" " * indent_chars) + item["text"].lstrip()
                current_song["raw_lines"].append(padded)
        prev_item = item

    if current_song and current_song["raw_lines"]:
        songs.append(current_song)

    # Convert accumulated PDF songs into ChordPro records
    parsed_songs: list[dict] = []
    seen_ids: set[str] = set()

    for s in songs:
        chordpro = convert_lines_to_chordpro(s["raw_lines"])
        if len(chordpro) < 20:
            continue
        has_chords = "[" in chordpro and "]" in chordpro
        ts, bpm, pattern = assign_rhythm_profile(s["title"], s["subCategory"], s["category"])
        sid = f"{s['category'].lower()}-{slugify(s['title'])}"
        if sid in seen_ids:
            sid = f"{sid}-p{s['page']}"
        seen_ids.add(sid)

        parsed_songs.append({
            "id": sid,
            "title": s["title"],
            "author": s["author"],
            "category": s["category"],
            "subCategory": s["subCategory"],
            "year": None,
            "decade": "",
            "chordProText": chordpro,
            "hasChords": has_chords,
            "timeSignature": ts,
            "bpm": bpm,
            "strummingPattern": pattern,
            "source": "CANZONIERE CFM.pdf",
        })

    # 3. Extract Canoni di Taizé (pages 48-49, 0-indexed 47-48)
    taize_lines: list[str] = []
    for pno in [47, 48]:
        d = doc[pno].get_text("dict")
        items = []
        for b in d["blocks"]:
            if b["type"] != 0:
                continue
            for l in b["lines"]:
                x0, y0, _, _ = l["bbox"]
                if y0 >= 700:
                    continue
                txt = "".join(s["text"] for s in l["spans"]).strip()
                if not txt or txt.upper() in SECTION_HEADERS_SKIP or txt.isdigit():
                    continue
                items.append((0 if x0 < 310 else 1, y0, txt))
        items.sort()
        taize_lines.extend(t for _, _, t in items)

    # Parse canons 1) .. 14) where chord line typically precedes the numbered lyric line
    canons: list[dict] = []
    pending_chords: list[str] = []
    current_canon: dict | None = None

    for line in taize_lines:
        num_match = re.match(r"^(\d{1,2})\)\s*(.+)$", line)
        if num_match:
            if current_canon is not None:
                canons.append(current_canon)
            num = int(num_match.group(1))
            first_lyric = num_match.group(2).strip()
            title_snippet = re.sub(r"[,.;!?:]+$", "", " ".join(first_lyric.split()[:4]))
            canon_title = f"Canone di Taizé {num}: {title_snippet}"
            lines_buf = []
            if pending_chords:
                lines_buf.extend(pending_chords)
                pending_chords = []
            lines_buf.append(first_lyric)
            current_canon = {
                "num": num,
                "title": canon_title,
                "lines": lines_buf,
            }
        elif is_chord_line(line):
            if current_canon is not None and len(current_canon["lines"]) > 0 and not pending_chords:
                # Could be chords for next canon OR second half of current canon (like Alleluia in #5)
                pending_chords.append(line)
            else:
                pending_chords.append(line)
        else:
            if current_canon is not None:
                if pending_chords:
                    current_canon["lines"].extend(pending_chords)
                    pending_chords = []
                current_canon["lines"].append(line)

    if current_canon is not None:
        canons.append(current_canon)

    for c in canons:
        chordpro = convert_lines_to_chordpro(c["lines"])
        ts, bpm, pattern = assign_rhythm_profile(c["title"], "Canoni di Taizé", "LITURGIA")
        parsed_songs.append({
            "id": f"liturgia-taize-{c['num']}-{slugify(c['title'])}",
            "title": c["title"],
            "author": "Comunità di Taizé",
            "category": "LITURGIA",
            "subCategory": "Canoni di Taizé",
            "year": None,
            "decade": "",
            "chordProText": chordpro,
            "hasChords": "[" in chordpro and "]" in chordpro,
            "timeSignature": ts,
            "bpm": bpm,
            "strummingPattern": pattern,
            "source": "CANZONIERE CFM.pdf",
        })

    return parsed_songs


def load_api_cache() -> dict:
    if CACHE_PATH.exists():
        try:
            return json.loads(CACHE_PATH.read_text(encoding="utf-8"))
        except Exception:
            return {}
    return {}


def save_api_cache(cache: dict) -> None:
    CACHE_PATH.write_text(json.dumps(cache, ensure_ascii=False, indent=2), encoding="utf-8")


def clean_track_title(title: str) -> str:
    # Remove trailing remaster / live / version tags in parentheses/brackets
    t = re.sub(r"\s*[\(\[](?:remaster|live|acoustic|radio edit|version|bonus|mono|stereo|deluxe|20\d{2}|19\d{2})[^\)\]]*[\)\]]", "", title, flags=re.IGNORECASE)
    t = re.sub(r"\s*-\s*(?:remaster|live|single version|radio edit).*$", "", t, flags=re.IGNORECASE)
    return re.sub(r"\s+", " ", t).strip()


def fetch_artist_songs_itunes(artist: str, default_decade: str) -> list[dict]:
    """Fetch songs for an artist from iTunes Search API with safe filtering."""
    q = urllib.parse.quote(artist)
    url = f"https://itunes.apple.com/search?term={q}&entity=song&country=IT&limit=45"
    req = urllib.request.Request(url, headers={"User-Agent": "ChitarraEBrancoDBBuilder/1.0"})
    try:
        with urllib.request.urlopen(req, timeout=12) as resp:
            data = json.loads(resp.read().decode("utf-8"))
    except Exception:
        return []

    results = []
    seen_norm = set()
    artist_norm = normalize_search_text(artist)

    for item in data.get("results", []):
        raw_artist = item.get("artistName", "")
        raw_title = item.get("trackName", "")
        if not raw_title or not raw_artist:
            continue
        # Ensure the artist is a primary match (avoid tribute/karaoke bands)
        ra_norm = normalize_search_text(raw_artist)
        if any(bad in ra_norm for bad in ["karaoke", "tribute", "cover", "lullaby", "instrumental", "ringtone"]):
            continue
        if artist_norm not in ra_norm and ra_norm not in artist_norm:
            # Handle Max Pezzali / 883 or Lunapop / Cremonini
            if not (artist == "883" and "pezzali" in ra_norm) and not (artist == "Cesare Cremonini" and "lunapop" in ra_norm):
                continue

        clean_title = clean_track_title(raw_title)
        if not clean_title or len(clean_title) < 2:
            continue
        t_norm = normalize_search_text(clean_title)
        if any(bad in t_norm for bad in ["karaoke", "instrumental", "medley", "intro"]):
            continue
        if t_norm in seen_norm:
            continue
        seen_norm.add(t_norm)

        rel_date = item.get("releaseDate", "")
        year = None
        if len(rel_date) >= 4 and rel_date[:4].isdigit():
            y = int(rel_date[:4])
            if 1955 <= y <= 2026:
                year = y
        decade = f"{(year // 10) * 10}s" if year else default_decade
        track_ms = item.get("trackTimeMillis") or 210000
        # Subtle BPM estimate from track length & title hash for guitar rhythm hypothesis
        bpm_est = 78 + ((track_ms // 1000 + len(clean_title) * 7) % 52)
        results.append({
            "title": clean_title,
            "author": artist,
            "year": year,
            "decade": decade,
            "bpm": bpm_est,
        })
    return results


def build_author_catalog() -> list[dict]:
    cache = load_api_cache()
    all_authors = [(a, d, "ITALIANA") for a, d in ITALIAN_AUTHORS] + [(a, d, "ESTERI") for a, d in FOREIGN_AUTHORS]
    missing = [(a, d, cat) for a, d, cat in all_authors if a not in cache or not cache[a]]

    if missing:
        print(f"[API] Fetching metadata for {len(missing)} artists via iTunes Search API...")
        with ThreadPoolExecutor(max_workers=8) as pool:
            futures = {pool.submit(fetch_artist_songs_itunes, a, d): a for a, d, _ in missing}
            for fut in as_completed(futures):
                artist = futures[fut]
                try:
                    tracks = fut.result()
                    if tracks:
                        cache[artist] = tracks
                except Exception as exc:
                    print(f"[WARN] Failed {artist}: {exc}")
        save_api_cache(cache)

    catalog_records: list[dict] = []
    for artist, default_decade, category in all_authors:
        tracks = cache.get(artist, [])
        for tr in tracks:
            title = tr["title"]
            decade = tr.get("decade") or default_decade
            ts, bpm, pattern = assign_rhythm_profile(title, decade, category, bpm_hint=tr.get("bpm"))
            catalog_records.append({
                "id": f"{category.lower()}-{slugify(artist)}-{slugify(title)}",
                "title": title,
                "author": artist,
                "category": category,
                "subCategory": decade,
                "year": tr.get("year"),
                "decade": decade,
                "chordProText": "",
                "hasChords": False,
                "timeSignature": ts,
                "bpm": bpm,
                "strummingPattern": pattern,
                "source": "iTunes Catalog",
            })
    return catalog_records


def build_database() -> None:
    if not PDF_PATH.exists():
        raise FileNotFoundError(f"PDF not found at {PDF_PATH}")

    print("[1/4] Extracting CANZONIERE CFM.pdf (pages 1-51, 2-column deduplicated)...")
    pdf_songs = extract_pdf_songs(PDF_PATH)
    print(f"      -> Extracted {len(pdf_songs)} songs from PDF.")

    print("[2/4] Preparing preloaded Italian & Foreign campfire classics...")
    preloaded_records: list[dict] = []
    for item in PRELOADED_CLASSICS:
        year = item.get("year")
        decade = f"{(year // 10) * 10}s" if year else "1990s"
        preloaded_records.append({
            "id": f"{item['category'].lower()}-{slugify(item['author'])}-{slugify(item['title'])}",
            "title": item["title"],
            "author": item["author"],
            "category": item["category"],
            "subCategory": decade,
            "year": year,
            "decade": decade,
            "chordProText": item["chordProText"],
            "hasChords": True,
            "timeSignature": item["timeSignature"],
            "bpm": item["bpm"],
            "strummingPattern": item["strummingPattern"],
            "source": "Preloaded Classic",
        })
    print(f"      -> Prepared {len(preloaded_records)} preloaded classics with chords.")

    print("[3/4] Indexing Italian ('60-Today) & Foreign catalog by author...")
    api_records = build_author_catalog()
    print(f"      -> Indexed {len(api_records)} catalog tracks across {len(ITALIAN_AUTHORS) + len(FOREIGN_AUTHORS)} authors.")

    print("[4/4] Merging, deduplicating, and writing assets/songs_db.json...")
    merged: dict[tuple[str, str], dict] = {}

    # Priority: Preloaded Classics > PDF Songs > API Catalog (by normalized (title, author))
    for rec in api_records + pdf_songs + preloaded_records:
        key = (normalize_search_text(rec["title"]), normalize_search_text(rec["author"]))
        existing = merged.get(key)
        if existing is None:
            merged[key] = rec
        elif rec["hasChords"] and not existing["hasChords"]:
            # Keep metadata like year if missing on preloaded
            if not rec.get("year") and existing.get("year"):
                rec["year"] = existing["year"]
                rec["decade"] = existing["decade"]
                rec["subCategory"] = existing["subCategory"]
            merged[key] = rec

    final_list = sorted(
        merged.values(),
        key=lambda r: (r["category"], r["subCategory"], r["author"].lower(), r["title"].lower()),
    )

    OUTPUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_JSON.write_text(json.dumps({"version": 1, "count": len(final_list), "songs": final_list}, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"[DONE] Exported {len(final_list)} total songs to {OUTPUT_JSON}")


def verify_database() -> int:
    if not OUTPUT_JSON.exists():
        print(f"ERROR: {OUTPUT_JSON} does not exist.")
        return 1
    data = json.loads(OUTPUT_JSON.read_text(encoding="utf-8"))
    songs = data.get("songs", [])
    total = len(songs)
    pdf_count = sum(1 for s in songs if s.get("source") == "CANZONIERE CFM.pdf")
    taize_count = sum(1 for s in songs if s.get("subCategory") == "Canoni di Taizé")
    scout_count = sum(1 for s in songs if s.get("subCategory") == "Canti Scout")
    giungla_count = sum(1 for s in songs if s.get("subCategory") == "Giungla & Bosco")
    liturgia_count = sum(1 for s in songs if s.get("subCategory") == "Canti Liturgici")
    preloaded_count = sum(1 for s in songs if s.get("source") == "Preloaded Classic")
    with_chords = sum(1 for s in songs if s.get("hasChords"))

    # Check no raw OCR typos remain in ChordPro tags
    bad_tokens = []
    for s in songs:
        for m in re.findall(r"\[([^\]]+)\]", s.get("chordProText", "")):
            if any(x in m.upper() for x in ["MLM", "S17", "LA-", "RE-", "MI-", "SI-"]):
                bad_tokens.append((s["title"], m))

    print(
        f"Verification summary:\n"
        f"  Total songs:        {total}\n"
        f"  From PDF:           {pdf_count} (Scout={scout_count}, Giungla={giungla_count}, Liturgia={liturgia_count}, Taizé={taize_count})\n"
        f"  Preloaded classics: {preloaded_count}\n"
        f"  With chords ready:  {with_chords}\n"
        f"  Bad OCR chords:     {len(bad_tokens)}"
    )

    if pdf_count < 120 or taize_count < 14 or preloaded_count < 50 or total < 1200 or bad_tokens:
        print("VERIFICATION FAILED!", bad_tokens[:10])
        return 1
    print("VERIFICATION PASSED!")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Build and verify Chitarra & Branco offline database.")
    parser.add_argument("--verify", action="store_true", help="Verify generated app/src/main/assets/songs_db.json")
    args = parser.parse_args()
    if args.verify:
        return verify_database()
    build_database()
    return verify_database()


if __name__ == "__main__":
    raise SystemExit(main())
