#!/usr/bin/env python3
"""Ground-truth checker for agent-written audits, bug boards and plans.

Agents hallucinate most often in *citations*: a real-sounding file path, a line
number from an older snapshot, or a symbol that lives somewhere else. This tool
mechanically re-reads every `path:line` citation in a Markdown document against
the current working tree and reports, per finding:

  PATH      the cited file does not exist (suggests same-basename candidates)
  RANGE     the cited line is past the end of the file
  DRIFT     a backticked symbol from the finding exists in the file, but not
            within the cited lines (stale line numbers / older snapshot)
  ABSENT    a backticked symbol from the finding is not in the file at all
  OK        at least one symbol from the finding sits inside the cited lines
  UNCHECKED the range exists but the finding names no symbol to anchor it

It does not decide whether a finding is *true* - only whether the evidence the
finding points at is really there. A finding that fails here must be re-derived
from source before anyone acts on it.

Recognised citation shapes (all common in this repo's docs):
  `app/src/.../PlayerManager.kt` (Lines 108-125)
  `app/src/.../PlayerViewModel.kt` (Line 472)
  `PlayerManager.kt:108-125`         (basename; resolved if unique)
  PlayerManager.kt:54
Inline follow-ups such as (`line 120`) or (`lines 776-779`) are attributed to the
most recent file cited in the same finding.

Usage:
  python3 tools/verify_citations.py DOC.md [DOC.md ...] [--slack N] [--quiet]
  python3 tools/verify_citations.py --selftest

Exit code: 0 when every citation is OK, 1 otherwise (so it can gate CI or a
pre-commit hook on newly added audit docs).
"""
from __future__ import annotations

import argparse
import os
import re
import sys
import tempfile
from dataclasses import dataclass, field
from pathlib import Path

SOURCE_EXT = r"(?:kt|kts|java|xml|py|js|ts|gradle|toml|yml|yaml|json|pro)"
DASH = r"[-\u2013\u2014]"

# `full/or/base.kt` (Lines 1-2)  |  `base.kt:1-2`  |  base.kt:1
CITE_RE = re.compile(
    rf"`?(?P<path>[\w./-]+\.{SOURCE_EXT})`?"
    rf"(?:\s*\((?:Lines?|L)\s*(?P<a1>\d+)(?:\s*{DASH}\s*(?P<b1>\d+))?"
    rf"(?P<more>(?:\s*,\s*\d+(?:\s*{DASH}\s*\d+)?)*)\s*\)"
    rf"|:(?P<a2>\d+)(?:{DASH}(?P<b2>\d+))?)",
)
INLINE_LINE_RE = re.compile(rf"`?\blines?\s+(?P<a>\d+)(?:\s*{DASH}\s*(?P<b>\d+))?`?", re.I)
EXTRA_RANGE_RE = re.compile(rf"(\d+)(?:\s*{DASH}\s*(\d+))?")
TICK_RE = re.compile(r"`([^`\n]{2,80})`")
IDENT_RE = re.compile(r"^@?[A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z_][A-Za-z0-9_]*)*(?:\(\))?$")
CODE_WORD_RE = re.compile(r"[A-Za-z_][A-Za-z0-9_]*")
CALL_RE = re.compile(r"\b([a-z]+[A-Z][A-Za-z0-9_]*)\(\)")
FINDING_SPLIT_RE = re.compile(r"^(?=#{2,6}\s|\|)", re.M)

IGNORE_SYMBOLS = {
    "true", "false", "null", "val", "var", "fun", "suspend", "private", "internal",
    "public", "override", "return", "if", "else", "when", "try", "catch", "finally",
    "http", "https", "Int", "Long", "String", "Boolean", "Unit", "Any", "List", "Map",
}
EXCLUDED_DIRS = {".git", "build", ".gradle", "node_modules", ".kotlin", "__pycache__"}


@dataclass
class Citation:
    raw_path: str
    ranges: list[tuple[int, int]]
    doc_line: int
    symbols: list[str] = field(default_factory=list)


@dataclass
class Result:
    cite: Citation
    status: str
    detail: str


def index_repo(root: Path) -> dict[str, list[Path]]:
    by_name: dict[str, list[Path]] = {}
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDED_DIRS]
        for name in filenames:
            by_name.setdefault(name, []).append(Path(dirpath, name).relative_to(root))
    return by_name


def parse_ranges(a: str | None, b: str | None, more: str | None = None) -> list[tuple[int, int]]:
    out: list[tuple[int, int]] = []
    if a:
        lo = int(a)
        out.append((lo, int(b) if b else lo))
    for m in EXTRA_RANGE_RE.finditer(more or ""):
        lo = int(m.group(1))
        out.append((lo, int(m.group(2)) if m.group(2) else lo))
    return out


def symbols_in(text: str) -> list[str]:
    seen: list[str] = []
    for tok in TICK_RE.findall(text):
        tok = tok.strip()
        if re.search(rf"\.{SOURCE_EXT}\b", tok) or re.match(r"^lines?\s+\d", tok, re.I):
            continue
        if IDENT_RE.match(tok):
            # `Foo.bar()` -> the most specific segment; qualifiers are often prose
            names = [tok.removesuffix("()").lstrip("@").split(".")[-1]]
        else:
            # a code snippet such as `bindJob?.cancel()`: every identifier-looking word
            names = [w for w in CODE_WORD_RE.findall(tok) if len(w) >= 4]
        for name in names:
            if name not in IGNORE_SYMBOLS and len(name) >= 3 and name not in seen:
                seen.append(name)
    # un-backticked calls in headings/prose, e.g. "startAsForeground() never paired"
    for name in CALL_RE.findall(text):
        if name not in IGNORE_SYMBOLS and name not in seen:
            seen.append(name)
    return seen


def extract(doc: str) -> list[Citation]:
    cites: list[Citation] = []
    offset = 0
    for block in FINDING_SPLIT_RE.split(doc):
        block_start_line = doc.count("\n", 0, offset) + 1
        offset += len(block)
        block_cites: list[Citation] = []
        for m in CITE_RE.finditer(block):
            ranges = parse_ranges(m["a1"], m["b1"], m["more"]) or parse_ranges(m["a2"], m["b2"])
            if not ranges:
                continue
            line = block_start_line + block.count("\n", 0, m.start())
            block_cites.append(Citation(m["path"], ranges, line))
        if not block_cites:
            continue
        # inline "(`line 120`)" belongs to the last file cited in the finding
        for m in INLINE_LINE_RE.finditer(block):
            before = block[: m.start()]
            if CITE_RE.search(block[max(0, m.start() - 12): m.end()]):
                continue
            owners = [c for c in block_cites if block_start_line + before.count("\n") >= c.doc_line]
            if owners:
                owners[-1].ranges.extend(parse_ranges(m["a"], m["b"]))
        syms = symbols_in(block)
        for c in block_cites:
            c.symbols = syms
        cites.extend(block_cites)
    return cites


def resolve(root: Path, raw: str, by_name: dict[str, list[Path]]) -> tuple[Path | None, str]:
    p = root / raw
    if "/" in raw and p.is_file():
        return Path(raw), ""
    cands = by_name.get(Path(raw).name, [])
    if "/" not in raw and len(cands) == 1:
        return cands[0], ""
    if not cands:
        return None, "no file with that name in the tree"
    hint = ", ".join(str(c) for c in cands[:3])
    if "/" in raw:
        return None, f"path does not exist; same basename at: {hint}"
    return None, f"ambiguous basename; candidates: {hint}"


def check(root: Path, cites: list[Citation], slack: int) -> list[Result]:
    by_name = index_repo(root)
    cache: dict[Path, list[str]] = {}
    results: list[Result] = []
    for c in cites:
        rel, why = resolve(root, c.raw_path, by_name)
        if rel is None:
            results.append(Result(c, "PATH", why))
            continue
        lines = cache.setdefault(rel, (root / rel).read_text(errors="replace").splitlines())
        n = len(lines)
        bad = [r for r in c.ranges if r[0] > n]
        if bad:
            results.append(Result(c, "RANGE", f"{rel} has {n} lines; cited {bad}"))
            continue
        window: set[int] = set()
        for lo, hi in c.ranges:
            window.update(range(max(1, lo - slack), min(n, hi + slack) + 1))
        stem = rel.stem
        syms = [s for s in c.symbols if s != stem]  # the class named after the file proves nothing
        if not syms:
            results.append(Result(c, "UNCHECKED", f"{rel}: range exists; no backticked symbol to anchor it"))
            continue
        hits: dict[str, list[int]] = {}
        for s in syms:
            pat = re.compile(rf"\b{re.escape(s)}\b")
            found = [i for i, l in enumerate(lines, 1) if pat.search(l)]
            if found:
                hits[s] = found
        anchored = [s for s, h in hits.items() if window.intersection(h)]
        if anchored:
            results.append(Result(c, "OK", f"{rel}: anchored by {anchored[:4]}"))
        elif hits:
            where = "; ".join(
                f"{s}@{','.join(map(str, h[:4]))}{'...' if len(h) > 4 else ''}" for s, h in list(hits.items())[:4]
            )
            results.append(Result(c, "DRIFT", f"{rel}: no finding symbol inside cited lines -> {where}"))
        else:
            results.append(Result(c, "ABSENT", f"{rel}: none of {syms[:5]} occur in this file"))
    return results


def report(doc_name: str, results: list[Result], quiet: bool) -> int:
    failures = [r for r in results if r.status not in ("OK", "UNCHECKED")]
    for r in results:
        if quiet and r.status in ("OK", "UNCHECKED"):
            continue
        rng = ",".join(f"{a}-{b}" if a != b else str(a) for a, b in r.cite.ranges)
        print(f"{doc_name}:{r.cite.doc_line}: {r.status:9} {r.cite.raw_path}:{rng}  {r.detail}")
    counts: dict[str, int] = {}
    for r in results:
        counts[r.status] = counts.get(r.status, 0) + 1
    summary = ", ".join(f"{k}={v}" for k, v in sorted(counts.items()))
    print(f"{doc_name}: {len(results)} citations -> {summary or 'none found'}")
    return len(failures)


def selftest() -> int:
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        src = root / "app/src/main/java/x"
        src.mkdir(parents=True)
        (src / "Player.kt").write_text(
            "class Player {\n"                       # 1
            "    @Volatile var main: Any? = null\n"  # 2
            "    var engineKind: Int? = null\n"      # 3
            "    fun releaseMain() { main = null }\n"  # 4
            "}\n"
        )
        doc = (
            "### A\n- **File / Line:** `app/src/main/java/x/Player.kt` (Line 3)\n"
            "- `engineKind` is not volatile.\n\n"
            "### B\n- **File / Line:** `app/src/main/java/y/Player.kt` (Line 3)\n\n"
            "### C\n- `Player.kt:40` `releaseMain()` leaks.\n\n"
            "### D\n- `Player.kt:1` `engineKind` lacks @Volatile (`line 3`).\n\n"
            "### E\n- `Player.kt:1` `decoderLeak` everywhere.\n\n"
            "### F\n- `Player.kt:1` and `releaseMain`\n"
        )
        got = [r.status for r in check(root, extract(doc), slack=0)]
        want = ["OK", "PATH", "RANGE", "OK", "ABSENT", "DRIFT"]
        ok = got == want
        print(f"selftest: {'PASS' if ok else 'FAIL'} got={got} want={want}")
        return 0 if ok else 1


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("docs", nargs="*")
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--slack", type=int, default=3, help="lines of tolerance around a cited range")
    ap.add_argument("--quiet", action="store_true", help="only print non-OK citations")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args()
    if args.selftest:
        return selftest()
    if not args.docs:
        ap.error("pass at least one Markdown document")
    root = Path(args.root)
    total_bad = 0
    for d in args.docs:
        total_bad += report(d, check(root, extract(Path(d).read_text(errors="replace")), args.slack), args.quiet)
    return 1 if total_bad else 0


if __name__ == "__main__":
    sys.exit(main())
