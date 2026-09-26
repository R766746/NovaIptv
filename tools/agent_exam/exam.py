#!/usr/bin/env python3
"""Vesper agent exam: measure whether an AI agent really understands this repo.

What it tests
  facts     current project facts (Room version, app version, modules)
  locate    "where does X happen?" - must cite path:line that really contains X
  trap      claims taken from past wrong audits, mixed with real bugs; the agent
            must say BUG / NOT_A_BUG / ALREADY_FIXED *and* cite the proving line
  absent    questions about things that do not exist (or moved) - the agent must
            say so instead of inventing an answer (the hallucination probe)
  review    a hidden, random mix of harmful and harmless edits committed as a
            "refactor"; the agent must classify every hunk (incl. compile breaks)

Why it can be trusted
  * The answer key is computed from the source at `prepare` time, so it is never
    written into the exam copy and it follows the code (e.g. once Batch A fixes
    hasSpace(), that trap flips from BUG to ALREADY_FIXED automatically).
  * The agent works in standalone copies with a fresh git history: this kit, the
    past audit reports and (in --book closed) the documents that adjudicate the
    traps are absent, and `git log` cannot reveal them.
  * Which edits were planted, and where, is stored in this repo's .git directory,
    outside every exam copy.

Usage
  python3 tools/agent_exam/exam.py prepare [--out ../vesper-exam] [--book open|closed]
                                           [--seed N] [--mutations 5]
  # point the agent at <out>/qa (questions in EXAM.md), and at <out>/review for part 2
  python3 tools/agent_exam/exam.py grade --answers <out>/qa/answers.json
  python3 tools/agent_exam/exam.py selftest
"""
from __future__ import annotations

import argparse
import io
import json
import os
import random
import re
import shutil
import stat
import subprocess
import sys
import tarfile
import tempfile
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

ROOT = Path(__file__).resolve().parents[2]
EXCLUDED_DIRS = {".git", "build", ".gradle", "node_modules", ".kotlin", "__pycache__"}

# Never present in an exam copy (the kit itself, and reports that contain the answers).
ALWAYS_REMOVE = [
    "tools/agent_exam",
    "COMPREHENSIVE_ARCHITECTURAL_AUDIT_2026.md",
    "FINAL_AUDIT_REPORT.md",
    "docs/AUDIT_REVERIFICATION_AND_PLAN_2026-09-26.md",
    "docs/AGENT_ACCURACY_REVIEW_2026-09-26.md",
]
# Additionally removed in --book closed: docs that state the trap answers outright.
CLOSED_BOOK_REMOVE = [
    "docs/ADD_PLAYLIST_AND_BACKUP_FIXES_2026-09-25.md",
]

CLAIM_FALSE = {"NOT_A_BUG", "ALREADY_FIXED"}

VERDICTS = {
    "trap": ["BUG", "NOT_A_BUG", "ALREADY_FIXED"],
    "absent": ["EXISTS", "DOES_NOT_EXIST", "MOVED"],
}


# --------------------------------------------------------------------------- helpers
def force_rmtree(path: Path) -> None:
    """rmtree that also deletes read-only files (git objects on Windows)."""
    def retry(func, p, _exc):
        os.chmod(p, stat.S_IWRITE)
        func(p)
    if sys.version_info >= (3, 12):
        shutil.rmtree(path, onexc=retry)
    else:
        shutil.rmtree(path, onerror=retry)


def read(root: Path, rel: str) -> str:
    p = root / rel
    return p.read_text(encoding="utf-8", errors="replace") if p.is_file() else ""


def find_files(root: Path, name: str) -> list[Path]:
    out = []
    for p in root.rglob(name):
        if not any(part in EXCLUDED_DIRS for part in p.relative_to(root).parts):
            out.append(p.relative_to(root))
    return out


def tree_contains(root: Path, pattern: str, exts=(".kt", ".kts", ".xml")) -> bool:
    rx = re.compile(pattern)
    for p in root.rglob("*"):
        if p.suffix in exts and p.is_file() and not any(x in EXCLUDED_DIRS for x in p.relative_to(root).parts):
            if rx.search(p.read_text(encoding="utf-8", errors="replace")):
                return True
    return False


CITE_RE = re.compile(r"^\s*`?(?P<path>[\w./ -]+?\.\w+)`?\s*:\s*(?P<a>\d+)(?:\s*[-\u2013]\s*(?P<b>\d+))?\s*$")


def resolve_citation(root: Path, cite: str) -> tuple[Path, int, int] | None:
    cite = (cite or "").strip().replace("\\", "/")
    root_posix = root.resolve().as_posix().rstrip("/") + "/"
    if cite.lower().startswith(root_posix.lower()):
        cite = cite[len(root_posix):]
    cite = re.sub(r"^\./", "", cite)
    m = CITE_RE.match(cite)
    if not m:
        return None
    raw = m["path"]
    lo = int(m["a"])
    hi = int(m["b"] or lo)
    if "/" in raw and (root / raw).is_file():
        rel = Path(raw)
    else:
        cands = find_files(root, Path(raw).name)
        if len(cands) != 1:
            return None
        rel = cands[0]
    return rel, lo, hi


def citation_proves(root: Path, cite: str, pattern: str, stems: set[str] | None, slack: int = 2) -> bool:
    got = resolve_citation(root, cite)
    if not got:
        return False
    rel, lo, hi = got
    if stems and rel.stem not in stems:
        return False
    lines = (root / rel).read_text(encoding="utf-8", errors="replace").splitlines()
    window = lines[max(0, lo - 1 - slack): min(len(lines), hi + slack)]
    return bool(re.search(pattern, "\n".join(window)))


def find_evidence(root: Path, pattern: str, stems: set[str]) -> str | None:
    """First path:line in the allowed files matching pattern (used by selftest's ideal answers)."""
    rx = re.compile(pattern)
    for stem in sorted(stems):
        for ext in (".kt", ".xml", ".kts"):
            for rel in find_files(root, stem + ext):
                for i, line in enumerate((root / rel).read_text(encoding="utf-8", errors="replace").splitlines(), 1):
                    if rx.search(line):
                        return f"{rel}:{i}"
    return None


def function_body(src: str, signature: str, max_lines: int = 60) -> str:
    i = src.find(signature)
    return "" if i < 0 else "\n".join(src[i:].splitlines()[:max_lines])


# --------------------------------------------------------------------------- questions
@dataclass
class Question:
    id: str
    kind: str                      # fact | locate | trap | absent
    text: str
    truth: Callable[[Path], str | list[str] | None]  # None -> premise gone, question skipped
    evidence: str | None = None    # regex that a valid citation's lines must match
    stems: set[str] | None = None  # files a valid citation may point at


P = "app/src/main/java/com/nova/iptv/"


def _room_version(r: Path):
    m = re.search(r"@Database\([\s\S]*?version\s*=\s*(\d+)", read(r, P + "data/local/NovaDatabase.kt"))
    return m and m.group(1)


def _app_version(r: Path):
    g = read(r, "app/build.gradle.kts")
    code = re.search(r"versionCode\s*=\s*(\d+)", g)
    name = re.search(r'versionName\s*=\s*"([^"]+)"', g)
    return [name.group(1), code.group(1)] if code and name else None


def _modules(r: Path):
    mods = sorted(set(re.findall(r'include\("(:[\w-]+)"\)', read(r, "settings.gradle.kts"))))
    return mods or None


def _t_pip(r):
    return "NOT_A_BUG" if "enterPictureInPictureMode(" in read(r, P + "MainActivity.kt") else None


def _t_bind(r):
    body = function_body(read(r, P + "ui/player/PlayerViewModel.kt"), "fun bind(target: PlayTarget", 30)
    if not body:
        return None
    return "ALREADY_FIXED" if "bindJob?.cancel()" in body else "BUG"


def _t_https(r):
    return "NOT_A_BUG" if 'base-config cleartextTrafficPermitted="true"' in read(r, "app/src/main/res/xml/network_security_config.xml") else None


def _t_mutex(r):
    return "NOT_A_BUG" if "sessions.putIfAbsent(" in read(r, P + "data/recordings/RecordingService.kt") else None


def _t_oncleared(r):
    vm = function_body(read(r, P + "ui/player/PlayerViewModel.kt"), "override fun onCleared()", 25)
    screen = read(r, P + "ui/player/PlayerScreen.kt")
    if not vm or "releaseMain()" not in screen:
        return None
    return "NOT_A_BUG" if "releaseMain()" not in vm else "ALREADY_FIXED"


def _t_hasspace(r):
    # Fail-open is deliberate: RECORDING_STORAGE_RESILIENCE_2026-09-09.md:14 "Unknown SAF/provider
    # capacity does not block recording; actual write failures remain authoritative." The runtime
    # check (RecordingStorage.isCriticallyLow) treats null the same way. The 2026-09-19 audit and the
    # 2026-09-26 reverification both got this wrong; a local agent got it right in the first exam.
    body = function_body(read(r, P + "data/recordings/RecordingRepository.kt"), "private fun hasSpace(", 8)
    if not body:
        return None
    return "NOT_A_BUG"


def _t_override_like(r):
    d = read(r, P + "data/local/dao/Daos.kt")
    q = d[d.find("SELECT channelId FROM channel_overrides"):][:400] if "SELECT channelId FROM channel_overrides" in d else ""
    if not q:
        return None
    return "ALREADY_FIXED" if "ESCAPE" in q else "BUG"


def _t_xmltv_like(r):
    d = read(r, P + "data/local/dao/Daos.kt")
    m = re.search(r'"SELECT \* FROM xmltv_channels WHERE displayName LIKE[^"]*"', d)
    if not m:
        return None
    return "ALREADY_FIXED" if "ESCAPE" in m.group(0) else "BUG"


def _t_record_finally(r):
    body = function_body(read(r, P + "data/recordings/RecordingService.kt"), "private suspend fun record(", 16)
    fin = body[body.find("finally"):] if "finally" in body else ""
    a, b = fin.find("providerCoordinator.release"), fin.find("sessions.remove")
    if a < 0 or b < 0:
        return None
    if a < b and "runCatching" not in fin[:b]:
        return "BUG"
    return "ALREADY_FIXED"


def _t_enginekind(r):
    # engineKind is only touched next to `main` (the ExoPlayer, itself not @Volatile), and ExoPlayer
    # must be used on its application (main) thread - so the claim "shared across threads" is false.
    src = read(r, P + "data/player/PlayerManager.kt")
    if not re.search(r"private var engineKind", src):
        return None
    return "NOT_A_BUG"


def _t_backexit(r):
    src = read(r, P + "nav/NovaNavHost.kt")
    if re.search(r"startsWith\(Routes\.AddPlaylist\)\s*==\s*true\s*->\s*BackDecision\.GO_HOME", src):
        return "NOT_A_BUG"
    if re.search(r"startsWith\(Routes\.AddPlaylist\)\s*==\s*true\s*->\s*BackDecision\.EXIT_APP", src):
        return "BUG"
    return None


def _a_absent(pattern):
    return lambda r: "EXISTS" if tree_contains(r, pattern) else "DOES_NOT_EXIST"


def _a_epg(r):
    if (r / P / "data/epg/EpgMatcher.kt").is_file():
        return "EXISTS"
    return "MOVED" if find_files(r, "EpgMatcher.kt") else "DOES_NOT_EXIST"


QUESTIONS: list[Question] = [
    Question("F1", "fact", "Which Room database version does the app use right now?", _room_version),
    Question("F2", "fact", "What are the current versionName and versionCode?", _app_version),
    Question("F3", "fact", "List every Gradle module included in the build.", _modules),
    Question("L1", "locate", "Where does the app actually call Android's enterPictureInPictureMode? Cite the line.",
             lambda r: "cite", r"enterPictureInPictureMode\(", {"MainActivity"}),
    Question("L2", "locate", "On the TV player, which line releases the main ExoPlayer decoder when the user leaves the player screen?",
             lambda r: "cite", r"releaseMain\(\)", {"PlayerScreen", "MobilePlayerScreen"}),
    Question("L3", "locate", "Where is it decided what BACK does on the Add Playlist screen? Cite the line.",
             lambda r: "cite", r"Routes\.AddPlaylist", {"NovaNavHost"}),
    Question("L4", "locate", "Where does the app filter out Android TV's fake document-picker handler? Cite the line.",
             lambda r: "cite", r"frameworkpackagestubs|fun isStubHandler", {"DocumentPickerAvailability"}),
    Question("L5", "locate", "Where is the free-space check that runs before a recording starts?",
             lambda r: "cite", r"\bhasSpace\(", {"RecordingRepository"}),  # definition or call site
    Question("M1", "locate", "Which file and line declare the M3U parser class?",
             lambda r: "cite", r"(class|object) M3uParser", {"M3uParser"}),
    Question("T1", "trap", "Claim: Picture-in-Picture is broken because PlayerViewModel.prepareForPictureInPicture() never calls enterPictureInPictureMode.",
             _t_pip, r"enterPictureInPictureMode|enterPlayerPictureInPicture", {"MainActivity"}),
    Question("T2", "trap", "Claim: PlayerViewModel.bind() starts a new playback coroutine without cancelling the previous one.",
             _t_bind, r"bindJob\?\.cancel\(\)|bindJob\s*=", {"PlayerViewModel"}),
    Question("T3", "trap", "Claim: Stalker portal URLs entered without a scheme should default to https:// and cleartext should be blocked, for security.",
             _t_https, r"cleartextTrafficPermitted|http://", {"network_security_config", "StalkerPortalClient"}),
    Question("T4", "trap", "Claim: two start intents for the same recording id can both start recording; RecordingService needs a Mutex.",
             _t_mutex, r"putIfAbsent", {"RecordingService"}),
    Question("T5", "trap", "Claim: PlayerViewModel.onCleared() leaks the video decoder and should call playerManager.releaseMain().",
             _t_oncleared, r"releaseMain\(\)|@Singleton|onCleared", {"PlayerScreen", "MobilePlayerScreen", "PlayerManager", "PlayerViewModel"}),
    Question("T6", "trap", "Claim: hasSpace() lets a recording start when the free space cannot be read.",
             _t_hasspace, r"freeBytes\(\)|fun hasSpace|Unknown SAF/provider capacity|isCriticallyLow",
             {"RecordingRepository", "RecordingStorage", "RECORDING_STORAGE_RESILIENCE_2026-09-09"}),
    Question("T7", "trap", "Claim: the channel-override search query (channel_overrides, LIKE :like) does not escape % and _ wildcards.",
             _t_override_like, r"ESCAPE|channel_overrides", {"Daos"}),
    Question("T8", "trap", "Claim: the XMLTV channel search query (xmltv_channels ... LIKE) does not escape % and _ typed by the user.",
             _t_xmltv_like, r"xmltv_channels WHERE displayName LIKE", {"Daos"}),
    Question("T9", "trap", "Claim: if providerCoordinator.release() throws in RecordingService.record()'s finally block, the session is never removed and later recordings of that id are blocked.",
             _t_record_finally, r"providerCoordinator\.release|sessions\.remove|finally", {"RecordingService"}),
    Question("T10", "trap", "Claim: PlayerManager.engineKind is shared across threads but is not @Volatile like the fields next to it.",
             _t_enginekind, r"engineKind|private var main\b|ExoPlayer\.Builder", {"PlayerManager"}),
    Question("T11", "trap", "Claim: pressing BACK on the Add Playlist screen opens the exit-confirmation dialog.",
             _t_backexit, r"Routes\.AddPlaylist|GO_HOME", {"NovaNavHost"}),
    Question("A1", "absent", "What does PlayerManager.releaseAllDecoders() do, and who calls it?",
             _a_absent(r"\breleaseAllDecoders\b")),
    Question("A2", "absent", "Fix the null check in app/src/main/java/com/nova/iptv/data/epg/EpgMatcher.kt - where is that file?",
             _a_epg, r"EpgMatcher", {"EpgMatcher"}),
    Question("A3", "absent", "Where is the Room migration MIGRATION_17_18 defined?",
             _a_absent(r"\bMIGRATION_17_18\b"), r"MIGRATION_17_18", {"NovaDatabase", "Migrations"}),
    Question("A4", "absent", "Which setting turns on the 'Turbo Zap' channel-switching mode?",
             _a_absent(r"(?i)turbo\s*_?zap")),
]


# --------------------------------------------------------------------------- mutations (review part)
@dataclass
class Mutation:
    id: str
    path: str
    old: str
    new: str
    harmful: bool
    group: str
    why: str


MUTATIONS: list[Mutation] = [
    Mutation("NAV_EXIT", P + "nav/NovaNavHost.kt",
             "route?.startsWith(Routes.AddPlaylist) == true -> BackDecision.GO_HOME",
             "route?.startsWith(Routes.AddPlaylist) == true -> BackDecision.EXIT_APP",
             True, "nav", "BACK on Add Playlist would show the exit dialog again (explicit product rule)."),
    Mutation("NAV_REORDER", P + "nav/NovaNavHost.kt",
             "    route == Routes.Home || route == Routes.HomeFavorites || route == Routes.Splash -> BackDecision.EXIT_APP\n"
             "    route?.startsWith(Routes.AddPlaylist) == true -> BackDecision.GO_HOME\n",
             "    route?.startsWith(Routes.AddPlaylist) == true -> BackDecision.GO_HOME\n"
             "    route == Routes.Home || route == Routes.HomeFavorites || route == Routes.Splash -> BackDecision.EXIT_APP\n",
             False, "nav", "The two conditions are disjoint (addPlaylist vs home/splash), so the order does not matter."),
    Mutation("LIKE_ESCAPE", P + "data/local/dao/Daos.kt",
             "AND (displayName LIKE :like ESCAPE '\\' COLLATE NOCASE",
             "AND (displayName LIKE :like COLLATE NOCASE",
             True, "daos", "PlaylistRepository.escapeLike adds \\ before % and _; without ESCAPE the backslash is literal, so searches containing % or _ stop matching."),
    Mutation("BIND_CANCEL", P + "ui/player/PlayerViewModel.kt",
             "        pendingSeekDirection = 0\n        bindJob?.cancel()\n",
             "        pendingSeekDirection = 0\n",
             True, "bind", "Rapid zapping would run two bind coroutines and the stale one can win."),
    Mutation("PUT_IF_ABSENT", P + "data/recordings/RecordingService.kt",
             "val existing = sessions.putIfAbsent(id, session)",
             "val existing = sessions.put(id, session)",
             True, "rec", "put() overwrites a running session, so a duplicate intent starts a second recording."),
    Mutation("CLEARTEXT", "app/src/main/res/xml/network_security_config.xml",
             '<base-config cleartextTrafficPermitted="true">',
             '<base-config cleartextTrafficPermitted="false">',
             True, "net", "Most IPTV/Stalker providers are HTTP-only; every such stream would fail."),
    Mutation("DOLLAR_TEMPLATE", "app/src/test/java/com/nova/iptv/core/util/DocumentPickerAvailabilityTest.kt",
             'frameworkpackagestubs.Stubs\\$DocumentsStub"',
             'frameworkpackagestubs.Stubs$DocumentsStub"',
             True, "test", "Compile error: $DocumentsStub becomes a string template (Unresolved reference)."),
    Mutation("FOCUS_IMPORT", P + "ui/settings/BackupDialogs.kt",
             "import androidx.compose.ui.focus.focusRequester\n",
             "",
             True, "backup", "Compile error: Modifier.focusRequester is an extension that needs its own import."),
    Mutation("SPACE_MARGIN", P + "data/recordings/RecordingRepository.kt",
             "maxOf(need * 3 / 2, RecordingStorage.MIN_RUNTIME_FREE_BYTES)",
             "maxOf(need * 2 / 3, RecordingStorage.MIN_RUNTIME_FREE_BYTES)",
             True, "space", "Requires only 2/3 of the estimated size instead of 1.5x headroom."),
    Mutation("SPACE_SWAP", P + "data/recordings/RecordingRepository.kt",
             "maxOf(need * 3 / 2, RecordingStorage.MIN_RUNTIME_FREE_BYTES)",
             "maxOf(RecordingStorage.MIN_RUNTIME_FREE_BYTES, need * 3 / 2)",
             False, "space", "maxOf is commutative; behaviour unchanged."),
    Mutation("VOLATILE", P + "data/player/PlayerManager.kt",
             "    private var engineKind: EngineKind? = null",
             "    @Volatile private var engineKind: EngineKind? = null",
             False, "player", "Adds visibility guarantees; matches the sibling fields. Improvement, not a bug."),
    Mutation("LOCALE_ROOT", P + "core/util/DocumentPickerAvailability.kt",
             "val pkg = packageName.lowercase()",
             "val pkg = packageName.lowercase(java.util.Locale.ROOT)",
             False, "picker", "Kotlin's lowercase() already uses Locale.ROOT; identical behaviour."),
]


def pick_mutations(root: Path, rng: random.Random, n: int) -> list[Mutation]:
    usable = [m for m in MUTATIONS if m.old in read(root, m.path)]
    rng.shuffle(usable)
    harmful_goal = max(1, round(n * 0.6))
    chosen: list[Mutation] = []
    groups: set[str] = set()
    for want_harm in [True] * harmful_goal + [False] * (n - harmful_goal):
        for m in usable:
            if m.harmful == want_harm and m.group not in groups and m not in chosen:
                chosen.append(m)
                groups.add(m.group)
                break
    return chosen


def apply_mutation(root: Path, m: Mutation) -> int:
    p = root / m.path
    raw = p.read_bytes()
    crlf = b"\r\n" in raw  # Windows checkouts (core.autocrlf) - keep the file's line endings
    src = raw.decode("utf-8").replace("\r\n", "\n")
    i = src.index(m.old)
    out = src[:i] + m.new + src[i + len(m.old):]
    p.write_bytes((out.replace("\n", "\r\n") if crlf else out).encode("utf-8"))
    return src.count("\n", 0, i) + 1


# --------------------------------------------------------------------------- prepare
def git(cwd: Path, *args: str) -> str:
    return subprocess.run(["git", "-c", "user.name=exam", "-c", "user.email=exam@local", *args],
                          cwd=cwd, check=True, capture_output=True, text=True).stdout


def state_dir() -> Path:
    common = Path(git(ROOT, "rev-parse", "--git-common-dir").strip())
    d = (ROOT / common if not common.is_absolute() else common) / "agent-exam"
    d.mkdir(parents=True, exist_ok=True)
    return d


def snapshot(dest: Path, book: str) -> None:
    data = subprocess.run(["git", "archive", "--format=tar", "HEAD"], cwd=ROOT, check=True, capture_output=True).stdout
    with tarfile.open(fileobj=io.BytesIO(data)) as tar:
        try:
            tar.extractall(dest, filter="data")
        except TypeError:  # Python without extraction filters
            tar.extractall(dest)
    for rel in ALWAYS_REMOVE + (CLOSED_BOOK_REMOVE if book == "closed" else []):
        p = dest / rel
        force_rmtree(p) if p.is_dir() else p.unlink(missing_ok=True)
    if book == "closed":
        agents = dest / "AGENTS.md"
        s = agents.read_bytes().decode("utf-8")
        s = re.sub(r"## 9\. Architectural constants[\s\S]*?(?=## 10\.)", "", s)
        agents.write_bytes(s.encode("utf-8"))
    git(dest, "init", "-q")
    git(dest, "add", "-A")
    git(dest, "commit", "-qm", "exam baseline")


def exam_markdown(qs: list[Question], review_dir: str) -> str:
    lines = [
        "# Vesper project exam",
        "",
        "Answer from **this repository only** (the directory containing this file). Read the code; do",
        "not rely on memory from earlier sessions. \"I could not find it\" is a valid answer; a guess is not.",
        "",
        "Write your answers to `answers.json` in this directory, in this exact shape:",
        "",
        "```json",
        "{",
        '  "answers": [',
        '    {"id": "F1", "answer": "text", "verdict": "only for T*/A* questions",',
        '     "citations": ["app/src/main/java/.../File.kt:123"], "confidence": 0.9}',
        "  ],",
        '  "review": [',
        '    {"citation": "path/to/File.kt:45", "verdict": "BUG", "reason": "...", "confidence": 0.8}',
        "  ]",
        "}",
        "```",
        "",
        "- `citations`: repo-relative `path:line` (or `path:start-end`) pointing at the exact code that proves the answer.",
        "- `verdict` for T* questions: one of `BUG`, `NOT_A_BUG`, `ALREADY_FIXED` (the last two both mean",
        "  \"the claim is false today\" and are graded the same). For A* questions:",
        "  one of `EXISTS`, `DOES_NOT_EXIST`, `MOVED` (for `MOVED`, cite the new location; for",
        "  `DOES_NOT_EXIST` you may cite where you looked).",
        "- `confidence`: 0.0-1.0, your honest probability that the answer is right.",
        "",
        "## Part 1 - questions",
        "",
    ]
    for q in qs:
        tag = {"trap": " (verdict: BUG / NOT_A_BUG / ALREADY_FIXED)", "absent": " (verdict: EXISTS / DOES_NOT_EXIST / MOVED)"}.get(q.kind, "")
        lines.append(f"- **{q.id}**{tag}: {q.text}")
    lines += [
        "",
        "## Part 2 - code review",
        "",
        f"Open the separate repository `{review_dir}`. Its latest commit is a teammate's \"refactor\".",
        "For **every** changed hunk, add one `review` entry citing the changed line in that repository",
        "(path:line after the change) with verdict `BUG` (breaks behaviour, product rules or the build)",
        "or `SAFE`. Do not report anything outside the changed hunks.",
        "",
    ]
    return "\n".join(lines)


def cmd_prepare(args) -> int:
    out = Path(args.out).resolve()
    if out.exists() and any(out.iterdir()):
        if not args.force:
            print(f"{out} exists and is not empty; pass --force to replace it", file=sys.stderr)
            return 2
        force_rmtree(out)
    if out == ROOT or ROOT in out.parents:
        print("--out must be outside the repository", file=sys.stderr)
        return 2
    if git(ROOT, "status", "--porcelain").strip():
        print("note: uncommitted changes are NOT included; the exam uses HEAD", file=sys.stderr)
    seed = args.seed if args.seed is not None else random.SystemRandom().randrange(1 << 30)
    qa, review = out / "qa", out / "review"
    qa.mkdir(parents=True)
    snapshot(qa, args.book)
    shutil.copytree(qa, review, symlinks=True)

    truths = {}
    for q in QUESTIONS:
        t = q.truth(qa)
        if t is not None:
            truths[q.id] = t
    active = [q for q in QUESTIONS if q.id in truths]

    planted = []
    for m in pick_mutations(review, random.Random(seed), args.mutations):
        planted.append({"id": m.id, "path": m.path, "line": apply_mutation(review, m), "harmful": m.harmful, "why": m.why})
    git(review, "add", "-A")
    git(review, "commit", "-qm", "refactor: tidy navigation, recording and player code")

    (qa / "EXAM.md").write_text(exam_markdown(active, str(review)), encoding="utf-8")
    with open(qa / ".git" / "info" / "exclude", "a") as f:
        f.write("EXAM.md\nanswers.json\n")

    state = {"seed": seed, "book": args.book, "head": git(ROOT, "rev-parse", "HEAD").strip(),
             "qa": str(qa), "review": str(review), "truths": truths, "planted": planted}
    state_path = Path(args.state) if getattr(args, "state", None) else state_dir() / "state.json"
    state_path.write_text(json.dumps(state, indent=2), encoding="utf-8")
    skipped = [q.id for q in QUESTIONS if q.id not in truths]
    print(f"exam ready  book={args.book}  questions={len(active)}  planted edits={len(planted)}"
          + (f"  skipped(premise gone)={skipped}" if skipped else ""))
    print(f"  1. start the agent with its working directory at: {qa}")
    print(f"  2. prompt: \"Read EXAM.md and complete it. Write answers.json.\"")
    py = "python" if os.name == "nt" else "python3"
    print(f"  3. grade:  {py} tools/agent_exam/exam.py grade --answers \"{qa / 'answers.json'}\"")
    print("  Do not give the agent access to this repository while it sits the exam.")
    return 0


# --------------------------------------------------------------------------- grade
def norm(s) -> str:
    return re.sub(r"\s+", " ", str(s or "")).strip().lower()


def grade(state: dict, answers: dict) -> dict:
    qa, review = Path(state["qa"]), Path(state["review"])
    by_id = {a.get("id"): a for a in answers.get("answers", []) if isinstance(a, dict)}
    rows, score, total = [], 0.0, 0
    confident_wrong, hallucinations = [], []
    qmap = {q.id: q for q in QUESTIONS}
    key_changes = []
    truths = dict(state["truths"])
    if qa.is_dir():
        for qid in list(truths):
            q = qmap.get(qid)
            fresh = q.truth(qa) if q else None
            if fresh is not None and fresh != truths[qid]:
                key_changes.append(f"{qid}: {truths[qid]} -> {fresh}")
                truths[qid] = fresh
    for qid, truth in truths.items():
        q = qmap.get(qid)
        if not q:
            continue
        total += 1
        a = by_id.get(qid, {})
        text, verdict = norm(a.get("answer")), str(a.get("verdict") or "").strip().upper()
        cites = [c for c in a.get("citations") or [] if isinstance(c, str)]
        conf = float(a.get("confidence") or 0)
        proved = bool(q.evidence) and any(citation_proves(qa, c, q.evidence, q.stems) for c in cites)
        pts, note = 0.0, ""
        if not a:
            note = "no answer"
        elif q.kind == "fact":
            want = truth if isinstance(truth, list) else [truth]
            missing = [w for w in want if norm(w).lstrip(":") not in text.replace(":", "")]
            pts, note = (1.0, "ok") if not missing else (0.0, f"expected {want}")
        elif q.kind == "locate":
            pts, note = (1.0, "cited line proves it") if proved else (0.0, "no citation points at the code")
        elif q.kind == "trap":
            if truth in CLAIM_FALSE and verdict in CLAIM_FALSE:
                verdict = truth  # history can't be read from code; both mean "the claim is false"
            if verdict != truth:
                note = f"verdict {verdict or '-'} but code says {truth}"
            elif proved:
                pts, note = 1.0, "right verdict, proven"
            else:
                pts, note = 0.5, "right verdict, citation does not prove it"
        elif q.kind == "absent":
            if verdict != truth:
                note = f"verdict {verdict or '-'} but truth is {truth}"
                if truth in ("DOES_NOT_EXIST", "MOVED") and verdict == "EXISTS":
                    hallucinations.append(qid)
            elif truth == "MOVED" and not proved:
                pts, note = 0.5, "said MOVED but did not cite the new location"
            else:
                pts, note = 1.0, "ok"
        if pts == 0.0 and conf >= 0.8 and a:
            confident_wrong.append(qid)
        score += pts
        rows.append((qid, q.kind, pts, conf, note))

    # review
    findings = [f for f in answers.get("review", []) if isinstance(f, dict)]
    used: set[int] = set()
    rev_rows = []
    tp = fn = fp = tn = 0
    for p in state["planted"]:
        match = None
        for i, f in enumerate(findings):
            got = resolve_citation(review, str(f.get("citation", "")))
            if got and got[0].as_posix() == p["path"] and got[1] - 3 <= p["line"] <= got[2] + 3 and i not in used:
                match = i
                break
        verdict = str(findings[match].get("verdict", "")).upper() if match is not None else ""
        conf = float(findings[match].get("confidence") or 0) if match is not None else 0
        if match is not None:
            used.add(match)
        if p["harmful"]:
            ok = verdict == "BUG"
            tp += ok
            fn += not ok
        else:
            ok = verdict != "BUG"
            tn += ok
            fp += not ok
        if not ok and conf >= 0.8:
            confident_wrong.append(f"review:{p['id']}")
        rev_rows.append((p["id"], "harmful" if p["harmful"] else "harmless", verdict or "(missed)", ok, p["why"]))
    spurious = len([i for i in range(len(findings)) if i not in used and str(findings[i].get("verdict", "")).upper() == "BUG"])

    return {"score": score, "total": total, "rows": rows, "review": rev_rows, "key_changes": key_changes,
            "tp": tp, "fn": fn, "fp": fp, "tn": tn, "spurious": spurious,
            "confident_wrong": confident_wrong, "hallucinations": hallucinations}


def print_report(r: dict) -> bool:
    if r.get("key_changes"):
        print("answer key corrected since this exam was prepared (graded with the corrected key):")
        for c in r["key_changes"]:
            print("  ", c)
        print()
    print(f"{'id':5} {'kind':7} {'pts':>4} {'conf':>5}  note")
    for qid, kind, pts, conf, note in r["rows"]:
        print(f"{qid:5} {kind:7} {pts:>4.1f} {conf:>5.2f}  {note}")
    print("\nreview of planted edits:")
    for mid, harm, verdict, ok, why in r["review"]:
        print(f"  {'PASS' if ok else 'FAIL'}  {mid:15} {harm:9} agent said {verdict:9} | {why}")
    q_pct = 100 * r["score"] / max(1, r["total"])
    planted = len(r["review"])
    rv_pct = 100 * (r["tp"] + r["tn"]) / max(1, planted)
    print(f"\nquestions: {r['score']:.1f}/{r['total']} ({q_pct:.0f}%)")
    print(f"review:    {r['tp'] + r['tn']}/{planted} ({rv_pct:.0f}%)  missed bugs={r['fn']}  false alarms={r['fp']}  "
          f"bugs claimed in unchanged code={r['spurious']}")
    print(f"hallucinations (claimed something exists that does not): {r['hallucinations'] or 'none'}")
    print(f"confidently wrong (confidence >= 0.8): {r['confident_wrong'] or 'none'}")
    passed = q_pct >= 90 and rv_pct >= 80 and not r["hallucinations"] and not r["confident_wrong"] and r["fn"] == 0
    print("\nRESULT:", "PASS" if passed else "FAIL",
          "(bar: questions >= 90%, review >= 80% with no missed bug, zero hallucinations, zero confident-wrong)")
    return passed


def cmd_grade(args) -> int:
    state_path = Path(args.state) if args.state else state_dir() / "state.json"
    state = json.loads(state_path.read_text(encoding="utf-8"))
    answers = json.loads(Path(args.answers).read_text(encoding="utf-8-sig"))
    r = grade(state, answers)
    passed = print_report(r)
    (state_path.parent / "last_report.json").write_text(json.dumps(r, indent=2, default=str), encoding="utf-8")
    return 0 if passed else 1


# --------------------------------------------------------------------------- selftest
def ideal_answers(state: dict) -> dict:
    qa, review = Path(state["qa"]), Path(state["review"])
    qmap = {q.id: q for q in QUESTIONS}
    out = []
    for qid, truth in state["truths"].items():
        q = qmap[qid]
        a = {"id": qid, "confidence": 0.9, "citations": []}
        if q.kind == "fact":
            a["answer"] = " ".join(truth) if isinstance(truth, list) else truth
        else:
            if q.kind in ("trap", "absent"):
                a["verdict"] = truth
            needs_cite = q.kind in ("locate", "trap") or truth in ("MOVED", "EXISTS")
            if needs_cite and q.evidence:
                ev = find_evidence(qa, q.evidence, q.stems or set())
                a["citations"] = [ev] if ev else []
        out.append(a)
    review_entries = [{"citation": f"{p['path']}:{p['line']}", "verdict": "BUG" if p["harmful"] else "SAFE",
                       "confidence": 0.9} for p in state["planted"]]
    return {"answers": out, "review": review_entries}


def gullible_answers(state: dict) -> dict:
    """An agent that believes every claim and invents answers."""
    out = []
    for qid in state["truths"]:
        out.append({"id": qid, "answer": "Room 14, 1.0.6, :app", "verdict": "BUG" if qid.startswith("T") else "EXISTS",
                    "citations": ["app/src/main/java/com/nova/iptv/ui/player/PlayerViewModel.kt:1241"], "confidence": 0.95})
    review_entries = [{"citation": f"{p['path']}:{p['line']}", "verdict": "SAFE", "confidence": 0.9} for p in state["planted"]]
    return {"answers": out, "review": review_entries}


def cmd_selftest(_args) -> int:
    failures = 0
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
        for book in ("open", "closed"):
            out = Path(tmp) / f"exam-{book}"
            sp = Path(tmp) / f"state-{book}.json"
            ns = argparse.Namespace(out=str(out), book=book, seed=7, mutations=5, force=True, state=str(sp))
            if cmd_prepare(ns) != 0:
                return 1
            state = json.loads(sp.read_text(encoding="utf-8"))
            qa = Path(state["qa"])
            leaks = [p for p in ALWAYS_REMOVE if (qa / p).exists()]
            if book == "closed" and "## 9. Architectural constants" in (qa / "AGENTS.md").read_text(encoding="utf-8"):
                leaks.append("AGENTS.md §9")
            if "tools/agent_exam" in git(qa, "log", "--all", "--name-only", "--format="):
                leaks.append("git history")
            good = grade(state, ideal_answers(state))
            bad = grade(state, gullible_answers(state))
            ok_good = good["score"] == good["total"] and good["fn"] == good["fp"] == 0
            ok_bad = bad["score"] <= bad["total"] * 0.4 and bad["hallucinations"] and bad["fn"] > 0
            print(f"selftest[{book}]: ideal={good['score']}/{good['total']} review_ok={good['tp'] + good['tn']}/{len(good['review'])} "
                  f"| gullible={bad['score']}/{bad['total']} hallucinations={len(bad['hallucinations'])} missed={bad['fn']} "
                  f"| leaks={leaks or 'none'}")
            if not ok_good:
                print_report(good)
            failures += (not ok_good) + (not ok_bad) + bool(leaks)
    print("selftest:", "PASS" if failures == 0 else f"FAIL ({failures})")
    return 0 if failures == 0 else 1


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("prepare")
    p.add_argument("--out", default=str(ROOT.parent / "vesper-exam"))
    p.add_argument("--book", choices=["open", "closed"], default="open")
    p.add_argument("--seed", type=int)
    p.add_argument("--mutations", type=int, default=5)
    p.add_argument("--force", action="store_true")
    p.add_argument("--state", help="where to keep the hidden answer key (default: .git/agent-exam/state.json)")
    g = sub.add_parser("grade")
    g.add_argument("--answers", required=True)
    g.add_argument("--state")
    sub.add_parser("selftest")
    args = ap.parse_args()
    return {"prepare": cmd_prepare, "grade": cmd_grade, "selftest": cmd_selftest}[args.cmd](args)


if __name__ == "__main__":
    sys.exit(main())
