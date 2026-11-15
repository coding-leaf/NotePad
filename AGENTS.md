<!-- TRELLIS:START -->
# Trellis Instructions

These instructions are for AI assistants working in this project.

This project is managed by Trellis. The working knowledge you need lives under `.trellis/`:

- `.trellis/workflow.md` — development phases, when to create tasks, skill routing
- `.trellis/spec/` — package- and layer-scoped coding guidelines (read before writing code in a given layer)
- `.trellis/workspace/` — per-developer journals and session traces
- `.trellis/tasks/` — active and archived tasks (PRDs, research, jsonl context)

If a Trellis command is available on your platform (e.g. `/trellis:finish-work`, `/trellis:continue`), prefer it over manual steps. Not every platform exposes every command.

If you're using Codex or another agent-capable tool, additional project-scoped helpers may live in:
- `.agents/skills/` — reusable Trellis skills
- `.codex/agents/` — optional custom subagents

Managed by Trellis. Edits outside this block are preserved; edits inside may be overwritten by a future `trellis update`.

<!-- TRELLIS:END -->

## Trellis + Antigravity 协同规范 (Workflow & Subagents)

- **`no_task` 调查约束与一次模型确认**：非简单问答时，不在任务确认前由主会话深入翻源码或查 Bug 撑爆上下文；先一次性确认「是否建 Trellis 任务 + 手动指明子代理 `model`」（确定一次后整场会话自动复用，不自作主张默认挑模型）；
- **Phase 1 适度委派调研与文档约束**：1–2 个已知小文件可直接看，多文件排查、调用链追踪与查 Bug 优先委派研究子代理或只读 `Swarm` 落盘 `{TASK_DIR}/research/*.md`（主会话读摘要）；收敛 `prd.md`（复杂任务补齐 `design.md`、`implement.md` 与 `jsonl`）并在 `task.py start` 前确认执行方式（`Swarm` / `Subagent` / `Inline`）；
- **Phase 2 自由编排与上下文自动注入**：按任务需要灵活选用 **原生 `Swarm`**（完全遵循内置 `swarm` 技能自由决定代理数量、多角色分工、`tasks`/`n` 分片池、多 Verifier、`#channel`、`monitor`、中途动态 `add`/`fork` 及 Worker 自招 Helper）、**`Subagent`**（`trellis-implement` -> `trellis-check`）或 **`Inline`**；`.agent/hooks.json` 自动向所有子代理与 Swarm 成员注入绝对路径工件与 `jsonl` 规范，子代理严禁修改 `.trellis/**` 或擅自 `git commit`/`push`，`share` 分支验证后合并回主工作区待提交；
- **Phase 3 质量门禁与文档沉淀**：执行 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 离线全量门禁（有在线设备/AVD 时加跑 `.\gradlew.bat connectedDebugAndroidTest`；本工程无本地 JVM `test`，全部 JUnit 3 测试位于 `app/src/androidTest`），通过 `trellis-update-spec` 将新经验/踩坑沉淀回 `.trellis/spec/`，再在主会话确认 `git commit`、执行 `/trellis-finish-work` 归档任务并记录会话日志。
