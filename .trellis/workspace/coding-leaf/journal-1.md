# Journal - coding-leaf (Part 1)

> AI development session journal
> Started: 2026-11-05

---



## Session 1: Bootstrap Trellis workflow and project baseline specs
<!-- trellis-session: v=2 fp=cef7b021016f3e70 -->

**Date**: 2026-11-05
**Task**: Bootstrap Trellis workflow and project baseline specs
**Branch**: `main`

### Summary

Initialized Trellis for Pi with owner coding-leaf, pinned 3.8flash sub-agent model, researched authoritative Gradle/Android SDK 23 baseline and codebase patterns, and populated all .trellis/spec/backend/ guidelines.

### Git Commits

| Hash | Message |
|------|---------|
| `1a35452` | chore: initialize trellis workflow and project baseline specs |

### Status

[OK] **Completed**


## Session 2: Core Bugfixes, Card Layout with Timestamps, and Note Search
<!-- trellis-session: v=2 fp=67f36a1a7c670614 -->

**Date**: 2026-11-05
**Task**: Core Bugfixes, Card Layout with Timestamps, and Note Search
**Branch**: `main`

### Summary

Fixed empty note explicit save vs back discard, fixed clipboard paste column index bug, updated TitleEditor modification timestamp, upgraded NotesList to cloud-note rounded card layout with month group headers and yyyy.MM.dd HH:mm timestamps, added real-time title/content search via SearchView, verified all 14 connected Android instrumentation tests, and updated backend specs.

### Git Commits

| Hash | Message |
|------|---------|
| `2c63b9a` | feat(list): implement cloud-note card layout with timestamps, month headers, and title/content search |
| `fcba4b6` | fix(editor): preserve explicitly saved empty notes, fix paste column index, and update title modified timestamp |
| `d520b7b` | chore: record journal |

### Status

[OK] **Completed**


## Session 3: Modern UI & UX Upgrade: Material Theme, FAB, Card Right-Side Actions, Inline Title Editor & Paper Themes
<!-- trellis-session: v=2 fp=884a64e53fa20852 -->

**Date**: 2026-11-05
**Task**: Modern UI & UX Upgrade: Material Theme, FAB, Card Right-Side Actions, Inline Title Editor & Paper Themes
**Branch**: `main`

### Summary

Upgraded NotePad to Material Light theme with modern status bar, added bottom-right floating + button (FAB) and empty state view, moved Edit and Delete buttons to the right side of each note card, upgraded NoteEditor with inline title + body co-editing, live character count metadata bar, and 4 eye-care paper background themes, verified 22 instrumentation tests on emulator, and updated backend specs.

### Git Commits

| Hash | Message |
|------|---------|
| `3c81838` | docs(spec): document modern UI layouts and ListView child button focusability contract |
| `2953f86` | feat(editor): support inline title+body editing, live character count, and eye-care paper themes |
| `ca539fa` | feat(ui): upgrade to Material Light theme with modern status bar, FAB, and card right-side edit/delete actions |

### Status

[OK] **Completed**


## Session 4: UI Polish, Custom Category Filter, and Search Highlighting
<!-- trellis-session: v=2 fp=e2b0ee632ce4d2e8 -->

**Date**: 2026-11-06
**Task**: UI Polish, Custom Category Filter, and Search Highlighting
**Branch**: `main`

### Summary

Implemented Schema v3 custom category column and non-destructive migration, dynamic category creation/filtering without hardcoded presets, search keyword highlighting, context-aware empty states, and modern white vector action icons.

### Git Commits

| Hash | Message |
|------|---------|
| `95ea8e9` | feat(ui,category): add custom category filter, search highlighting, and polished action icons |

### Status

[OK] **Completed**


## Session 5: Organizer Workflow and Product Upgrade (Schema v4, Pinned Notes, Color Cards, Todo Checklist, JSON Backup)
<!-- trellis-session: v=2 fp=4d1f11230ac42c35 -->

**Date**: 2026-11-09
**Task**: Organizer Workflow and Product Upgrade (Schema v4, Pinned Notes, Color Cards, Todo Checklist, JSON Backup)
**Branch**: `main`

### Summary

Upgraded NotePad into a complete task & study/work organizer product with Schema v4 (color, is_pinned), persistent horizontal category capsule bar, pinned section grouping, per-note color cards, interactive todo checklist with progress badge, system share, and local JSON backup/restore.

### Git Commits

| Hash | Message |
|------|---------|
| `d16503b` | feat(organizer): add schema v4, pinned notes, color cards, todo checklist, and json backup |
| `a58e219` | docs(readme,spec): update product architecture README and backend specs for schema v4 |

### Status

[OK] **Completed**


## Session 6: Implement Schema v5 Lifecycle, Native Heatmap, Batch Dock & Long-Image Share
<!-- trellis-session: v=2 fp=6b16cf2244897216 -->

**Date**: 2026-11-12
**Task**: Implement Schema v5 Lifecycle, Native Heatmap, Batch Dock & Long-Image Share
**Branch**: `main`

### Summary

Completed Schema v5 lifecycle state machine, modularization (data/util/widget), native Canvas HeatmapView, Memora batch dock, flomo Random Walk, Smartisan long-image sharing via openFile, quality review fixes, and architecture documentation.

### Git Commits

| Hash | Message |
|------|---------|
| `8864f54` | feat(lifecycle): add schema v5 lifecycle spaces, canvas heatmap, batch dock, random walk, and long-image share |
| `094122f` | docs(arch,spec): add system architecture design doc and update README & backend specs for schema v5 |

### Status

[OK] **Completed**


## Session 7: Refine UI Information Architecture: Notebook Hub, Secondary Heatmap Dialog & Menu Purification
<!-- trellis-session: v=2 fp=a32ceae12b497612 -->

**Date**: 2026-11-12
**Task**: Refine UI Information Architecture: Notebook Hub, Secondary Heatmap Dialog & Menu Purification
**Branch**: `main`

### Summary

Fixed empty-state viewport scoping, replaced top 3-tab bar with ColorOS-style Notebook Hub directory & unified copywriting, moved Insights & Heatmap into secondary menu dialog, deduplicated and space-isolated menus in NotesList & NoteEditor, and verified 45/45 connected emulator tests.

### Git Commits

| Hash | Message |
|------|---------|
| `18fec2a` | refactor(ui): replace workspace tabs with notebook hub, move heatmap to menu dialog, fix empty overlay and deduplicate menus |
| `993b195` | docs(arch,spec): sync notebook hub & menu architecture in design doc, README, and backend specs |

### Status

[OK] **Completed**


## Session 8: 独立多标签、无符号WYSIWYG富文本与快捷栏优化
<!-- trellis-session: v=2 fp=4b4f1a12e25021af -->

**Date**: 2026-11-16
**Task**: 独立多标签、无符号WYSIWYG富文本与快捷栏优化
**Branch**: `main`

### Summary

完成Schema v6结构化多标签脱离正文、无符号所见即所得富文本与无序/有序列表自动续行、移除快捷栏冗余时间tag按钮及自定义背景三档评估，53/53仪器测试全绿并沉淀Spec规范

### Git Commits

| Hash | Message |
|------|---------|
| `604b295` | feat(tags,editor): add schema v6 structured multi-tags, symbol-free WYSIWYG rich text, and remove time tag |
| `3b42495` | docs(spec): document schema v6 contracts, boundary tag filter, and EditText span isolation |

### Status

[OK] **Completed**


## Session 9: 修复多格式叠加换行丢失与强制句首大写问题
<!-- trellis-session: v=2 fp=8d634444da6d9b8c -->

**Date**: 2026-11-16
**Task**: 修复多格式叠加换行丢失与强制句首大写问题
**Branch**: `main`

### Summary

修复IME批处理onSelectionChanged误清空多待输入格式与Editable.replace坍缩Span问题，支持空行标题组合，移除遗留句首自动大写，57/57仪器测试全绿

### Git Commits

| Hash | Message |
|------|---------|
| `4a41d16` | fix(editor): preserve stacked rich-text styles across newline/IME batch edits and remove forced sentence cap |

### Status

[OK] **Completed**


## Session 10: 修复编辑器快捷栏按钮常亮与行模式状态同步
<!-- trellis-session: v=2 fp=065cb3a11eb528bb -->

**Date**: 2026-11-16
**Task**: 修复编辑器快捷栏按钮常亮与行模式状态同步
**Branch**: `main`

### Summary

统一快捷栏10个按钮为bg_format_toggle+text_format_toggle，消除待办/分割/长图按钮遗留蓝底常亮样式，同步无序/有序列表与待办行真实选中高亮态，58/58仪器测试全绿

### Git Commits

| Hash | Message |
|------|---------|
| `b2b2979` | fix(editor): unify quick-bar button toggle states and remove permanent blue chip styling |

### Status

[OK] **Completed**


## Session 11: Modernize Screen Adaptation, Collapsible Category Drawer & Preset Picker
<!-- trellis-session: v=2 fp=a4d7973a645d138a -->

**Date**: 2026-11-25
**Task**: Modernize Screen Adaptation, Collapsible Category Drawer & Preset Picker
**Branch**: `main`

### Summary

Completed non-destructive pure-SDK modernization (compileSdk 37 / minSdk 23 / targetSdk 36), Edge-to-Edge WindowInsets & IME adaptation via UiInsetsHelper, adaptive icons, full-repo Chinese Javadocs, collapsible left-sliding category drawer with long-press safe deletion, and NoteEditor preset category picker.

### Git Commits

| Hash | Message |
|------|---------|
| `893cc90` | feat(ui): modernize screen adaptation, category drawer, preset picker, and Chinese docs |
| `498366c` | docs(spec): update SDK baseline, Edge-to-Edge, and category drawer guidelines |

### Status

[OK] **Completed**


## Session 12: 侧边栏分类显示、卡片美化与OPPO便签风格编辑器重构
<!-- trellis-session: v=2 fp=7d00e08319388a80 -->

**Date**: 2026-11-26
**Task**: 侧边栏分类显示、卡片美化与OPPO便签风格编辑器重构
**Branch**: `main`

### Summary

修复侧边栏默认5分类显示与删除防复活；补齐按卡片配色分组头与排序选中态；重构6色纸感卡片与可视化色卡选择器；按OPPO便签规范重构编辑器浅色顶栏（含50步撤销/重做）、光标正上方锚定[/]斜杠菜单、底部严格三态互斥二级面板及H3/注释/对齐与信纸底纹，并统一全App浅色纸墨视觉与热力图圆角。通过Lint(0错)与66/66模拟器测试。

### Git Commits

| Hash | Message |
|------|---------|
| `064307c` | feat(ui): redesign sidebar, 6-theme paper cards, and OPPO-style editor menus |

### Status

[OK] **Completed**


## Session 13: README Alignment, Emulator Screenshots, and Paper-Ink UI/Perf Polish
<!-- trellis-session: v=2 fp=56aaebeb99ef1265 -->

**Date**: 2026-11-27
**Task**: README Alignment, Emulator Screenshots, and Paper-Ink UI/Perf Polish
**Branch**: `main`

### Summary

Completed UI/UX paper-ink dialog unification, tag filter bar decoupling, cursor format sync, and C1-C5 hot-path optimizations; seeded emulator demo dataset, captured and verified 9 real screenshots in docs/screenshots/, and rewrote README.md strictly per grading rubric.

### Git Commits

| Hash | Message |
|------|---------|
| `99764a5` | feat(ui): unify paper-ink dialogs, decouple tag filter bar, sync format panel, and optimize hot paths |
| `ec1c8d7` | docs(readme): rewrite experiment README per rubric with 5-part sections and emulator screenshots |

### Status

[OK] **Completed**
