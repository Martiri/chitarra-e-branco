"""Ricostruisce e valida i 71 Classici Precaricati con testi fedeli da LRCLIB.

Uso:
    python3 tools/fetch_faithful_classics.py
"""

from __future__ import annotations

import json
import pprint
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
TOOLS_DIR = ROOT_DIR / "tools"
CACHE_PATH = TOOLS_DIR / ".classics_cache.json"
PRELOADED_PATH = TOOLS_DIR / "preloaded_classics.py"

sys.path.insert(0, str(TOOLS_DIR))
from harmonic_aligner import CHORD_RE, align_progression_to_lyrics
from preloaded_classics import PRELOADED_CLASSICS

UA = "ChitarraEBranco/1.4.0 (https://github.com/Martiri/chitarra-e-branco)"


def _http_get_json(url: str, timeout: int = 12) -> dict | list | None:
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    for attempt in range(2):
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                if resp.status == 200:
                    return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, ValueError, OSError):
            if attempt == 0:
                time.sleep(0.35)
    return None


def _clean_title_for_query(title: str) -> str:
    return re.sub(r"\s*\([^)]*\)\s*", " ", title).strip()


def _pick_best_result(results: list, author: str) -> dict | None:
    author_tokens = {w.lower() for w in re.findall(r"[a-zA-ZÀ-ÿ]{3,}", author)}
    best: dict | None = None
    best_score = -1
    for item in results:
        if not isinstance(item, dict):
            continue
        lyrics = item.get("syncedLyrics") or item.get("plainLyrics") or ""
        if len([ln for ln in lyrics.splitlines() if ln.strip()]) < 10:
            continue
        artist_low = str(item.get("artistName", "")).lower()
        score = 0
        if any(tok in artist_low for tok in author_tokens):
            score += 10
        if item.get("syncedLyrics"):
            score += 3
        if score > best_score:
            best_score = score
            best = item
    return best


def fetch_lrclib(title: str, author: str) -> dict | None:
    q_title = _clean_title_for_query(title)
    q_author = author.split(",")[0].split("&")[0].strip()

    # 1. /api/get
    params = urllib.parse.urlencode({"artist_name": q_author, "track_name": q_title})
    data = _http_get_json(f"https://lrclib.net/api/get?{params}")
    if isinstance(data, dict) and (data.get("syncedLyrics") or data.get("plainLyrics")):
        return data

    # 2. /api/search?q=author+title
    params2 = urllib.parse.urlencode({"q": f"{q_author} {q_title}"})
    results2 = _http_get_json(f"https://lrclib.net/api/search?{params2}")
    if isinstance(results2, list):
        hit = _pick_best_result(results2, q_author)
        if hit:
            return hit

    # 3. /api/search?track_name=title fallback (e.g. Ligabue vs Luciano Ligabue)
    for param_key in ("track_name", "q"):
        params3 = urllib.parse.urlencode({param_key: q_title})
        results3 = _http_get_json(f"https://lrclib.net/api/search?{params3}")
        if isinstance(results3, list):
            hit = _pick_best_result(results3, q_author)
            if hit:
                return hit
    return None


def extract_chords_from_existing(chordpro_text: str) -> tuple[list[str], list[str]]:
    """Estrae progressione strofa e ritornello dallo spartito esistente."""
    verse_chords: list[str] = []
    chorus_chords: list[str] = []
    in_chorus = False
    for raw in chordpro_text.splitlines():
        s = raw.strip()
        if not s:
            in_chorus = False
            continue
        if re.match(r"^(Rit\.?|Ritornello|Coro|Chorus)\b", s, re.IGNORECASE):
            in_chorus = True
        found = CHORD_RE.findall(s)
        if found:
            if in_chorus:
                chorus_chords.extend(found)
            else:
                verse_chords.extend(found)
    if not verse_chords and chorus_chords:
        verse_chords = list(chorus_chords)
    if not verse_chords:
        verse_chords = ["Do", "Sol", "Lam", "Fa"]
    return verse_chords, chorus_chords


def load_cache() -> dict:
    if CACHE_PATH.exists():
        try:
            return json.loads(CACHE_PATH.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError, ValueError):
            return {}
    return {}


def save_cache(cache: dict) -> None:
    CACHE_PATH.write_text(json.dumps(cache, ensure_ascii=False, indent=2), encoding="utf-8")


def process_song(item: dict, cache: dict) -> tuple[str, dict | None]:
    key = f"{item['author']}::{item['title']}"
    if cache.get(key):
        return key, cache[key]
    time.sleep(0.25)
    res = fetch_lrclib(item["title"], item["author"])
    return key, res


def main() -> int:
    cache = load_cache()
    missing_keys = [
        item for item in PRELOADED_CLASSICS
        if not cache.get(f"{item['author']}::{item['title']}")
    ]
    if missing_keys:
        print(f"Fetching {len(missing_keys)} classics from lrclib.net...")
        with ThreadPoolExecutor(max_workers=2) as ex:
            futs = [ex.submit(process_song, it, cache) for it in missing_keys]
            for fut in as_completed(futs):
                key, res = fut.result()
                cache[key] = res
        save_cache(cache)

    updated: list[dict] = []
    matched = 0
    for item in PRELOADED_CLASSICS:
        key = f"{item['author']}::{item['title']}"
        lrc_data = cache.get(key)
        verse_chords, chorus_chords = extract_chords_from_existing(item["chordProText"])

        if isinstance(lrc_data, dict):
            lyrics_src = lrc_data.get("syncedLyrics") or lrc_data.get("plainLyrics") or ""
            lines_count = len([ln for ln in lyrics_src.splitlines() if ln.strip()])
            if lines_count >= 10:
                matched += 1
                new_cp = align_progression_to_lyrics(
                    lyrics_src,
                    verse_chords=verse_chords,
                    chorus_chords=chorus_chords,
                    bpm=int(item.get("bpm", 100)),
                    time_signature=str(item.get("timeSignature", "4/4")),
                )
                new_item = dict(item)
                new_item["chordProText"] = new_cp
                updated.append(new_item)
                continue

        updated.append(dict(item))

    header = (
        '"""Preloaded campfire classics (Italian \'60-Today & Foreign) with faithful lyrics and chords."""\n\n'
        "# Generated/updated by tools/fetch_faithful_classics.py\n\n"
        "PRELOADED_CLASSICS = "
    )
    PRELOADED_PATH.write_text(header + pprint.pformat(updated, width=110, sort_dicts=False) + "\n", encoding="utf-8")
    print(f"Updated {len(updated)} classics ({matched}/{len(updated)} matched with faithful LRCLIB lyrics).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
