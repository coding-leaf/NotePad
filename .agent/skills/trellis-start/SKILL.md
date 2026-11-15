---
name: trellis-start
description: "Manual fallback to inspect Trellis session context ONLY when explicitly requested by the user (e.g. /start or /trellis-start) or when <trellis-session-context> hook output is missing. Do NOT auto-load on normal turns in Antigravity — .agent/hooks.json already injects session state and <workflow-state>."
---

# Start Session (Antigravity)

> [!IMPORTANT]
> **Step 0 — Hook Fast-Exit Guard:** In Antigravity, `.agent/hooks.json` (`session-start` and `pre-invocation`) automatically injects `<trellis-session-context>` and `<workflow-state>`. If both are already present in this conversation AND the user did **not** explicitly invoke `/start` or `/trellis-start` to reload status, **STOP immediately** and follow `<workflow-state>` directly (do NOT dump `.trellis/workflow.md`).

---

## Step 1: Current state (Manual / Fallback Reload)

Identity, git status, current task, active tasks, journal location:

```powershell
python -X utf8 ./.trellis/scripts/get_context.py
```

If this output includes a line beginning `Trellis update available:`, copy the full line verbatim when summarizing session context. Do not shorten operational command hints.

## Step 2: Workflow overview

Compact Phase Index, request triage rules, and planning artifact contract:

```powershell
python -X utf8 ./.trellis/scripts/get_context.py --mode phase --platform antigravity
```

Full guide lives in `.trellis/workflow.md` (fetch only single steps on demand).

## Step 3: Guideline indexes

Discover packages + spec layers:

```powershell
python -X utf8 ./.trellis/scripts/get_context.py --mode packages
```

> [!CAUTION]
> Read `.trellis/spec/<package>/<layer>/index.md` ONLY after entering Phase 1 planning (`trellis-brainstorm` / `trellis-research`) or coding — **never** during `no_task` triage.

## Step 4: Route & Enforce Mandatory User-Specified Model Rule

From Step 1 or `<workflow-state>`, route by current task state:

- **No active task (`Status: no_task`)**:
  - **Simple conversation / trivial task**: ask ONLY whether this turn should create a Trellis task (if user says no, handle directly without Trellis).
  - **Non-trivial bug / feature / audit / refactor**: keep triage lightweight and ask in **ONE combined prompt**:
    1. Consent to create a Trellis task (`task.py create`), AND
    2. **User-specified child-agent `model`** — tier aliases (`inherit` / `flash_lite` / `flash` / `pro`) work for both `Subagent` (`trellis-research` / `trellis-implement` / `trellis-check`) and `Swarm`, whereas exact model IDs (e.g. `gemini-4-hydrogen-high`) route child execution via `swarm`. Once specified once, reuse that `model` across all child agents, dynamic Swarm scaling, and worker helpers without re-asking.
- **Active task status `planning`**: stay in Phase 1 (`trellis-brainstorm`). Fetch single-step detail on demand via:
  ```powershell
  python -X utf8 ./.trellis/scripts/get_context.py --mode phase --step 1.X --platform antigravity
  ```
- **Active task status `in_progress`**: Phase 2 step `2.1`. Fetch step detail:
  ```powershell
  python -X utf8 ./.trellis/scripts/get_context.py --mode phase --step 2.1 --platform antigravity
  ```

> [!CAUTION]
> **Hard Redline — One-Time User-Specified Model:** Every child agent (`trellis-research`, `trellis-implement`, `trellis-check`, and `swarm` workers/helpers) **MUST** use a `model` explicitly specified by the user. If the user has not specified `model` yet in this session, **ask once first** — never omit `Model`/`model` to silently inherit, never guess a default, and never override via env/hooks. Once specified once by the user, reuse it freely across any number of subagents, initial Swarm workers, mid-flight `add`/`fork` scaling, and worker-spawned helpers without re-asking (`monitor`/`narrator` follow the native `swarm` skill; omit `model` on `swarm{action:"add"}` only when the user explicitly chose `inherit`, and always pass `Model` explicitly on `invoke_subagent`).

---

## Skill & Agent Routing (Antigravity Quick Reference)

| User intent / Phase | Tool / Skill / Agent |
|---|---|
| New feature / unclear requirements | `trellis-brainstorm` |
| Broad research / cross-layer or history audit | One or more parallel `invoke_subagent(TypeName="trellis-research", Model=<user-tier>)` or read-only `swarm` researchers (using user-specified `model`) |
| Multi-agent / parallel / adversarial / exact-model Phase 2 | Native `swarm` skill (full flexible multi-agent choreography: any worker/verifier/channel/monitor topology, dynamic `add`/`fork`, worker helpers — Trellis auto-injects specs via `.agent/hooks.json`) |
| Single-track Phase 2 execution (tier model) | `Subagent`: `trellis-implement` -> `trellis-check` via `invoke_subagent` with explicit user-specified `Model` (`.agent/hooks.json` auto-injects specs) |
| Small / straightforward Inline Phase 2 | `trellis-before-dev` -> edit -> `trellis-check` skill |
| Stuck / fixed same bug multiple times | `trellis-break-loop` |
| Learned something worth capturing | `trellis-update-spec` |
| Wrap up after Phase 3.4 commits | `/trellis-finish-work` |
