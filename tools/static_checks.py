#!/usr/bin/env python3
"""Static checks for Nova IPTV (no JDK / Android SDK required).

These checks exist because two classes of Kotlin error kept surviving review and only
showed up in the local Gradle build:

  1. **Missing imports for Compose/library symbols** — a rewritten composable that uses
     `Column` or `fillMaxWidth` without importing them, for example. Unused imports are
     harmless warnings, but a *missing* import is a hard compile error and no amount of
     "unused import" scanning will find it.
  2. **Missing imports for extension declarations** — `WatchHistory.fraction` lives in
     `com.nova.iptv.domain.model`, so a file in another package must import it explicitly.
     Files that use a wildcard import (`import com.nova.iptv.domain.model.*`) get it for
     free, which is why this hides so well.
  3. **A refused resource thrown as an exception** — `check(budget.acquireFullscreen())` read
     like an assertion, but `acquire*()` says "no" whenever the decoders are already busy
     (MultiView), and that answer took the TV player down. `acquire*()` refusals are expected
     states, so wrapping one in `check`/`require`/`error`/`checkNotNull` is a bug.
  4. **A lambda literal opened on the line after a call** — `val policy = settings.asLockSettings()`
     followed by `{ channel -> ... }` on the next line is parsed as a *trailing lambda argument* to
     `asLockSettings()`, which does not take one: a hard compile error that reads like two statements.
     Rule 8 reports the shape (the fix is `val predicate: (Channel) -> Boolean = { ... }`, or moving
     the brace up when the lambda really is an argument).
  5. **Text mangled by an encoding round trip** — a "·" (U+00B7) that went UTF-8 → CP1252 → UTF-8
     comes back as U+00C2 followed by U+00B7. The bytes are still valid UTF-8, so no compiler and no
     reviewer sees it, but the TV renders the garbage: the multi-view picker's selected-category
     marker, "✓" prefixes in the group and recording dialogs, and the "·" separators in the Guide and
     Home metadata lines were all shipped this way. Rule 7 tests every line by re-encoding it: if
     decoding it back as UTF-8 succeeds and changes the text, it was mangled.
  7. **A Compose/library modifier extension used without an import** — `Modifier.focusRequester(...)`
     is declared in AndroidX, so nothing in this repo declares it and rule 2 cannot see it. The
     import of the `FocusRequester` *class* made it read as fine, and only CI could see the error.
  8. **A literal `$` that Kotlin reads as a string template** — `"...Stubs$DocumentsStub"` is a hard
     compile error in the test source set, where no other rule looked before the test sources were
     added to the scan.
  9. **`stringResource` passed into a `LazyListScope` / `LazyGridScope` extension** — LazyColumn's
     content lambda is `LazyListScope.() -> Unit`, not `@Composable`, so `searchRail(title =
     stringResource(...))` is a hard compile error ("@Composable invocations can only happen from
     the context of a @Composable function"). Rule 9 reports the shape; the fix is to resolve the
     string in the enclosing `@Composable` and pass the plain `String` in (`b6c780e`).

Usage:
    python3 tools/static_checks.py                      # whole app + core modules
    python3 tools/static_checks.py path/to/File.kt ...  # only the given files
    python3 tools/static_checks.py --selftest           # verify the checks themselves

Exit code is 1 when a file has a *hard* finding (missing import, unresolved symbol, unbalanced
braces, unknown `R.string`). Unused imports are reported as warnings and do not fail the run.
"""

from __future__ import annotations

import collections
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
SCAN_DIRS = [
    "app/src/main/java",
    "app/src/test/java",
    "app/src/androidTest/java",
    "core-domain/src/main/kotlin",
    "core-import/src/main/kotlin",
    "core-import/src/test/kotlin",
]

# Kotlin/JVM names that are always in scope (kotlin.* and java.lang.* defaults) plus the
# generated `R` class. Anything else capitalised has to come from an import or the same file.
DEFAULT_TYPES = {
    "Any", "Array", "Boolean", "Byte", "Char", "CharSequence", "Comparable", "Double",
    "Enum", "Exception", "Float", "IllegalArgumentException", "IllegalStateException",
    "Int", "Iterable", "List", "Long", "Map", "MutableList", "MutableMap", "MutableSet",
    "Nothing", "Number", "Pair", "Regex", "RuntimeException", "Sequence", "Set", "Short",
    # kotlin.ranges (default import)
    "IntRange", "LongRange", "CharRange", "ClosedRange",
    "String", "StringBuilder", "Throwable", "Triple", "Unit", "UnsupportedOperationException",
    "System", "Math", "Integer", "Long", "Objects", "Deprecated", "Suppress", "JvmStatic",
    "JvmField", "JvmOverloads", "Volatile", "Synchronized", "Transient", "Strictfp",
    "R", "T", "K", "V", "E",
    # kotlin.* typealiases of java.lang/java.util types (auto-imported in Kotlin)
    "Error", "ClassLoader", "NumberFormatException", "NullPointerException", "AssertionError", "ArithmeticException", "ConcurrentModificationException", "Comparator",
    # java.util / java.lang / kotlin types that never need an import
    "ArrayList", "HashMap", "LinkedHashMap", "HashSet", "LinkedHashSet", "TreeMap", "TreeSet",
    "ByteArray", "CharArray", "IntArray", "FloatArray", "BooleanArray", "Result", "Runtime",
    "Character", "StringBuffer", "Thread", "Class", "Object", "Collection", "Collections",
    "Charsets", "RegexOption", "SecurityException", "ClassCastException", "Runnable",
    "NoSuchElementException", "IndexOutOfBoundsException", "InterruptedException", "EnumSet",
}

CALL_RE = re.compile(r"(?<!\.)\b([a-z_]\w*)\s*\(")
# Rule 8: a line that starts with `{`, where the line before it ends a call or an identifier, is
# parsed as that call's trailing lambda argument. Valid Kotlin, wrong meaning, compile error at best.
LAMBDA_LINE_RE = re.compile(r"^\{\s*([A-Za-z_][\w,:\s<>?.()\[\]]*\s*->)?")
PREV_CALLISH_RE = re.compile(r"[)\]>A-Za-z0-9_]\s*(?://.*)?$")
CONTROL_FLOW_PREV_RE = re.compile(r"^(if|else|for|while|do|when|try|catch|finally)\b")
TRIPLE_QUOTE = '"' * 3


def trailing_lambda_findings(raw: str) -> list[str]:
    """Rule 8, on raw lines so the reported line numbers stay true.

    Line comments, block comments and raw (triple-quoted) strings are skipped, and a control-flow head
    (`if (…)`, `catch (…)`, `else`) is exempt: a brace after one of those is a block, never an argument.
    """
    findings: list[str] = []
    in_block_comment = False
    in_raw_string = False
    previous = ""
    previous_no = 0
    for no, line in enumerate(raw.splitlines(), 1):
        stripped = line.strip()
        if in_raw_string:
            if TRIPLE_QUOTE in stripped:
                in_raw_string = False
                previous = line
                previous_no = no
            continue
        if in_block_comment:
            if "*/" in stripped:
                in_block_comment = False
            continue
        if stripped.startswith("/*"):
            in_block_comment = "*/" not in stripped
            continue
        if stripped.startswith(TRIPLE_QUOTE):
            in_raw_string = stripped.count(TRIPLE_QUOTE) % 2 == 1
            previous = line
            previous_no = no
            continue
        if not stripped or stripped.startswith("//") or stripped.startswith("*"):
            continue
        if stripped.startswith("{") and previous and LAMBDA_LINE_RE.match(stripped):
            head = previous.strip()
            if PREV_CALLISH_RE.search(head) and not CONTROL_FLOW_PREV_RE.match(head):
                findings.append(
                    f"line {no}: this `{{` follows {head!r} on line {previous_no}, so Kotlin parses it as "
                    f"that call's trailing lambda argument — bind it to a val with an explicit type, or "
                    f"move the brace up when it really is an argument",
                )
        previous = line
        previous_no = no
    return findings


# LazyListScope / LazyGridScope extension declarations (receiver written out).
LAZY_SCOPE_EXT_RE = re.compile(
    r"^\s*(?:private\s+|internal\s+|public\s+|protected\s+)*"
    r"fun\s+(Lazy(?:List|Grid)Scope)\.(\w+)\s*\(",
    re.M,
)


def lazy_scope_string_resource_findings(raw: str) -> list[str]:
    """Rule 9: stringResource evaluated as an argument to a LazyListScope/LazyGridScope extension.

    LazyColumn's content lambda is `LazyListScope.() -> Unit`, not `@Composable`. Arguments to a
    scope extension (e.g. `searchRail(title = stringResource(...))`) are evaluated in that scope,
    so Compose rejects the call. Resolve the string in the enclosing `@Composable` and pass a plain
    String — that is the fix that landed as `b6c780e`.
    """
    names = {m.group(2) for m in LAZY_SCOPE_EXT_RE.finditer(raw)}
    if not names:
        return []
    findings: list[str] = []
    # Call site: name( ... stringResource ... ) with balanced parens, no nested-name requirement.
    call_re = re.compile(
        r"\b(" + "|".join(re.escape(n) for n in sorted(names)) + r")\s*\(",
    )
    for match in call_re.finditer(raw):
        name = match.group(1)
        start = match.end()  # just after '('
        depth = 1
        i = start
        while i < len(raw) and depth:
            ch = raw[i]
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
            i += 1
        args = raw[start : i - 1]
        if "stringResource" not in args:
            continue
        # Skip the extension's own parameter list / body if the match landed on the declaration.
        decl_line_start = raw.rfind("\n", 0, match.start()) + 1
        decl_prefix = raw[decl_line_start : match.start()]
        if re.search(r"\bfun\s*$", decl_prefix) or "fun " in decl_prefix:
            continue
        if LAZY_SCOPE_EXT_RE.search(raw[decl_line_start:i]):
            # Declaration line itself contains the fun LazyListScope.name( pattern.
            header = raw[decl_line_start:i]
            if re.search(rf"fun\s+Lazy(?:List|Grid)Scope\.{re.escape(name)}\s*\(", header):
                continue
        line = raw[: match.start()].count("\n") + 1
        findings.append(
            f"line {line}: stringResource(...) is passed into LazyListScope/LazyGridScope extension "
            f"'{name}(...)' — the Lazy content lambda is not @Composable, so resolve the string in "
            f"the enclosing composable and pass a plain String (see b6c780e)",
        )
    return findings


# Rule 7: UTF-8 that was read as CP1252 and written back — "Â" + "·", "â€" + "”", and friends.
# Detectable by regex, and the self-test fixture below is a live example of the damage, so this file
# is the one place where the pattern is expected to appear.
MOJIBAKE_RE = re.compile("[\u00c3\u00c2][\u0080-\u00ff]|\u00e2\u20ac.|\u00c3\u00a2")
# `check(budget.acquireFullscreen())` - see rule 6 in check_file()
THROWING_ACQUIRE_RE = re.compile(
    r"\b(?:check|require|checkNotNull|error)\s*\((?:(?!\n|\)\s*\{)[^()])*?\b(acquire[A-Za-z0-9_]*)\s*\(", 
)
DOT_CALL_RE = re.compile(r"\.([a-z_]\w*)\s*\(")
# Build-time generated companions of a visible type: Hilt_Foo, Foo_Application (Hilt
# @CustomTestApplication), Foo_Impl (Room), Foo_Factory / Foo_MembersInjector (Dagger).
GENERATED_RE = re.compile(r"^(?:Hilt_(\w+)|(\w+?)_(?:Application|Impl|Factory|MembersInjector|HiltModules))$")
QUALIFIED_CALL_RE = re.compile(r"\b([a-z_]\w*(?:\.[a-z_]\w*)+)\.([a-z_]\w*)\s*\(")

# Rule 10: Compose/library *modifier extensions*. Unlike the repo's own extensions (rule 2) these
# come from AndroidX, so nothing in the repo declares them and a missing import is invisible to
# every other check. `Modifier.focusRequester(...)` shipped this way once: it compiled nowhere and
# only CI could see it. Every name below is an extension function that needs an explicit import.
# NOTE: scope members (BoxScope.align, RowScope.weight, ...) are deliberately absent: they are
# resolved through the receiver's scope, not through an import.
LIBRARY_MODIFIER_EXTS = {
    "focusRequester", "focusable", "onFocusChanged", "onFocusEvent", "focusTarget",
    "verticalScroll", "horizontalScroll", "nestedScroll", "draggable", "swipeable", "pointerInput",
    "clickable", "toggleable", "selectable", "combinedClickable",
    "background", "border", "clip", "clipToBounds", "alpha", "shadow", "blur", "zIndex",
    "padding", "size", "height", "width", "fillMaxWidth", "fillMaxHeight", "fillMaxSize",
    "wrapContentWidth", "wrapContentHeight", "aspectRatio", "matchParentSize",
    "offset", "scale", "rotate", "graphicsLayer", "drawBehind", "drawWithContent", "onGloballyPositioned",
    "testTag", "semantics", "clearAndSetSemantics", "windowInsets", "windowInsetsPadding",
    "safeDrawingPadding", "safeContentPadding", "systemBarsPadding", "navigationBarsPadding",
    "statusBarsPadding", "imePadding", "consumeWindowInsets", "layout",
}

# Kotlin stdlib members/extensions are always in scope; never report them.
STDLIB_MEMBERS = {
    "let", "run", "apply", "also", "with", "takeIf", "takeUnless", "toString", "equals",
    "hashCode", "copy", "forEach", "forEachIndexed", "map", "mapNotNull", "mapIndexed",
    "filter", "filterNot", "first", "firstOrNull", "last", "lastOrNull", "get", "getOrNull",
    "getOrElse", "set", "add", "addAll", "remove", "removeAt", "contains", "size", "isEmpty",
    "isNotEmpty", "isBlank", "isNotBlank", "trim", "trimEnd", "trimStart", "split", "joinToString",
    "joinTo", "sorted", "sortedBy", "sortedWith", "sortedDescending", "distinct", "distinctBy",
    "reversed", "sumOf", "count", "any", "all", "none", "find", "indexOf", "indexOfFirst",
    "associateBy", "associateWith", "groupBy", "toList", "toSet", "toMap", "toMutableList",
    "toInt", "toIntOrNull", "toLong", "toFloat", "toDouble", "toStringOrNull", "uppercase",
    "lowercase", "replace", "startsWith", "endsWith", "containsKey", "put", "putAll", "values",
    "keys", "entries", "orEmpty", "ifEmpty", "coerceAtLeast", "coerceAtMost", "coerceIn",
    "roundToInt", "padStart", "padEnd", "substringBefore", "substringAfter", "matchEntire",
    "maxByOrNull", "minByOrNull", "maxOrNull", "minOrNull", "sum", "average", "flatten",
    "flatMap", "zip", "take", "drop", "repeat", "plus", "minus", "times", "div", "rem",
    "compareTo", "invoke", "component1", "component2", "iterator", "hasNext", "next",
    "requireNotNull", "checkNotNull", "error", "println", "require", "check", "lazy",
    "toTypedArray", "asSequence", "firstNotNullOfOrNull", "mapIndexedNotNull", "buildList",
    "buildMap", "buildString", "let", "also", "use", "synchronized",
    # members of framework types that share a name with a library extension
    "launch", "async", "catch", "getValue", "getOrDefault", "getOrPut", "getOrElse",
    "flowOf", "emptyFlow", "abs", "edit", "remember", "withContext", "withTimeout",
    "withTimeoutOrNull", "supervisorScope", "coroutineScope",
}

DECL_RE = re.compile(
    r"\b(?:fun|class|interface|object|typealias|val|var|constructor)\s+(?:<[^>{]*>\s*)?"
    r"(?:[A-Za-z_][\w<>,.? ]*\s*\.\s*)?([A-Za-z_]\w*)"
)
PARAM_RE = re.compile(r"[\s,(]([a-z_]\w*)\s*:")
LAMBDA_PARAM_RE = re.compile(r"\{\s*([a-zA-Z_]\w*)\s*(?:,\s*[a-zA-Z_]\w*\s*)*->")
# `val (season, episode) = ...` - destructured names are in scope for the rest of the block.
DESTRUCTURE_RE = re.compile(r"\b(?:val|var)\s*\(([^()]*)\)")
FOR_RE = re.compile(r"\bfor\s*\(\s*([a-zA-Z_]\w*)")
MODIFIERS = (
    r"(?:(?:public|internal|private|protected|suspend|tailrec|inline|operator|override|open|"
    r"abstract|external|infix|final|const|lateinit)\s+)*"
)
EXT_PROP_RE = re.compile(
    r"^\s*(?:@\w+\s+)*" + MODIFIERS + r"(?:val|var)\s+([A-Z][\w<>,.?]*)\.([a-z_]\w*)",
    re.M,
)
EXT_FUN_RE = re.compile(
    r"^\s*(?:@\w+\s+)*" + MODIFIERS + r"fun\s+(?:<[^>{]*>\s*)?([A-Z][\w<>,.?]*)\."
    r"([a-zA-Z_]\w*)",
    re.M,
)
MEMBER_RE = re.compile(r"\b(?:val|var|fun)\s+([a-zA-Z_]\w*)")
ACCESS_RE = re.compile(r"\.([a-z_]\w*)\b")
CAP_RE = re.compile(r"\b([A-Z][A-Za-z0-9_]*)\b")


def in_modifier_chain(code: str, dot_index: int, modifier_named: set[str]) -> bool:
    """True when `.<name>(` at dot_index continues a Modifier chain.

    Chains are written one modifier per line, so the receiver of a later link is the closing paren
    of the previous one. Walk back over that shape -- `)`, `.identifier(`, the literal `Modifier`,
    or a variable declared as `Modifier` -- and bail out at the first thing that ends the
    expression, so `view.layout(0, 0, 1, 1)` on a plain receiver is never mistaken for a chain.
    """
    i = dot_index
    for _ in range(16):
        while i > 0 and code[i - 1] in " \t\r\n":
            i -= 1
        if i <= 0:
            return False
        if code[i - 1] == ")":
            depth = 0
            j = i - 1
            while j >= 0:
                if code[j] == ")":
                    depth += 1
                elif code[j] == "(":
                    depth -= 1
                    if depth == 0:
                        break
                j -= 1
            if j < 0:
                return False
            i = j
            while i > 0 and code[i - 1] in " \t\r\n":
                i -= 1
            if i <= 0 or not (code[i - 1].isalnum() or code[i - 1] == "_"):
                return False
        if code[i - 1].isalnum() or code[i - 1] == "_":
            j = i
            while j > 0 and (code[j - 1].isalnum() or code[j - 1] == "_"):
                j -= 1
            word = code[j:i]
            if word in modifier_named:
                return True
            if word in {"else", "return", "val", "var", "fun", "if"}:
                return False
            i = j
        else:
            return False
        # Whatever was just consumed is one link of a call chain: step over its dot and keep going.
        k = i
        while k > 0 and code[k - 1] in " \t\r\n":
            k -= 1
        if k <= 0 or code[k - 1] != ".":
            return False
        i = k - 1
    return False


def string_template_findings(raw: str, declared: set[str]) -> list[str]:
    """`"...$DocumentsStub"` where the name after `$` is not in scope.

    Kotlin reads `$name` inside a string as a template reference, so a literal dollar sign in a
    class name, a Windows path or a shell snippet has to be written `\$name`. Getting that wrong
    is a hard compile error in the *test* source set, where no other rule looks. `${...}`
    interpolations and `\\$` escapes are skipped, as are `//` and `/* */` comments.
    """
    findings: list[str] = []
    i, n = 0, len(raw)
    state = "code"  # code | str | raw | line | block
    while i < n:
        c = raw[i]
        if state == "code":
            if raw.startswith("//", i):
                state = "line"
                i += 2
                continue
            if raw.startswith("/*", i):
                state = "block"
                i += 2
                continue
            if c == "\'":
                i += 2
                continue
            if c == '"':
                if raw.startswith('"""', i):
                    state = "raw"
                    i += 3
                else:
                    state = "str"
                    i += 1
                continue
            i += 1
            continue
        if state == "line":
            if c == "\n":
                state = "code"
            i += 1
            continue
        if state == "block":
            if raw.startswith("*/", i):
                state = "code"
                i += 2
                continue
            i += 1
            continue
        if state == "str" and c == "\\":
            i += 2
            continue
        if c == '"':
            if state == "raw":
                if raw.startswith('"""', i):
                    state = "code"
                    i += 3
                    continue
                i += 1
                continue
            state = "code"
            i += 1
            continue
        if c == "$":
            match = re.match(r"\$([A-Za-z_]\w*)", raw[i:])
            if match:
                name = match.group(1)
                if name not in declared and name not in {"it", "this"}:
                    line = raw[:i].count("\n") + 1
                    findings.append(
                        f"line {line}: '${name}' inside a string is parsed as a template reference "
                        f"and '{name}' is not declared here - write '\\${name}' for a literal dollar sign",
                    )
                i += match.end()
                continue
        i += 1
    return findings


def strip_non_code(text: str) -> str:
    r"""Remove comments, strings and raw strings so scans only see real code.

    Regex cannot do this correctly: Kotlin nests quotes two ways - string interpolation
    ("https://${url.removePrefix(\"http://\")}") and raw strings full of HTML attributes
    (three-double-quote blocks containing double quotes). Both desynchronised a simple
    quoted-string pattern and produced bogus brace-balance findings, so this walks the file
    with a small state machine:

      * ``str``     - double-quoted string, backslash escapes, ends at a quote, ``${`` opens
        an interpolation
      * ``str_raw`` - triple-quoted string, no escapes, ends at a run of 3 or more quotes
      * ``interp``  - ``${ ... }``, brace-balanced, may contain nested strings/comments
      * ``char``, ``line`` (double slash), ``block`` (slash-star) - dropped

    String contents (including interpolated expressions) are dropped; everything else is
    kept.
    """
    out: list[str] = []
    stack: list[list] = [["code", 0]]
    i, n = 0, len(text)
    while i < n:
        kind = stack[-1][0]
        c = text[i]
        # Kotlin allows backticks around identifiers, which tests use for prose names
        # (``fun `retries a forbidden Xtream API request`()``). The words inside are not code, so
        # they must not be scanned for symbols: `Xtream` in that name is not a missing import.
        if kind == "code" and c == "`":
            end = text.find("`", i + 1)
            if end == -1:
                break
            out.append("backtickName")
            i = end + 1
            continue
        if kind == "line":
            if c == "\n":
                stack.pop()
                out.append(c)
            i += 1
            continue
        if kind == "block":
            if text.startswith("*/", i):
                stack.pop()
                i += 2
            else:
                i += 1
            continue
        if kind == "char":
            if c == "\\":
                i += 2
            elif c == "'":
                stack.pop()
                i += 1
            else:
                i += 1
            continue
        if kind in ("str", "str_raw"):
            raw = kind == "str_raw"
            if not raw and c == "\\":
                i += 2
                continue
            if c == '"':
                run = 1
                while i + run < n and text[i + run] == '"':
                    run += 1
                if raw:
                    if run >= 3:
                        stack.pop()
                    i += run
                else:
                    stack.pop()
                    i += 1
                continue
            if c == "$" and text.startswith("${", i):
                stack.append(["interp", 1])
                i += 2
                continue
            i += 1
            continue
        if kind == "interp":
            depth = stack[-1][1]
            if c == "{":
                stack[-1][1] = depth + 1
                i += 1
            elif c == "}":
                if depth == 1:
                    stack.pop()
                else:
                    stack[-1][1] = depth - 1
                i += 1
            elif text.startswith('"""', i):
                stack.append(["str_raw", 0])
                i += 3
            elif c == '"':
                stack.append(["str", 0])
                i += 1
            elif c == "'":
                stack.append(["char", 0])
                i += 1
            elif text.startswith("//", i):
                stack.append(["line", 0])
                i += 2
            elif text.startswith("/*", i):
                stack.append(["block", 0])
                i += 2
            else:
                i += 1
            continue
        # plain code
        if text.startswith('"""', i):
            stack.append(["str_raw", 0])
            i += 3
        elif c == '"':
            stack.append(["str", 0])
            i += 1
        elif c == "'":
            stack.append(["char", 0])
            i += 1
        elif text.startswith("//", i):
            stack.append(["line", 0])
            i += 2
        elif text.startswith("/*", i):
            stack.append(["block", 0])
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def receiver_simple(receiver: str) -> str:
    """`Map<String, List<Foo>>` -> `Map`; strips generics, nullability and nested receivers."""
    return re.split(r"[<.?]", receiver.strip())[0].rsplit(".", 1)[-1]


def receiver_token(code: str, dot_index: int) -> str | None:
    """Identifier immediately left of a `.name` access, or None when it is not a plain name."""
    before = code[:dot_index].rstrip()
    if before.endswith("?"):
        before = before[:-1].rstrip()
    match = re.search(r"([A-Za-z_]\w*)$", before)
    if not match:
        return None
    token = match.group(1)
    head = before[: match.start(1)].rstrip()
    if head.endswith((".", "\"", "'")):
        return None  # chained access or string receiver: type is not obvious
    return token


def explicit_types(code: str, name: str) -> set[str]:
    """Simple type names declared for `name` (parameter or property annotations)."""
    types: set[str] = set()
    pattern = rf"\b{re.escape(name)}\s*:\s*([A-Z][\w.]*)"
    for hit in re.findall(pattern, code):
        types.add(hit.rsplit(".", 1)[-1])
    return types


CLASS_HEADER_RE = re.compile(r"\b(?:class|interface|object)\s+([A-Z]\w*)")
CTOR_PROP_RE = re.compile(r"\b(?:val|var)\s+([A-Za-z_]\w*)")


def strip_comments(text: str) -> str:
    """Drop comments but keep code *and* string literals (with their `${...}` expressions).

    The unused-import check needs this variant: `Uri` used only inside
    `"mobile/detail/$kind/${Uri.encode(id)}"` is very much used, while a name mentioned only in a
    comment is not. The full scanner strips strings, which cannot tell those two apart.
    """
    out: list[str] = []
    stack: list[list] = [["code", 0]]
    i, n = 0, len(text)
    while i < n:
        kind, depth = stack[-1]
        c = text[i]
        if kind == "line":
            if c == "\n":
                stack.pop()
                out.append(c)
            i += 1
            continue
        if kind == "block":
            if text.startswith("*/", i):
                stack.pop()
                i += 2
            else:
                i += 1
            continue
        if kind == "char":
            out.append(c)
            if c == "\\" and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == "'":
                stack.pop()
            i += 1
            continue
        if kind in ("str", "str_raw"):
            raw = kind == "str_raw"
            if not raw and c == "\\" and i + 1 < n:
                out.append(text[i : i + 2])
                i += 2
                continue
            if c == '"':
                run = 1
                while i + run < n and text[i + run] == '"':
                    run += 1
                if raw:
                    out.append(text[i : i + run])
                    if run >= 3:
                        stack.pop()
                else:
                    out.append('"')
                    stack.pop()
                i += run
                continue
            out.append(c)
            if c == "$" and text.startswith("${", i):
                # Depth starts at 0, not 1: `${` is the opening brace, so the matching `}` is seen
                # with depth 1 and closes the interpolation. Starting at 1 left it open forever,
                # which swallowed the rest of any file containing a `${...}` template - the checks
                # then silently stopped seeing most of that file.
                stack.append(["interp", 0])
                out.append(c)
                i += 1
                continue
            i += 1
            continue
        if kind == "interp":
            out.append(c)
            if c == "{":
                stack[-1][1] = depth + 1
            elif c == "}":
                if depth == 1:
                    stack.pop()
                else:
                    stack[-1][1] = depth - 1
            elif text.startswith('"""', i):
                out.append(text[i + 1 : i + 3])
                stack.append(["str_raw", 0])
                i += 3
                continue
            elif c == '"':
                stack.append(["str", 0])
            elif c == "'":
                stack.append(["char", 0])
            elif text.startswith("//", i):
                stack.append(["line", 0])
            elif text.startswith("/*", i):
                stack.append(["block", 0])
            i += 1
            continue
        # plain code
        out.append(c)
        if text.startswith('"""', i):
            out.append(text[i + 1 : i + 3])
            stack.append(["str_raw", 0])
            i += 3
            continue
        if c == '"':
            stack.append(["str", 0])
        elif c == "'":
            stack.append(["char", 0])
        elif text.startswith("//", i):
            stack.append(["line", 0])
        elif text.startswith("/*", i):
            stack.append(["block", 0])
        i += 1
    return "".join(out)


def class_members(code: str) -> dict[str, set[str]]:
    """Simple type name -> the members it declares (class body plus primary-constructor params).

    Used to decide whether a `receiver.name` access is a member of the receiver's own class (no
    import needed) or has to come from an extension property/function somewhere else. Example:
    `ProviderConnectionLimits` declares `manualFor`, so `limits.manualFor(id)` compiles without any
    import even though `Models.kt` also defines a `ProviderConnectionLimits.manualFor` extension.
    """
    out: dict[str, set[str]] = collections.defaultdict(set)
    for header in CLASS_HEADER_RE.finditer(code):
        name = header.group(1)
        body_start = None
        paren_start = None
        i, depth = header.end(), 0
        while i < len(code):
            ch = code[i]
            if ch == "(" and depth == 0 and paren_start is None:
                paren_start = i
            if paren_start is not None:
                if ch == "(":
                    depth += 1
                elif ch == ")":
                    depth -= 1
                    if depth == 0:
                        params = code[paren_start : i + 1]
                        out[name] |= set(CTOR_PROP_RE.findall(params))
                        paren_start = None
            elif ch == "{":
                body_start = i
                break
            elif ch == ";" or ch == "}":
                break
            i += 1
        if body_start is None:
            continue
        depth, body_end = 0, len(code)
        for j in range(body_start, len(code)):
            if code[j] == "{":
                depth += 1
            elif code[j] == "}":
                depth -= 1
                if depth == 0:
                    body_end = j
                    break
        out[name] |= set(MEMBER_RE.findall(code[body_start + 1 : body_end]))
    return out


def kt_files() -> list[pathlib.Path]:
    out: list[pathlib.Path] = []
    for d in SCAN_DIRS:
        base = ROOT / d
        if base.exists():
            out.extend(sorted(base.rglob("*.kt")))
    return out


def package_of(text: str) -> str:
    text = text.lstrip("\ufeff")  # some files carry a UTF-8 BOM
    m = re.search(r"^\s*package\s+([\w.]+)", text, re.M)
    return m.group(1) if m else ""


def parse_imports(text: str) -> tuple[set[str], set[str]]:
    names: set[str] = set()
    wildcards: set[str] = set()
    for m in re.finditer(r"^\s*import\s+([\w.*]+)(?:\s+as\s+(\w+))?", text, re.M):
        path, alias = m.group(1), m.group(2)
        if alias:
            names.add(alias)
        elif path.endswith(".*"):
            wildcards.add(path[:-2])
        else:
            names.add(path.rsplit(".", 1)[1])
    return names, wildcards


def build_index(files: list[pathlib.Path]):
    """Top-level declarations per package, extension declarations, and member names."""
    top_level: dict[str, set[str]] = collections.defaultdict(set)
    ext_names: dict[str, set[str]] = collections.defaultdict(set)
    ext_receivers: dict[str, set[str]] = collections.defaultdict(set)
    exported: dict[str, set[str]] = collections.defaultdict(set)
    members: set[str] = set()
    member_of_type: dict[str, set[str]] = collections.defaultdict(set)
    for f in files:
        text = f.read_text(encoding="utf-8", errors="replace")
        pkg = package_of(text)
        for name in DECL_RE.findall(strip_non_code(text)):
            top_level[pkg].add(name)
        code = strip_non_code(text)
        for recv, name in EXT_PROP_RE.findall(text):
            ext_names[name].add(pkg)
            ext_receivers[name].add(receiver_simple(recv))
        for recv, name in EXT_FUN_RE.findall(text):
            ext_names[name].add(pkg)
            ext_receivers[name].add(receiver_simple(recv))
        members |= set(MEMBER_RE.findall(code))
        for cls, names in class_members(code).items():
            member_of_type[cls] |= names
        # Every import anywhere in the repo is evidence that `pkg.Name` exists, which is what
        # lets us flag a *missing* import for a library symbol the file never mentions.
        for m in re.finditer(r"^\s*import\s+([\w.]+)", text, re.M):
            path = m.group(1)
            if path.endswith(".*"):
                continue
            pkg, _, simple = path.rpartition(".")
            exported[simple].add(pkg)
    return top_level, ext_names, ext_receivers, exported, members, member_of_type


def string_resources() -> set[str]:
    path = ROOT / "app/src/main/res/values/strings.xml"
    ET.parse(path)  # raises on malformed XML
    return set(re.findall(r'<string name="([^"]+)"', path.read_text(encoding="utf-8")))


def check_file(
    path: pathlib.Path,
    index: tuple,
    strings: set[str],
) -> list[str]:
    top_level, ext_names, ext_receivers, exported, members, member_of_type = index
    raw = path.read_text(encoding="utf-8", errors="replace")
    code = strip_non_code(raw)
    pkg = package_of(raw)
    imported, wildcards = parse_imports(raw)
    findings: list[str] = []

    # --- 1. references to symbols this file cannot resolve -----------------------------
    declared = set(DECL_RE.findall(code)) | set(PARAM_RE.findall(code))
    declared |= set(LAMBDA_PARAM_RE.findall(code)) | set(FOR_RE.findall(code))
    for group in DESTRUCTURE_RE.findall(code):
        declared |= {part.split(":")[0].strip() for part in group.split(",") if part.strip()}
    visible_packages = {pkg} | wildcards
    visible = set(imported) | declared | DEFAULT_TYPES | STDLIB_MEMBERS
    # Names whose declared type is Modifier: they are legal receivers for a modifier chain.
    modifier_named = {"Modifier", "modifier", "this"} | set(
        re.findall(r"\b([a-z_]\w*)\s*:\s*(?:Modifier\??|[A-Za-z0-9_.]*Modifier)", code)
    )
    for package in visible_packages:
        visible |= top_level.get(package, set())

    def resolved(name: str) -> bool:
        if name in visible:
            return True
        packages = exported.get(name)
        return bool(packages and packages & visible_packages)

    reported: set[str] = set()
    for match in CAP_RE.finditer(code):
        name = match.group(1)
        if name.isupper() or resolved(name):
            continue
        generated = GENERATED_RE.match(name)
        if generated and resolved(generated.group(1) or generated.group(2)):
            continue  # emitted by Hilt/Room/Dagger at build time for a type that is in scope
        before = code[: match.start()].rstrip()
        if before.endswith((".", "@", "::")):
            continue  # enum/companion/annotation member or callable reference
        if name not in reported:
            reported.add(name)
            findings.append(f"unresolved symbol '{name}' — missing import?")

    # `kotlinx.coroutines.awaitCancellation()`: a call qualified by its own package is resolved.
    package_qualified = {
        m.group(2)
        for m in QUALIFIED_CALL_RE.finditer(code)
        if m.group(1) in exported.get(m.group(2), set())
    }
    for regex in (DOT_CALL_RE, CALL_RE):
        for name in sorted(set(regex.findall(code))):
            if name in reported or resolved(name) or name in members or name in package_qualified:
                continue
            packages = exported.get(name)
            if not packages or packages & visible_packages:
                continue
            reported.add(name)
            findings.append(
                f"unresolved call '{name}()' — provided by {', '.join(sorted(packages))} (missing import?)",
            )

    # --- 1b. Compose/library modifier extensions used without an import ---------------------
    # `Modifier.focusRequester(...)` is an AndroidX extension: nothing in this repo declares it,
    # so rule 2 cannot see it, and a missing import only shows up in CI. Report any call whose
    # receiver is a modifier chain (`Modifier.x`, `modifier.x`, `.x(...)` after another modifier).
    for match in DOT_CALL_RE.finditer(code):
        name = match.group(1)
        if name not in LIBRARY_MODIFIER_EXTS or name in imported:
            continue
        # `declared`/`resolved` only: `members` is a repo-wide union of every member name, and
        # `val focusRequester = remember { FocusRequester() }` elsewhere in the app would
        # otherwise mask a genuinely missing import here.
        if name in declared or resolved(name):
            continue
        if not in_modifier_chain(code, match.start(), modifier_named):
            continue
        line = code[: match.start()].count("\n") + 1
        findings.append(
            f"line {line}: '.{name}(...)' needs an explicit import "
            f"(androidx.compose.ui.focus.focusRequester / androidx.compose.foundation.*)",
        )

    # --- 1c. `$name` inside a string that Kotlin would read as a template ----------------
    findings.extend(string_template_findings(raw, declared))

    # --- 2. extension declarations used without an import ------------------------------
    # Two passes of increasing confidence:
    #   * typed   — the file spells out the receiver's type and it matches this extension's
    #               receiver (`state: WatchHistory?` + `state.fraction`).
    #   * untyped — the receiver's type is inferred (`it.fraction` inside a `takeIf`). The
    #               receiver's type is then deduced from its *sibling* accesses: if `it.positionMs`
    #               is a member of `WatchHistory` somewhere in the repo and this extension also
    #               targets `WatchHistory`, the access needs an import.
    # Either way a member of the receiver's own class always wins, which is why
    # `ProviderConnectionLimits.manualFor` and `TrailerSource.label` are not reported.
    ext_hits: dict[tuple[str, str], tuple[str, set[str]]] = {}
    for match in ACCESS_RE.finditer(code):
        name = match.group(1)
        if name not in ext_names or name in imported or (ext_names[name] & visible_packages):
            continue
        receiver = receiver_token(code, match.start())
        if receiver is None:
            continue
        types = explicit_types(code, receiver)
        if types & ext_receivers.get(name, set()):
            if any(name in member_of_type.get(t, set()) for t in types):
                continue  # the receiver's own class declares this member: members win
            evidence = "receiver type"
        else:
            # Deduce the receiver's type from its sibling accesses: `it.positionMs` is a member of
            # WatchHistory, and `fraction` is an extension on WatchHistory -> missing import.
            siblings = {
                other.group(1)
                for other in ACCESS_RE.finditer(code)
                if other.group(1) != name
                and receiver_token(code, other.start()) == receiver
            }
            inferred = {
                cls
                for cls, names in member_of_type.items()
                if names & siblings
                and cls in ext_receivers.get(name, set())
                and name not in names  # the class owns this member itself: no import needed
            }
            if not inferred:
                continue
            evidence = "receiver type inferred from " + ", ".join(sorted(inferred))
        ext_hits
        ext_hits.setdefault((receiver, name), ("", set()))[1].update(ext_names[name])
        ext_hits[(receiver, name)] = (evidence, ext_hits[(receiver, name)][1])
    for (receiver, name), (evidence, packages) in sorted(ext_hits.items()):
        findings.append(
            f"extension '{receiver}.{name}' is declared in {', '.join(sorted(packages))} — "
            f"needs an explicit import ({evidence})",
        )

    # --- 3. unused imports (warnings: Kotlin only warns, but dead imports hide real mistakes) --
    body = re.sub(
        r"^\s*import\s+[\w.*]+(?:\s+as\s+\w+)?\s*$",
        "",
        strip_comments(raw),
        flags=re.M,
    )
    for name in sorted(imported):
        if name in DEFAULT_TYPES or name in {"getValue", "setValue", "invoke", "component1", "component2"}:
            continue
        if not re.search(r"\b" + re.escape(name) + r"\b", body):
            findings.append(f"warning: unused import '{name}'")

    # --- 4. brace / paren balance ------------------------------------------------------
    for opener, closer, label in (("{", "}", "braces"), ("(", ")", "parens")):
        delta = code.count(opener) - code.count(closer)
        if delta:
            findings.append(f"{label} out of balance by {delta}")

    # --- 5. every R.string reference resolves -----------------------------------------
    for ref in sorted(set(re.findall(r"R\.string\.([A-Za-z0-9_]+)", raw))):
        if ref not in strings:
            findings.append(f"R.string.{ref} does not exist in strings.xml")

    # --- 6. a refused resource must not become a crash ----------------------------------
    # `acquire*()` is a request for a scarce resource (decoders, connections) whose "no" is a
    # normal answer. `check(budget.acquireFullscreen())` turned that answer into an
    # IllegalStateException and took the TV player down with it; the fix is to log and adapt.
    for match in THROWING_ACQUIRE_RE.finditer(code):
        findings.append(
            f"'{match.group(1)}()' refusal is thrown at line "
            f"{code[: match.start()].count(chr(10)) + 1} — an unavailable decoder/connection is an "
            f"expected state: log it and continue",
        )

    # --- 7. mangled text from an encoding round trip ------------------------------------
    # No exemption list: every file that used to carry pre-existing damage has been repaired, so a new
    # hit is always a new mistake — overwhelmingly a shell redirect or a tool that re-encoded a file.
    for match in MOJIBAKE_RE.finditer(raw):
        line = raw[: match.start()].count("\n") + 1
        findings.append(
            f"mojibake {match.group(0)!r} at line {line} — this text was re-encoded by a tool; "
            f"rewrite it as UTF-8 (see the mangled-text rule in this file)",
        )

    # --- 8. a lambda literal on the line after a call ------------------------------------
    findings.extend(trailing_lambda_findings(raw))

    # --- 9. stringResource passed into a LazyListScope / LazyGridScope extension ----------
    findings.extend(lazy_scope_string_resource_findings(raw))

    return findings


SELFTEST_CASES = [
    # (label, expected finding substring, fixture source)
    (
        "missing Compose modifier extension import (the focusRequester regression)",
        "'.focusRequester(...)' needs an explicit import",
        """
package com.nova.iptv.demo
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.fillMaxWidth
fun demo(focus: FocusRequester): Modifier = Modifier
    .fillMaxWidth()
    .focusRequester(focus)
""",
    ),
    (
        "literal dollar sign read as a template (the DocumentsStub regression)",
        "'$DocumentsStub' inside a string is parsed as a template",
        """
package com.nova.iptv.demo
fun demo(): Boolean =
    isStub("com.google.android.tv.frameworkpackagestubs", "com.google.android.tv.frameworkpackagestubs.Stubs$DocumentsStub")
""",
    ),
    (
        "missing Compose import (the MobileSortControls regression)",
        "unresolved symbol 'Column'",
        """
package com.nova.iptv.demo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
@Composable
fun Demo() {
    Column(Modifier.fillMaxWidth()) { }
}
""",
    ),
    (
        "missing extension import, typed receiver (the MobileDetailScreen regression)",
        "extension 'state.fraction'",
        """
package com.nova.iptv.demo
import com.nova.iptv.domain.model.WatchHistory
fun demo(state: WatchHistory?): Float = state?.fraction ?: 0f
""",
    ),
    (
        "missing extension import, inferred receiver (the MobileNavHost regression)",
        "extension 'it.fraction'",
        """
package com.nova.iptv.demo
import com.nova.iptv.domain.model.WatchHistory
fun demo(history: Map<String, WatchHistory>): Boolean =
    history["x"]?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f } != null
""",
    ),
    (
        "brace imbalance",
        "braces out of balance",
        """
package com.nova.iptv.demo
fun demo(): Int {
    if (true) {
        return 1
    return 2
""",
    ),
    (
        "unknown string resource",
        "R.string.mobile_does_not_exist_zzz",
        """
package com.nova.iptv.demo
val label = R.string.mobile_does_not_exist_zzz
""",
    ),
    (
        "lambda literal read as the previous call's trailing argument (the MobileLiveScreen regression)",
        "trailing lambda argument",
        """
package com.nova.iptv.demo
fun demo(base: Int): (Int) -> Int {
    val offset = base + 1
    { value: Int -> value + offset }
}
""",
    ),
    (
        "text mangled by an encoding round trip",
        "mojibake",
        # The only intentionally damaged fixture in this file: rule 7 must see it.
        """
package com.nova.iptv.demo
val label = "Now  Â·  Next"
""",
    ),
    (
        "thrown decoder-budget refusal (the TV crash)",
        "'acquireFullscreen()' refusal is thrown",
        """
package com.nova.iptv.demo
fun demo(budget: Any): Boolean {
    releaseMultiView()
    check(budget.acquireFullscreen()) { "Fullscreen decoder budget unavailable" }
    return true
}
""",
    ),
    (
        "unused import",
        "unused import 'VodItem'",
        """
package com.nova.iptv.demo
import com.nova.iptv.domain.model.VodItem
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
fun demo(state: WatchHistory?): Float = state?.fraction ?: 0f
""",
    ),
    (
        "stringResource passed into LazyListScope extension (the MobileSearchScreen regression)",
        "stringResource(...) is passed into LazyListScope/LazyGridScope extension 'searchRail",
        """
package com.nova.iptv.demo
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
private fun LazyListScope.searchRail(title: String) {
    item { }
}
@Composable
fun Demo() {
    LazyColumn {
        searchRail(title = stringResource(R.string.cat_live))
    }
}
""",
    ),
]

SELFTEST_CONTROLS = [
    """
package com.nova.iptv.demo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
@Composable
fun Demo() {
    Column(Modifier.fillMaxWidth()) { }
}
""",
    """
package com.nova.iptv.demo
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
fun demo(state: WatchHistory?): Float = state?.fraction ?: 0f
""",
    """
package com.nova.iptv.demo
import com.nova.iptv.domain.model.WatchHistory
import com.nova.iptv.domain.model.fraction
fun demo(history: Map<String, WatchHistory>): Boolean =
    history["x"]?.takeIf { it.positionMs > 10_000L && it.fraction < 0.96f } != null
""",
    """
package com.nova.iptv.demo
fun demo(budget: Any): Boolean {
    releaseMultiView()
    if (!budget.acquireFullscreen()) {
        log("fullscreen decoder budget refused; continuing")
    }
    return true
}
""",
    # The same lambda, bound to an explicitly typed val first - the fix for the regression above.
    """
package com.nova.iptv.demo
fun demo(base: Int): (Int) -> Int {
    val offset = base + 1
    val add: (Int) -> Int = { value -> value + offset }
    return add
}
""",
    # A `${...}` template followed by a string that looks like a comment opener: the comment stripper
    # once left the interpolation open forever, so the `"*/*"` below started a block comment that ate
    # the rest of the file. `Uri` then read as unused - a false warning that hid the region from
    # every later check too. This control fails loudly if that regression comes back.
    """
package com.nova.iptv.demo
import android.net.Uri
fun demo(name: String): String {
    val label = "hello ${name}"
    val mime = "*/*"
    return Uri.encode(label) + mime
}
""",
    # Rule 9 fix shape: resolve the string in the composable, pass a plain String into the scope ext.
    """
package com.nova.iptv.demo
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
private fun LazyListScope.searchRail(title: String) {
    item { }
}
@Composable
fun Demo() {
    val titleLive = stringResource(R.string.cat_live)
    LazyColumn {
        searchRail(title = titleLive)
    }
}
""",
    # A call qualified by its own package needs no import, and kotlin.AssertionError is a default
    # typealias. Both once produced false "hard" findings (PlaylistRepository.kt, RecordingCleanupTest).
    """
package com.nova.iptv.demo
suspend fun demo(): Nothing {
    if (System.nanoTime() < 0) throw AssertionError("clock went backwards")
    kotlinx.coroutines.awaitCancellation()
}
""",
    # Hilt generates `Foo_Application` for `@CustomTestApplication interface Foo` (NovaTestRunner).
    """
package com.nova.iptv.demo
interface DemoHiltTestApplication
fun appClass(loader: ClassLoader): String = loader.toString() + DemoHiltTestApplication_Application::class.java.name
""",
]


def selftest() -> int:
    """Prove the checks still catch the regressions they were written for.

    Each fixture is a miniature of a real bug that reached the local Gradle build; the control
    fixtures are the same code with the imports restored and must stay silent. Run this after
    editing the checks — the value of the tool is entirely in these detections.
    """
    import tempfile

    index = build_index(kt_files())
    strings = string_resources()
    failures = 0
    with tempfile.TemporaryDirectory() as tmp:
        for i, (label, expected, source) in enumerate(SELFTEST_CASES):
            path = pathlib.Path(tmp) / f"Case{i}.kt"
            path.write_text(source)
            findings = check_file(path, index, strings)
            hit = any(expected in f for f in findings)
            print(f"[{'ok  ' if hit else 'FAIL'}] {label}: expected {expected!r}")
            if not hit:
                failures += 1
                for f in findings:
                    print(f"          got: {f}")
        for i, source in enumerate(SELFTEST_CONTROLS):
            path = pathlib.Path(tmp) / f"Control{i}.kt"
            path.write_text(source)
            findings = check_file(path, index, strings)
            print(f"[{'ok  ' if not findings else 'FAIL'}] control {i} (imports restored) must be silent")
            if findings:
                failures += 1
                for f in findings:
                    print(f"          got: {f}")
    print(f"\nselftest: {len(SELFTEST_CASES) + len(SELFTEST_CONTROLS)} case(s), {failures} failure(s)")
    return 1 if failures else 0


def main(argv: list[str]) -> int:
    if "--selftest" in argv:
        return selftest()
    all_files = kt_files()
    targets = [pathlib.Path(a).resolve() for a in argv[1:]] or all_files
    index = build_index(all_files)
    strings = string_resources()

    total = 0
    errors = 0
    for target in targets:
        if not target.exists() or target.suffix != ".kt":
            continue
        findings = check_file(target, index, strings)
        if not findings:
            continue
        total += len(findings)
        # Per-finding severity: counting per *file* let one unused import mask a hard compile
        # error in the same file.
        errors += sum(1 for f in findings if not f.startswith("warning"))
        rel = target.relative_to(ROOT)
        print(f"\n{rel}")
        for f in findings:
            print(f"  - {f}")

    summary = f"\nchecked {len(targets)} file(s): {total} finding(s)"
    if errors:
        summary += f" ({errors} hard finding(s))"
    elif total:
        summary += f" ({total} warning(s) only, no missing imports)"
    print(summary)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
