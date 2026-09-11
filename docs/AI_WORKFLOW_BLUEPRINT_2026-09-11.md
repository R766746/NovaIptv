# AI-Assisted Development Blueprint — NovaIptv / Vesper

Date: 2026-09-11
Scope: model routing, session resilience, and Android Studio integration for
DeepSeek Harness (`dsh`) driven by the Cheaper Inference gateway.

Every factual claim below was checked on 2026-09-11 against the npm registry,
the `deepseek-ai/deepseek-harness` source and docs, the Cheaper Inference
docs/catalog, and this repository. Section 8 lists what could **not** be
verified.

---

## 0. Five corrections to the brief

These change the plan, so they come first.

| # | Assumption in the brief | What the evidence says |
|---|---|---|
| 1 | "Gemini 3 Flash Preview (1M input context)" | `gemini-3-flash-preview` is the **December 2025** model ($0.50 / $3.00, 1M/64k). It has been superseded by Gemini 3.5 → 3.6 → **3.7** (2026-08-13, $0.75 / $3.75, 1M context, 65,536 max output) → 3.8 (2026-09-02). The Cheaper Inference docs playground defaults to **`gemini-3.7-flash`** at "30% below list". Ask for `gemini-3.7-flash`, not the preview id. |
| 2 | "DeepSeek Harness JetBrains IDE plugin for Android Studio" | There is **no official** plugin. There are three independent community plugins (§5). None is endorsed by DeepSeek or JetBrains. |
| 3 | "large layout files" cause context bloat | This app has **zero** XML layout files — `find app/src -type d -name "layout*"` returns 0. `app/src/main/res/` contains only `drawable*`, `font`, `mipmap*`, `values`, `xml`. The UI is 100% Jetpack Compose. Your bloat is Compose *screen* files: `HomeScreen.kt` 1,916 lines / 90 KB, `SettingsScreen.kt` 1,480 L / 78 KB, `PlayerScreen.kt` 1,094 L / 55 KB. |
| 4 | `.gradle` / `build` can be excluded with ignore rules | **No.** dsh's search tools are documented to *"include hidden and ignored files while excluding VCS metadata"* (`packages/fs/tool-fs-search/README.md`). `.gitignore` and `.aiexclude` do not keep build output out of a dsh `glob` or `grep`. See §6. |
| 5 | `deepseek-v4.1-flash` is a cheap alternative | It is a **mid-tier** price: $0.30 / $1.20 list, $0.12 / $0.48 discounted — 1.5× Luna's input price. The genuinely cheap tiers are `deepseek-v4-flash-0731` ($0.05 / $0.09) and `deepseek-v4-flash` ($0.07 / $0.14). |

Also worth knowing about this repo specifically: the largest single context risk
is **not** build output. It is the ~40 root-level planning/audit markdown files
totalling **378,466 bytes ≈ 95K tokens**, several of which (including
`AGENT_HANDOFF.md`) instruct the agent to "read this file first". A naive agent
spends ~95K tokens re-reading stale history before it writes a line of code.
`AGENTS.md` (added in this change) exists to stop that.

---

## 1. Model routing strategy

### 1.1 Prices

Snapshot of the Cheaper Inference live catalog and docs, 2026-09-11. These are
**market-linked and change**; re-read the catalog in your dashboard before you
budget. Base URL `https://api.cheaperinference.com/v1`, `Authorization: Bearer ci_live_...`.

| Model | List in/out per 1M | Discounted in/out | Role |
|---|---|---|---|
| `gpt-5.6-sol` | $2.00 / $10.00 | **$1.00 / $5.00** | Tier 1 — hard reasoning |
| `gemini-3.7-flash` | $0.75 / $3.75 | **~$0.525 / $2.625** (30% off) | Tier 2b — big context + vision |
| `deepseek-v4.1-flash` | $0.30 / $1.20 | **$0.12 / $0.48** | Tier 2c — mid reasoning |
| `glm-5.3-flash` | $0.14 / $0.50 | **$0.10 / $0.35** | Tier 3 |
| `gpt-5.6-luna` | $0.20 / $1.20 | **$0.08 / $0.48** | Tier 2 — default workhorse |
| `deepseek-v4-flash` | $0.13 / $0.25 | **$0.07 / $0.14** | Tier 3 |
| `deepseek-v4-flash-0731` | $0.083 / $0.15 | **$0.05 / $0.09** | Tier 3 — cheapest |

Cost of one representative heavy agentic session (**250K input / 30K output**
tokens, i.e. several tool round-trips over a large file):

| Model | Cost/session | × cost of the cheapest |
|---|---|---|
| `gpt-5.6-sol` | $0.400 | 26× |
| `gemini-3.7-flash` | $0.210 | 14× |
| `deepseek-v4.1-flash` | $0.044 | 2.9× |
| `glm-5.3-flash` | $0.036 | 2.3× |
| `gpt-5.6-luna` | $0.034 | 2.3× |
| `deepseek-v4-flash` | $0.022 | 1.4× |
| `deepseek-v4-flash-0731` | $0.015 | 1.0× |

**The routing insight:** Sol costs 26× the cheapest model per session, but the
tasks where it pays for itself are exactly the ones this codebase has —
concurrency, decoder ownership, lifecycle ordering — where a wrong answer costs
you hours of debugging on a physical Android TV. Everything else should be Luna
or cheaper.

### 1.2 Routing table (mapped to real files in this repo)

| Task | Concrete files | Model | Why |
|---|---|---|---|
| ExoPlayer/Media3 lifecycle, decoder ownership, audio focus, multiview slot arbitration, PiP entry/exit | `data/player/PlayerManager.kt` (1,033 L), `ui/player/PlayerViewModel.kt` (1,140 L) | **`gpt-5.6-sol`, effort `high`** | Multi-invariant state reasoning across coroutines, `Flow` collection and Android lifecycle callbacks. Highest cost of a silent mistake in the app. |
| Recording: WorkManager foreground contract, retention, storage resilience, retry | `data/recordings/RecordingService.kt` (943 L), `RecordingRepository.kt` (1,079 L) | **`gpt-5.6-sol`** | Foreground-service and scope-cancellation correctness; failure mode is a Play policy rejection or a leaked decoder. |
| M3U parsing: `#EXTINF` attributes, `tvg-*`, `group-title`, malformed lines, CRLF/BOM | `data/playlist/M3uParser.kt` (9.4 KB) | **`gpt-5.6-luna`** | String/edge-case work with 80 existing JVM test files as a cheap oracle. Write the tests first, then let Luna iterate against them. |
| Playlist import/merge: refresh-preserved fields, hidden/pinned/alias, schema-v9 override layer | `PlaylistImporter.kt` (600 L), `PlaylistRepository.kt` (1,047 L) | **`gpt-5.6-luna`**, escalate the *diff-preservation invariant* to **Sol** | The mechanical merge is Luna-grade; the "never clobber user edits on refresh" invariant is Sol-grade. Split the task. |
| Xtream Codes endpoints, credential vaulting, portal latency, connection caps | `data/playlist/XtreamUrls.kt`, `data/remote/`, `data/backup/` | **`gpt-5.6-luna`** | URL/JSON shaping plus the existing security rules in `SECURITY_ERROR_REDACTION_2026-09-09.md`. |
| Compose UI on the large screens; TV focus/D-pad; 2×2 multiview layout | `ui/home/HomeScreen.kt` (1,916 L), `ui/settings/SettingsScreen.kt` (1,480 L), `ui/player/PlayerScreen.kt` (1,094 L), `ui/multiview/MultiViewScreen.kt` (777 L) | **`gemini-3.7-flash`** | 1M context holds a whole 90 KB screen **plus** `ui/components/Components.kt` (963 L) **plus** the theme in one request — no chunking, no "the file was truncated". `input: [text, image]` lets you attach a TV screenshot and ask for the layout delta. |
| Room entities/DAOs, migrations, Paging | `data/local/entity/Entities.kt` (657 L), `dao/Daos.kt` (897 L) | **`gpt-5.6-luna`** | Mechanical, and `app/schemas/` gives you a hard check on every migration. |
| EPG parsing, Moshi JSON models, guide grid | `data/epg/`, `ui/guide/` | **`gpt-5.6-luna`** | Same class of work as M3U. |
| Bulk/mechanical: string extraction to `strings.xml`, renames, KDoc, test scaffolding, deleting dead code | repo-wide | **`deepseek-v4-flash-0731`** | 26× cheaper than Sol; correctness is verifiable by `lintDebug` + `testDebugUnitTest`. |
| Commit-message / changelog / status-doc drafting | `STATUS.md`, `docs/` | **`deepseek-v4-flash-0731`** | Zero-risk prose. |
| Pre-commit diff review ("what could break?") | `git diff` | **`gpt-5.6-sol`** | Small context, so Sol is cheap here — a few cents — and this is the highest-value place to spend it. |
| **dsh automatic context compaction** | harness-internal | **`deepseek-v4-flash-0731`** | Runs unattended on every session crossing the compaction threshold. Routing the summary call to the cheapest model is the single highest-leverage saving in this document. |

### 1.3 Three cost levers that beat model choice

1. **Prompt caching.** Cheaper Inference passes `cache_control` through at
   provider-specific rates. Agentic loops resend the same prefix every turn, so
   a cache hit collapses the dominant cost. Gemini 3.7 Flash cached input is
   ~$0.075/M — about 7× cheaper than its uncached input. Keep your system prompt
   and `AGENTS.md` **byte-stable** so the prefix actually caches; editing
   `AGENTS.md` mid-session invalidates it.
2. **Compaction routing.** See the last row above. Defaults: fires at
   `thresholdRatio` 0.8 of the model window, retains `retainRatio` 0.16, summary
   capped at `maxTokens` 8192 — and by default the summary is produced by
   **whatever model the conversation is using**. On a Sol session that is a
   $5/M-output call to summarise your own chat. Point it at the cheap tier.
3. **Search-result caps.** dsh's `rawOutputMaxBytes` defaults to
   **20,000,000 bytes** of ripgrep stdout per search. One badly aimed `grep`
   can burn a whole window. Drop it to ~2 MB (§6).

### 1.4 Do not rely on the gateway for task routing

The gateway offers `X-CI-Route: auto` and automatic fallback to equal-or-lower
cost routes. Useful for *availability*, but it is not a task router, and dsh
selects **one model per session** (a session that has sent a request keeps the
model recorded in its own log). Routing in dsh is therefore a **per-session
discipline**, not an automatic feature: start the session on the right tier, and
start a new session when the task class changes.

---

## 2. Crash and memory recovery

### 2.1 Your failure mode is already solved by dsh core — not by a plugin

What dsh's persistence layer actually does (`docs/subsystems/persistence.md`,
`docs/subsystems/session.md`):

- A session is an **append-only event log**, the single source of truth. The LLM
  message history is *derived* from the log, never stored separately — replay is
  re-derivation.
- The shipped backend (`dsh-session-persistence-jsonl`) writes **per-batch
  `fsync` appends** of checksummed concatenated Zstandard frames, with
  crash-safe atomic materialization.
- A log that dies mid-turn keeps its open `turn/start`. On resume, dsh computes
  `interruptedTurnClosers` — missing tool errors, any open `step/end`, and a
  synthetic `turn/end { reason: 'interrupted' } }` — and appends them before
  publishing the session. `interrupted` is the one turn-end reason no live loop
  ever emits, so a crash is *detectable*, not silently truncated.
- A compaction interrupted by a crash leaves an unmatched `compaction/start`,
  which is recognized as an orphaned lock rather than a false "finished".

**Conclusion:** "the connection dropped and the AI lost its place" is not a
memory problem in dsh; the durable log survives it. What you actually lose on a
drop is the *in-flight request*. Two layers cover that:

- **Provider retry.** `retryPolicy` per route; omission already means *normal
  mode with five retries*, executed by `dsh-llm-retry`. Set `maxRetries: 8`.
- **Gateway retry + fallback.** Cheaper Inference retries automatically and
  falls back to alternative routes at equal or lower cost.

### 2.2 "Token expired" is probably your key, not the network

Cheaper Inference keys can be restricted by *model, IP range, expiration,
request rate, concurrency, or monthly spend*. If you created a key with an
expiration, you have scheduled your own outage. Create a key scoped to
**inference** with no expiration (or a long one), and a separate `usage:read`
key for dashboards.

### 2.3 The plugin stack, assessed honestly

| Component | What it really does | Verdict for your stated goal |
|---|---|---|
| `dsh-undo-plugin` (0.1.0-rc.8, MIT, third-party maintainer) | Message-level rollback from a **plugin-private shadow Git** snapshot (never touches your `.git`), forks the conversation, `/undo` lineage timeline, session archiving. Requires dsh ≥ 0.1.0-rc.6. | Solves **regret** (undo an edit you dislike). Does **not** address connection loss. Nice to have; not the fix. |
| `dsh-mnemon` (0.5.7, MIT, third-party) | Three-tier memory (runtime / archive / memory spaces), 9 provider packages — `mem0`, `supermemory`, `byterover`, `honcho`, `retaindb`, `hindsight`, `holographic`, `openviking`, plus `mnemon-native`. | Powerful, but **most providers are cloud services** — that is the opposite of local-first. If you use it, pin the `mnemon-native` provider. |
| dsh native memory | No memory server ships in the composition. `docs/user/guide/mcp-memory.md` offers three **default-off** MCP reference configs (Memorix 1.3.0, `@modelcontextprotocol/server-memory`, Engram), enabled via `--patch`, explicitly "interoperability examples only… does not imply endorsement". | Cheapest to adopt if you genuinely need cross-session semantic recall. |
| **`AGENTS.md`** | `@deepseek-ai/dsh-agent-instructions` auto-loads `AGENTS.md`, then `CLAUDE.md`, from the project root (walking up to the nearest `.git` marker — `DEFAULT_PROJECT_ROOT_MARKERS = ['.git']`), plus `AGENTS.local.md` / `CLAUDE.local.md` overlays and a user-global `$DSH_HOME/AGENTS.md`. Per-file cap `maxSourceBytes` = 1 MiB. | **This is the superior local-first solution.** It is a versioned file in Git, costs ~1–2K tokens, survives any drop, needs no plugin, has no version coupling to a preview harness, and is read by Codex and Claude Code too. |

### 2.4 Recommended resilience stack (in priority order)

1. **`AGENTS.md` in the repo** (added in this change) — the durable brief.
   Re-read on every session automatically; it is what makes a fresh session
   productive in one request instead of twenty.
2. **Durable session log** — already on by default. Nothing to configure.
3. **`retryPolicy.maxRetries: 8`** on the provider route.
4. **`STATUS.md` as the handoff surface** — append 3–8 lines at the end of each
   work unit (§7 of `AGENTS.md`). This is the recovery artifact for *semantic*
   progress, which no log replay can reconstruct.
5. **Git as the undo layer** — commit per work unit; use
   `git worktree`/`git switch -c` per task. Free, boring, no plugin coupling.
6. **Optional, last:** `dsh-undo-plugin` pinned, if you want in-conversation
   rollback ergonomics. Skip `dsh-mnemon` until §4 of `AGENTS.md` proves
   insufficient.

---

## 3. Android Studio integration

### 3.1 What actually exists (all community, none official)

| Plugin | Marketplace id | Status | Notes |
|---|---|---|---|
| **DeepSeek Harness Integration** — harcochen | `plugin/33924-deepseek-harness-integration` | v0.3.0, updated 2026-09-08 | "Compatible with IntelliJ IDEA, Android Studio and 13 more." Local runtime start/stop/restart, IntelliJ **Password Safe** for keys, native diffs, model chooser. Requires **IntelliJ Platform 2024.3+ with JCEF**; runtime startup needs Node.js + pnpm/npm/npx or an installed `dsh`. States it is not endorsed by DeepSeek or JetBrains. |
| **DeepSeek Harness** — tieJiangW | `plugin/33820-deepseek-harness` | v0.1.3 | Embeds the full dsh Web UI in a JCEF tool window plus an MCP bridge exposing 6 `ide_*` tools (`ide_get_selection`, `ide_get_open_files`, `ide_get_project_tree`, `ide_get_sent_selection`, `ide_open_file`, `ide_reveal_file`). ~93 MB with bundled runtime. **Pins dsh to 0.1.1-rc.2** — stale against the current 0.1.5-rc.x line. |
| **HarnessAPI** — Petr Piatkov | `plugin/33753-harnessapi` | 0.2.8 | Supervised local dsh sidecar, write approvals, Jira/Confluence/GitLab, live token meter wired to the context gauge, compaction reporting aligned to the runtime's 80% policy. |

**Recommendation: `33924` (DeepSeek Harness Integration).** It is the only one of
the three that manages an *existing* dsh runtime rather than shipping its own, so
it will not strand you on a stale harness version — which is the failure mode
`33820`'s `0.1.1-rc.2` pin guarantees. Verify your Android Studio build is on
IntelliJ Platform 2024.3 or newer before installing (§8).

### 3.2 The editor-protocol alternative

If the JCEF plugins misbehave, the durable path is the **Agent Client Protocol**,
not a bespoke IDE plugin. `@openma/deepseek-harness-acp` composes the harness
in-process, reuses `$DSH_HOME` (same credential store, settings, presets **and
session logs** — "conversations started in the Web UI can be listed and loaded
from the editor"), and works from Zed/Backchat today. JetBrains' ACP support is
the thing to watch; note the name collision — dsh's own `packages/acp` is Zed's
Agent Client Protocol, while `dsh-plugin-acp` / `@agenticcontrolplane/dsh` is an
unrelated governance product that shares the acronym.

### 3.3 Keep Android Studio and dsh pointed at the same workspace

The `.run/app.run.xml` config in this repo is standard AGP run config — nothing
to change. What matters is that the IDE and the agent share one working tree, so
what the agent edits is what the IDE compiles. Use one clean worktree (§6) and
open *that* in Android Studio.

---

## 4. Step-by-step setup

### Step 1 — Node and dsh

```bash
node --version            # needs Node 22 (dsh uses Promise.withResolvers
                          # and node:zlib zstd streams; under Node 20 it fails
                          # at boot with errors that do not mention Node)
npm install -g @deepseek-ai/dsh
dsh web                   # Web UI at http://127.0.0.1:3080
```

Verified on npm, 2026-09-11: `@deepseek-ai/dsh` dist-tags are
`latest: 0.1.5-rc.1` (published 2026-09-10), `next: 0.1.5-rc.2`,
`alpha: 0.1.5-alpha.2`. It is a **developer preview**; the README states
"THERE WILL BE COMPATIBILITY-BREAKING CHANGES." Pin the version you validate:

```bash
npm install -g @deepseek-ai/dsh@0.1.5-rc.1
```

### Step 2 — Workspace hygiene (do this before the first session)

**Do not branch from `origin/main` if you have unpushed local commits** — a
worktree created from `origin/main` silently omits them, and the agent will
"helpfully" rebuild work you already did. Branch from your local `HEAD` instead:

```bash
# correct when local commits are not yet pushed
git worktree add ..\NovaIptv-agent -b arena/<task> HEAD

# only correct once local work is pushed
git worktree add ..\NovaIptv-agent -b arena/<task> origin/main
```

Check first: `git log --oneline origin/main..HEAD` — any line printed is work
that exists only on your machine.

If you are resuming a half-finished feature, skip the worktree entirely and keep
working in the existing tree, so the agent sees your uncommitted edits (§4).

A fresh worktree has **no** `.gradle/` and **no** `**/build/` at all — the only
reliable way to keep them out of context, given §6.

### Step 3 — Gateway key

Create a key at `cheaperinference.com/dashboard/keys`: scope **inference**,
**no expiration**, optionally restricted to the six model ids in §1.2. Then:

```powershell
# Windows (persistent user env var)
setx CHEAPER_INFERENCE_API_KEY "ci_live_..."
```

### Step 4 — Provider config

Copy the `llm-pi-ai` block from `docs/ai-setup/dsh-settings.example.yaml` into
`%USERPROFILE%\.dsh\settings.yaml`, or configure it in the UI:
**Settings → Models → Add a custom provider**

| Field | Value |
|---|---|
| Provider ID | `cheaper` — **permanent**; sessions, model defaults and credential references key off it |
| Display name | Cheaper Inference |
| Base URL | `https://api.cheaperinference.com/v1` |
| API protocol | `openai-completions` |
| Credential | your `ci_live_...` key |

Then **Model catalog → Fetch available models** and tick the ones you want.
If discovery returns nothing (common with gateways), add the ids by hand —
"they work just the same". Model changes apply on the next request; no restart.

Three hand-entered-model traps, all confirmed in `docs/user/guide/providers.md`:

1. A hand-entered model is **text-only until declared otherwise** — add
   `input: [text, image]` for `gemini-3.7-flash` or image attaches are refused
   before sending.
2. A hand-entered model declares **no reasoning levels**, so the Effort menu is
   empty; declare `reasoningEfforts` for `gpt-5.6-sol` or the endpoint's own
   default decides whether it thinks.
3. **One protocol per provider.** If you also want the Anthropic-compatible
   endpoint (`https://api.cheaperinference.com`), declare a second provider.

### Step 5 — Caps and compaction

Add the `tool-fs-search`, `tool-fs` and `compaction-basic` blocks from the
example settings file. If a key is rejected there, move it to
`$DSH_HOME/profiles/web/cordis.patch.yml` (see
`docs/ai-setup/dsh-cordis-patch.example.yml`).

### Step 6 — Plugins (optional)

```bash
dsh plugin --profile web add dsh-undo-plugin@0.1.0-rc.8
```

Requires dsh ≥ 0.1.0-rc.6. Restart `dsh web` afterwards. Known sharp edge:
profile-installed plugins may not resolve under a bare `npx` launch — install dsh
globally (Step 1) rather than running it through `npx`.

### Step 7 — Android Studio plugin

Install `33924` (DeepSeek Harness Integration) from the Marketplace, point it at
the already-running runtime from Step 1, and let it store the key in IntelliJ
Password Safe.

### Step 8 — First session, deliberately

1. Select the worktree as the workspace.
2. Set the model to `gpt-5.6-luna`.
3. Prompt: *"Read `AGENTS.md` and `STATUS.md`. Confirm the canonical commit, the
   Room schema version, and the three verification commands. Do not read any
   other document."*
4. Check the token meter. A correct first turn should be well under ~10K tokens.
   If it is 50K+, something is bulk-reading the root markdown — stop and fix
   `AGENTS.md` before doing real work.

---

## 5. Cost guardrails

- **Per-session budget:** treat >400K input tokens in one session as a signal to
  compact or start a new session on the correct tier.
- **Tier discipline:** start on the cheapest tier that could plausibly work and
  escalate. Do not start every session on Sol "to be safe" — that is the
  26× mistake.
- **New session per task class.** dsh binds the model to the session log, so
  switching task class means switching session.
- **Spend cap on the key.** Cheaper Inference supports a monthly spend limit per
  key — set one. It costs nothing until the day it saves you.
- **Watch `History`.** Every request is logged with token usage; check it weekly
  and compare against the §1.1 table. If reality diverges, the catalog moved.

---

## 6. Eliminating build-asset token bloat

The honest finding: **there is no ignore-file mechanism in dsh.**

Evidence: `packages/fs/tool-fs-search/README.md` states the tools
*"include hidden and ignored files while excluding VCS metadata"*, and the
`glob` entry repeats *"including hidden and ignored files but excluding VCS
metadata"*. The packaged ripgrep is launched with `--no-config` so a host
`RIPGREP_CONFIG_PATH` cannot inject a preprocessor. Searching the whole
`deepseek-ai/deepseek-harness` config catalog for `gitignore` / ignore patterns
returns no read-side exclusion setting. `dsh-sandbox-policy` is a **write**
fence (its `FS_SANDBOX_DENIED` is "the mode fence denied a write/edit"), not a
read filter.

So use layered defence, strongest first:

| Layer | Mechanism | Strength |
|---|---|---|
| 1 | **Clean worktree** (Step 2). `.gradle/` and `**/build/` do not exist. | Hard guarantee |
| 2 | **Search caps**: `rawOutputMaxBytes: 2000000` (default is 20 MB), `globMaxResults: 200`, `grepMaxMatches: 150`, `grepMaxLineBytes: 800` | Bounds worst case |
| 3 | **`AGENTS.md` §5 never-read list** + instructing `grep` with the `include` argument (one positive glob, comma-separated, negation rejected) | Soft but effective — it is in every prompt |
| 4 | **A `tools/pre-execute` governance plugin** returning `deny` for paths under `.gradle/` or `**/build/`. dsh exposes typed allow/ask/deny interception on every tool call, including plugin and Code Mode sub-calls. | Hard, but requires writing/maintaining a plugin |
| 5 | **`.aiexclude`** (added in this change) | **IDE-side only** — Gemini/Android Studio assistant indexing. Does not affect dsh. |
| 6 | `.gitignore` (already covers `.gradle`, `**/build/`) | Keeps the *repo* clean; **does not** affect dsh search |

Also cap the real bloat source: `AGENTS.md` §1 forbids bulk-reading the 378 KB of
root markdown, and `maxSourceBytes` (1 MiB per instruction file) means a runaway
`AGENTS.md` is silently ignored rather than injected — keep it a few KB.

---

## 7. Files added by this change

| File | Purpose |
|---|---|
| `AGENTS.md` | Auto-loaded session brief. Verified-path project map, verification commands, never-read list, session protocol, routing defaults. |
| `.aiexclude` | IDE-side AI context exclusions (scope caveat in its header). |
| `docs/ai-setup/dsh-settings.example.yaml` | Provider routing, retry, caps, compaction model routing. Field names checked against the generated config catalog. |
| `docs/ai-setup/dsh-cordis-patch.example.yml` | Composition-layer fallback for the same config, plus pinned optional plugins. |
| `docs/AI_WORKFLOW_BLUEPRINT_2026-09-11.md` | This document. |

---

## 8. What I could not verify

Stated plainly, so you do not treat it as settled:

- **Exact live prices and context windows on Cheaper Inference.** The §1.1 table
  is a snapshot of the public catalog/docs. `GET /v1/models` requires an
  authenticated wallet, so I could not enumerate the catalog. Confirm every id —
  especially `gemini-3.7-flash`'s context window and `gpt-5.6-sol`'s — in your
  dashboard before you rely on it. The context windows in the example YAML for
  Sol/Luna are placeholders.
- **Your Android Studio build's IntelliJ Platform version.** Plugin `33924`
  requires Platform 2024.3+ with JCEF and lists Android Studio as compatible,
  but I could not query the Marketplace compatibility API from this environment
  (the JetBrains endpoints were unreachable). Check
  `Help → About` for the platform build before installing.
- **Whether `tool-fs-search`, `tool-fs` and `compaction-basic` accept config
  from `settings.yaml`.** Resolved as far as it can be without a running
  session: the Settings UI ships cards only for `general`, `models`, `plugins`
  and `plugin-inventory`, and in the `web` profile those three rows are
  `disabled: true` in the host plane and re-mounted per session by
  `agent-presets`. So put provider config in `settings.yaml` (documented,
  dedicated Settings card) and treat caps/compaction overrides as optional
  tuning to confirm with `dsh --profile web --dump-config`.
- **`gpt-5.6-sol` / `gpt-5.6-luna` reasoning-effort vocabulary.** I declared
  `medium`/`high` in the example; the gateway may expect different spellings.
  `reasoningEfforts` maps a menu label to the literal `reasoning_effort` value
  sent on the wire, so adjust the right-hand side if the gateway rejects it.
- **`dsh-undo-plugin` and `dsh-mnemon` behaviour.** I read their published npm
  metadata and READMEs; I did not install or run either.

What I *did* verify by execution rather than by reading: `npm install -g
@deepseek-ai/dsh@0.1.5-rc.1` installs cleanly on Node v22.22.3; `dsh -V` prints
`0.1.5-rc.1`; `dsh --help`, `dsh web --help` and `dsh plugin --help` were read
from the installed binary; the first run created
`~/.dsh/profiles/web/{package.json,cordis.yml,cordis.patch.yml,pnpm-workspace.yaml}`
and left **no** `settings.yaml`; and `dsh --profile web --dump-default-config`
was used to confirm every plugin id referenced in these files, including
`session-persistence-jsonl` writing to `dshHomePath('sessions')` and
`agent-instructions` with `maxBytes: 65536`.

---

## 9. Resuming a half-finished feature after a harness switch

The scenario: an agent stopped mid-edit, the working tree is dirty, and some
commits are local-only. Order matters — secure the work before touching tooling.

### 9.1 Secure the work first (nothing else before this)

```bash
cd C:\Users\Raja\Documents\GitHub\NovaIptv

git status --short --branch        # what is dirty, and are you ahead of origin?
git log --oneline origin/main..HEAD   # local-only commits — the "0 0" check
git diff --stat                    # shape of the unfinished edit
git stash list                     # anything already parked
```

Then commit the work in progress rather than stashing it. A commit is diffable,
recoverable and survives a crash; a stash is easy to lose and easy to forget:

```bash
git add -A
git commit -m "wip: <feature> — checkpoint before harness switch"
```

Push the local commits so a disk failure cannot cost you the feature:

```bash
git push -u origin <your-branch>
```

### 9.2 Reconstruct what the previous agent was doing

Do not trust your memory of the chat. Derive it from the repository:

```bash
git log --stat -3                  # what the last units of work touched
git show --stat HEAD               # the checkpoint you just made
git diff HEAD~1 -- app/src/main    # the actual unfinished edit
```

Write the result — 3 to 8 lines — into `STATUS.md` under a dated heading:
the feature, the files touched, what is done, what is half-done, and the one
command that will prove it works. That file, not any transcript, is what the
next harness reads.

### 9.3 Start the new session on the existing tree

Point dsh at the **same directory** Android Studio has open, so what the agent
edits is what the IDE compiles. Do not create a worktree from `origin/main`
while uncommitted or unpushed work exists (§4, Step 2).

First prompt:

```
Read AGENTS.md and STATUS.md. My previous session stopped mid-edit on
<feature>. Run: git status --short, git log --oneline -3, and
git diff --stat. Tell me what is complete, what is half-done, and the
smallest next step. Do not edit any file yet.
```

Requiring a read-only assessment first is the cheapest possible way to find out
whether the agent actually has the context — before it writes to a tree that
already contains work you cannot easily reproduce.

### 9.4 Then verify, per §4 of AGENTS.md

```bash
./gradlew testDebugUnitTest --tests "com.nova.iptv.<area>.*" --stacktrace
./gradlew lintDebug --stacktrace
```

Do not accept "done" without the command having run and its printed counts
having been read.
