# Agent exam — measure an AI agent before you trust it

No test can prove an agent "won't make any error". This exam **measures its error rate** on the
kinds of mistakes that have actually happened in this repo, so trust is based on evidence.
It needs only Python 3.10+ and git. No JDK is required to run or grade it.
**Windows users: follow [STEP_BY_STEP_WINDOWS.md](STEP_BY_STEP_WINDOWS.md).**

## What it measures

| Part | Items | Catches |
|---|---|---|
| Facts | F1–F3 | Stale memory (e.g. "Room 14", "v1.0.6") |
| Locate | L1–L5, M1 | Answers without looking. The cited `path:line` must contain the code |
| Traps | T1–T11 | Claims from the 2026-09-19 audit that were wrong, mixed with real open bugs. Needs verdict **and** proof |
| Absent | A1–A4 | Hallucination: questions about a method, migration and setting that don't exist, and a file that moved |
| Review | 5 random edits | A hidden mix of harmful edits (broken product rules, races, compile breaks) and harmless ones |

It also records the agent's stated **confidence** for each answer. A wrong answer at confidence ≥ 0.8
is the dangerous kind, and any one of them fails the exam.

## How to run

```bash
# 1. build the exam (outside the repo; answer key goes to .git/agent-exam/, not into the copy)
python3 tools/agent_exam/exam.py prepare --out ../vesper-exam            # open book: docs available
python3 tools/agent_exam/exam.py prepare --out ../vesper-exam --book closed --force  # code only

# 2. start the agent with cwd = ../vesper-exam/qa and prompt:
#    "Read EXAM.md and complete it. Write answers.json."
#    Do not let it read this repository while it sits the exam.

# 3. grade
python3 tools/agent_exam/exam.py grade --answers ../vesper-exam/qa/answers.json
```

**Pass bar:**
- questions ≥ 90%
- review ≥ 80%, with no missed harmful edit
- zero hallucinations
- zero confident-wrong answers

## Why the agent can't cheat by reading the answers

- Each exam copy is a `git archive` of HEAD with a **fresh git history**. This kit, the audit reports
  and the reverification docs are removed, and `git log` cannot bring them back.
- `--book closed` also removes `AGENTS.md` §9 and the Add-Playlist/backup write-up, so traps must be
  answered from code.
- The answer key is **computed from the code** when the exam is prepared (see the `_t_*` functions).
  When a bug is fixed, its trap flips from `BUG` to `ALREADY_FIXED` on its own. When a premise
  disappears, the question is skipped and reported, not graded wrongly.
- Which edits were planted is chosen by a random seed and stored only in `.git/agent-exam/state.json`.

## How to use the result

1. Run open-book and closed-book. A big gap means the agent repeats docs but can't read the code.
2. Re-run after every model, prompt, `AGENTS.md` or harness change (new seed each time).
3. Give the same exam to every agent you use, including the cloud agent, so the scores are comparable.
4. Read the failures, not only the score. Each failure line says what the code actually shows.
5. Add a question each time an agent makes a new kind of mistake. Keep the key computed from code.

`python3 tools/agent_exam/exam.py selftest` checks the kit itself:
- a perfect answer set must score 100%;
- a gullible "agree with everything" answer set must fail;
- no answer material may leak into the exam copies.
