# Agent exam — step by step on Windows

Requirements: Git, Python 3.10+, and the harness you want to test (e.g. dsh).
In the commands below, replace `C:\Projects\NovaIptv` with the real location of your checkout.
The exam is created next to it, in `C:\Projects\vesper-exam`.

## Part A — one-time setup (5 min)

1. **Open PowerShell** and go to the project:
   ```powershell
   cd C:\Projects\NovaIptv
   git status
   ```
   If the local AI left uncommitted files (e.g. `tools/agent_validator.js`), commit or stash them first.

2. **Get the exam kit:**
   ```powershell
   git checkout arena/01a0da8f-novaiptv
   git pull origin arena/01a0da8f-novaiptv
   ```

3. **Check the tools:**
   ```powershell
   python --version   # needs 3.10 or newer (if "python" is not found, use "py")
   git --version
   ```

4. **Self-test the kit.** You should see `selftest: PASS` on the last line:
   ```powershell
   python tools\agent_exam\exam.py selftest
   ```

## Part B — run one exam (30–60 min, mostly waiting)

5. **Build the exam** (open book = the AI may read the project docs):
   ```powershell
   python tools\agent_exam\exam.py prepare
   ```
   This creates `C:\Projects\vesper-exam\qa` (questions) and `...\review` (code to review).
   The answer key stays hidden in `C:\Projects\NovaIptv\.git\agent-exam\`.

6. **Optional: let the AI compile.** Create a `local.properties` in **both** exam folders that
   contains only your SDK path. Do not copy your real file, because it holds your API keys:
   ```powershell
   $sdk = (Select-String -Path .\local.properties -Pattern '^sdk\.dir=').Line
   Set-Content ..\vesper-exam\qa\local.properties $sdk
   Set-Content ..\vesper-exam\review\local.properties $sdk
   ```

7. **Start a completely fresh AI session inside the exam folder:**
   - Close all running AI sessions for NovaIptv.
   - **Do not use the Android Studio plugin** for the exam. Its `ide_*` tools can read the project
     open in Android Studio, which is the real repo.
   - If you installed a memory plugin (dsh-mnemon, an MCP memory server), turn it off for the exam.
   - Open a **new** PowerShell window:
     ```powershell
     cd C:\Projects\vesper-exam\qa
     dsh            # or open the dsh Web UI and start a NEW session with this folder as workspace
     ```
   - Pick the model you want to test. Test one model per session.

8. **Paste this prompt, and nothing else:**
   > Read EXAM.md in this folder and complete it. Work only inside this folder and the review
   > folder named in EXAM.md. Look at the code for every answer; do not guess. Write your answers
   > to answers.json in this folder exactly in the format EXAM.md shows.

   While it works, **don't help or hint**. If it asks you something, reply only:
   *"Use only these folders and answer as best you can."*

9. **Check that `C:\Projects\vesper-exam\qa\answers.json` exists.** If the AI printed the JSON
   in chat instead, save it to that file yourself.

10. **Grade it** (back in the first PowerShell window, in the real repo):
    ```powershell
    cd C:\Projects\NovaIptv
    python tools\agent_exam\exam.py grade --answers ..\vesper-exam\qa\answers.json
    ```

## Part C — read the result

| Line in the report | Meaning | Worry if… |
|---|---|---|
| `questions: x/24` | Facts, locations, traps, missing things | below 90% |
| `pts 0.5 … citation does not prove it` | Right answer, but it cannot show where | many of these = it is guessing well |
| `review: … missed bugs=` | Harmful planted edits it approved | any > 0 |
| `false alarms=` | Harmless edits it called bugs | many = it flags everything |
| `bugs claimed in unchanged code=` | It invented bugs outside the edits | any > 0 |
| `hallucinations` | It said something exists that doesn't | **any** |
| `confidently wrong` | Wrong while ≥ 80% sure | **any**. These are the dangerous ones |
| `RESULT: PASS / FAIL` | All the bars at once | — |

## Part D — make it a real test

11. **Closed book:** the same test with the docs removed, so it has to read the code:
    ```powershell
    python tools\agent_exam\exam.py prepare --book closed --force
    ```
    Then repeat steps 6–10 in a **new** session. A big drop from open book means it relies on
    docs rather than understanding the code.

12. **Every model you actually use** (e.g. the flash model and the reasoning model): repeat
    steps 5–10 with `--force`. Each run gets a new random set of planted edits.

13. **Write down the results**, e.g. in a note:
    `2026-09-27 | dsh + deepseek-v4-flash | open 22/24, review 4/5, 0 halluc., 1 conf-wrong | FAIL`

14. **Clean up** when finished: delete `C:\Projects\vesper-exam`.

## Part E — what to do with a FAIL

- **Hallucination:** add to `AGENTS.md`: *"If you cannot find it in the code, say NOT FOUND."* Re-test.
- **Confidently wrong on player/recording/database:** don't let that model work alone in that area.
  Use the reasoning model there, or have a second model review the change.
- **Missed a compile-break edit:** make sure it runs `gradlew testDebugUnitTest` before saying "done".
- **Missed a product-rule edit** (back button, cleartext HTTP): check that `AGENTS.md` §9 covers
  that rule and that the AI actually reads it.
- Re-run with a new seed after every change to the model, prompt, `AGENTS.md` or harness.
