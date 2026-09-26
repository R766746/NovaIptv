# Best Practices for Agentic Code Auditing & Accuracy (2025/2026 Standards)

When utilizing autonomous AI agents (like DeepSeek Harness, Claude Code, or Devin) to audit and fix complex Android applications, agents frequently fall victim to three critical failure modes:
1. **Context Window Blindness:** They analyze a class (like `PlayerViewModel`) but miss the broader lifecycle host (`MainActivity`), leading to bad architectural advice.
2. **Generic SDK Bias:** They hallucinate "best practices" (e.g., "Use HTTPS", "Use `filesDir`") that contradict specific business requirements (e.g., Legacy IPTV APIs, USB Backup exports).
3. **Subagent Cascade Failures:** When fanning out subagents concurrently, token limits or API timeouts cause silent agent deaths. The orchestrator agent then hallucinates results rather than reporting the failure.

To permanently avoid the failures we experienced, the following best practices must be implemented in your agent workflow.

---

## 1. Grounding via Test-Driven Agent Verification (TDAV)
**The Practice:** Never allow an agent to declare a structural fix `verified` without empirical CI proof. 
*   **Implementation:** Before an agent proposes closing a P0/P1 issue, it must write a regression test (or rely on existing ones) and execute a verification plugin. 
*   **The Tool:** We have implemented `tools/agent_validator.js verify-build`. The agent can invoke `node tools/agent_validator.js verify-build` locally to actually execute the Gradle test matrix on the modified code. If `testDebugUnitTest` fails, the agent must auto-rollback and try a new approach.

## 2. Mandatory Structural/AST Graphing (No Blind Greps)
**The Practice:** Flat text chunking (`read` operations) causes agents to miss class relationships. Agents must map the call stack.
*   **Implementation:** Instead of blindly reading `.kt` files, the agent should query the Abstract Syntax Tree (AST) or structural references. 
*   **The Tool:** We have implemented `tools/agent_validator.js find-refs "releaseMain"`. This allows the agent to definitively see that `MainActivity.kt` calls `releaseMain()`, completely neutralizing the hallucination that the decoder is leaked by the ViewModel.

## 3. Strict Orchestrator "Map-Reduce" with Error Boundaries
**The Practice:** When fanning out multi-agent workflows, the aggregator must have strict null-handling.
*   **Implementation:** If launching `n` subagents, the script must explicitly `catch` Agent aborts and throw an `INCOMPLETE_AUDIT` error. 
*   *Example Workflow Pattern:*
    ```javascript
    const result = await agent("Audit Security...");
    if (!result || result.crashed) {
      throw new Error("Security audit failed. Do NOT hallucinate a summary. Stop execution.");
    }
    ```
    This guarantees that if the CI server or API rate limits disrupt an agent, the main agent halts and asks for human intervention rather than inventing bugs like "Missing Migration Tests".

## 4. The "ADR" (Architecture Decision Records) Context Injection
**The Practice:** Agents prioritize generic Google/Android SDK best practices over local product decisions. 
*   **Implementation:** Append a section to your `AGENTS.md` (or an `ADR.md`) that explicitly lists intentional deviations from standard SDK rules. The harness injects `AGENTS.md` into the system prompt automatically.
*   *Add these rules to `AGENTS.md`:*
    > **Architectural Constants (Do Not Flag as Bugs):**
    > *   **M3U/Stalker Security:** Do NOT enforce HTTPS. Legacy IPTV portals rely heavily on HTTP. Do not flag cleartext.
    > *   **Backup Destination:** `BackupManager` intentionally exports to USB/Downloads outside `filesDir`. Do not flag this as Path Traversal.
    > *   **Player Lifecycle:** `MainActivity` intentionally retains `PlayerManager` across config changes to support PiP. `ViewModel` clear does NOT release decoders.

## 5. Chunked Read Policies (Token Density Management)
**The Practice:** Reading a 1,800-line `SettingsScreen.kt` file diffuses the agent's attention completely. By line 1,200, the LLM starts skipping logic paths (the "lost in the middle" phenomenon).
*   **Implementation:** Enforce that agents use `grep` with context flags or AST tools to isolate the exact 150-line block controlling the feature. Never prompt an agent to *"Read these 4 files fully and find bugs"*. Prompt it to *"Extract all BackupManager methods and analyze for atomicity."*

## Action Summary
By merging your existing `AGENTS.md` verification gates with the new `agent_validator.js` local script, the agent is forced to act like a real engineer: checking the call hierarchy, consulting the architecture decisions, writing the fix, and strictly waiting for the compiler/test-runner output before claiming victory.