# 调研报告：Issue #1（标签 Tags）与 Issue #3（时间 tag / Time Tag）

> 调研范围：`app/src/main/java/com/example/android/notepad/`、`app/src/main/res/`、`app/src/androidTest/`、`.trellis/spec/`、`.trellis/tasks/` 及近期 git 历史。  
> 技术基线：纯 Android Platform SDK（Java），`compileSdkVersion 23` / `minSdkVersion 11` / `targetSdkVersion 23`，零第三方依赖（`app/build.gradle:5,10-11`）。

---

## 一、Issue #1 — 标签（Tags）现状盘点与方案权衡

### 1.1 当前实现与存储现状

1. **数据库与契约层无独立 `tags` 字段**  
   - `NotePad.Notes` 仅定义了 8 个业务列：`title`、`note`、`created`、`modified`、`category`、`color`、`is_pinned`、`status`（`app/src/main/java/com/example/android/notepad/NotePad.java:145-190`）。  
   - `NotePadProvider` 当前为 `DATABASE_VERSION = 5`（`NotePadProvider.java:66,220-259`），`notes` 表及 `BackupRestoreHelper`（`BackupRestoreHelper.java:53-56,86-90,160-176`）均只持久化单值字符串 `COLUMN_NAME_CATEGORY`（笔记本/分类），**不存在任何 `tags` 列或关联表**，也未使用 `SharedPreferences` 存储标签。

2. **`NoteEditor` 中的“标签”按钮只是纯文本 `#` 插入**  
   - 编辑器底部快捷工具栏 `editor_quick_bar` 中存在 `@+id/btn_quick_tag`（`app/src/main/res/layout/note_editor.xml:113-125`），文案为 `@string/quick_insert_tag`（`# 标签`，`strings.xml:210`）。  
   - 点击后调用 `insertTagAtCursor()`（`NoteEditor.java:273-281,417-429`）：仅在当前光标处向正文 `EditText`（`mText`）插入 `" #"`（若光标在文本开头或换行符 `\n` 后则插入 `"#"`）。  
   - 编辑器内 **没有** 标签选择器、自动补全、标签高亮 Span 或独立的标签编辑栏；编辑器顶部仅有一个单值分类胶囊 `@+id/btn_category_chip`（`note_editor.xml:57-70`、`NoteEditor.java:481-489,877`）。

3. **`NotesList` 与其他模块的展示/检索现状**  
   - **列表卡片摘要**：`NotesList` 的 `bindView()` 将 `COLUMN_NAME_NOTE` 中的换行符直接替换为空格截断显示在 `R.id.text_content`（`NotesList.java:406-417`），既不解析也不单独提取 `#tag`，导致正文中单独成行的 `#标签` 在列表摘要里会和正文混排成一行。  
   - **列表角标**：`noteslist_item.xml:125-166` 仅展示 `text_category_badge`（单值 `category`）、`text_status_badge` 和 `text_todo_badge`，无标签 Chip。  
   - **搜索与筛选**：`NotesList` 搜索条件为 `title LIKE ? OR note LIKE ?`（`NotesList.java:797-803`），因此正文中的 `#tag` 只能被普通关键词模糊匹配，**不支持**按标签聚合、点击标签筛选或标签列表；仅 `category` 支持胶囊栏筛选（`NotesList.java:806-814`）。  
   - **长图与随机漫步**：`NoteCardRenderer.formatBodySpannable()` 仅对 `☑` 待办行加删除线/置灰，不识别 `#tag`（`NoteCardRenderer.java:225-245`）；`RandomWalkDialog` 使用 `R.string.random_walk_tag_format`（`# %1$s`）渲染的是 `category` 字段而非正文标签（`RandomWalkDialog.java:147-155`、`strings.xml:232`）。

### 1.2 为何用户会提出“标签应该放在正文还是单独一行？”

- **直接诱因**：`insertTagAtCursor()` 直接把 `#` 插在光标所在位置（可能插在句子中间，也可能插在空行开头），且没有后续引导、高亮或结构化归档。用户在正文中输入 `#工作` 后，既感受不到它和普通正文的区别，也不知道“正确用法”是混在段落里还是另起一行。  
- **概念混淆**：界面中同时存在顶部的“分类胶囊（`+ 添加分类`）”与快捷栏的“# 标签（插入 `#` 字符）”，两者的定位边界未向用户交代清楚。

### 1.3 三种改造方案对比（Pure Android SDK API 11–23，零外部依赖）

| 维度 | 方案 A：正文中内联 `#tag` | 方案 B：正文首行/末行约定独立标签行 | 方案 C：独立 DB 列 (`tags`) + 独立标签栏/Chip |
| :--- | :--- | :--- | :--- |
| **存储与 Schema** | 无需改库（仍存 `COLUMN_NAME_NOTE`） | 无需改库（仍存 `COLUMN_NAME_NOTE`） | 需升级 DB 至 v6（`ALTER TABLE notes ADD COLUMN tags TEXT DEFAULT ''`），同步更新 `NotePad.java`、`NotePadProvider`、`BackupRestoreHelper` |
| **编辑器体验** | 在正文任意处输入 `#词`，需配合 `TextWatcher` + `ForegroundColorSpan`/`BackgroundColorSpan` 做实时高亮 | 固定在正文首行或末行写 `#tag1 #tag2`，仍依赖文本解析，用户容易误删或与正文混写 | 编辑器头部（`note_meta` / `btn_category_chip` 旁或下方）提供独立标签 Chip 栏，点击弹窗/输入添加多标签，与正文彻底解耦 |
| **列表与筛选** | 需正则扫描所有笔记 `note` 文本提取 `#tag`；`NotesList` 摘要需清洗或保留 `#tag`；SQL 筛选只能 `LIKE '%#tag%'`（易误命中 `#tag2`） | 同左，解析首/末行略快但仍脆弱（用户手动改格式即失效） | 列表卡片底部可直接渲染结构化标签 Chip；`NotesList` 可精确查询/聚合筛选（逗号或换行分隔存储 + 边界匹配） |
| **与现有 `category` 关系** | `category`（单选笔记本）与正文 `#tag`（多标签）天然正交，但无引导时易混淆 | 同左，且约定行对普通用户不够直观 | 需明确分工：`category` = 笔记本（单选归属），`tags` = 多维度标签（多选）；或在 UI 上统一收口 |
| **实现成本与风险** | 低（若只做高亮）到中（若做正则提取+筛选）；正则误判/性能开销需注意 | 低，但文本约定极易被用户破坏，不建议作为正式数据模型 | 中高（涉及 Provider v6 迁移、备份恢复、编辑器 Chip 流式布局——API 11 无 `ChipGroup`/`FlexboxLayout`，需手写简单换行容器或横向 `HorizontalScrollView`） |

**调研结论与建议**：
- 若定位为**轻量自由标记**且不改 DB：建议将 `#tag` 保留在正文内，但**必须补充**两项最小闭环——(1) 点击 `# 标签` 时若当前不在行首/空格后自动补空格或提示示例，(2) 在 `NoteEditor` 与 `NoteCardRenderer` 中对 `#[\w\u4e00-\u9fa5]+` 做轻量蓝色高亮，并在 `NotesList` 搜索框支持 `#tag` 精确点击跳转搜索。
- 若定位为**结构化多标签管理**（避免用户纠结放正文第几行）：应采用**方案 C**（`DATABASE_VERSION = 6` 新增 `COLUMN_NAME_TAGS` + 独立标签 Chip 栏，移除正文里插入孤立 `#` 的 `btn_quick_tag`）。

---

## 二、Issue #3 — 时间 tag（Time Tag）现状盘点与评估

### 2.1 定位与实际渲染逻辑

用户反馈中提到的“时间 tag”，在代码中的实际实体是编辑器快捷工具栏中的 **`@+id/btn_quick_time`**（`app/src/main/res/layout/note_editor.xml:128-140`）：
- **外观样式**：使用与 `# 标签`、`+ 添加分类` 完全相同的胶囊背景 `android:background="@drawable/bg_category_chip"`（圆角浅蓝底白边胶囊，`bg_category_chip.xml:1-9`），文本为 `@string/quick_insert_time`（`🕒 时间`，`strings.xml:211`），紧挨着 `# 标签`（`btn_quick_tag`）摆放。
- **点击行为**：绑定 `insertTimeAtCursor()`（`NoteEditor.java:282-290,431-441`），使用硬编码格式 `"yyyy.MM.dd HH:mm"` 格式化当前系统时间 `new Date()`，并将结果字符串（如 `2026.11.16 03:13`）直接插入正文 `EditText` 光标处。
- **历史来源**：该按钮在 `11-12-ui-ia-notebook-hub-and-menu-refinement` 任务中随 `editor_quick_bar` 一并引入（`.trellis/tasks/archive/2026-11/11-12-ui-ia-notebook-hub-and-menu-refinement/design.md:65`），原意是“快捷插入时间戳文本”。

### 2.2 为何在实测中显得“意义不明”

1. **视觉形态像“标签/元数据 Chip”，而非“插入时间戳动作”**：  
   `btn_quick_time` 采用 `bg_category_chip` 胶囊样式，文案仅写 `🕒 时间`，且紧邻 `# 标签`，用户很容易误以为它是某种“时间标签/提醒/时间筛选 tag”，点击后却只是往正文里塞了一串纯文本日期，既没有日历/提醒功能，也不会形成结构化时间标记。
2. **与编辑器及列表已有时间展示高度冗余**：  
   - `NoteEditor` 顶部的元数据栏 `note_meta`（`note_editor.xml:49-55`、`NoteEditor.java:468-476`）**已经常驻展示**当前笔记的修改时间 + 字数（格式 `yyyy.MM.dd HH:mm · N 字`）。  
   - `NotesList` 列表项底部 `text_time`（`noteslist_item.xml:117-122`、`NotesList.java:419-423`）和月份分组头 `text_month_header`（`NotesList.java:322-370`）也已完整展示笔记时间。
3. **缺少明确的使用场景**：普通笔记极少需要在正文中间频繁插入 `yyyy.MM.dd HH:mm` 纯文本；且其格式未复用 `R.string.date_time_format`（`NoteEditor.java:437` 硬编码了字符串）。

### 2.3 删除 vs 简化为微妙元数据文本的影响评估

| 评估维度 | 方案 1：直接移除 `btn_quick_time`（推荐） | 方案 2：保留但改名/弱化（如改为“插入时间”纯图标或移入更多菜单） |
| :--- | :--- | :--- |
| **数据库影响** | **零影响**。`insertTimeAtCursor()` 不涉及任何 DB 列；`COLUMN_NAME_CREATE_DATE` 和 `COLUMN_NAME_MODIFICATION_DATE` 完全不受影响（`NotePad.java:157,163`）。 | **零影响**。 |
| **布局与 UI 影响** | 删除 `note_editor.xml:128-140` 的 `btn_quick_time` 及 `NoteEditor.java:282-290,431-441` 与 `strings.xml:211`；`editor_quick_bar` 其余按钮（待办、标签/格式、分割线、长图）更紧凑清晰。`note_meta` 顶部时间+字数已承担时间展示职责。 | 仍占用快捷栏空间，且与 `note_meta` 语义重复，性价比低。 |
| **列表页 `text_time` 说明** | `noteslist_item.xml:117-122` 的 `text_time` 是列表卡片的修改时间元数据（`12sp` `#86909C` 灰字，非胶囊），**应保留**，无需改动。 | 同左。 |
| **测试影响** | **必须同步更新 `NoteEditorTest.testEditorQuickInsertBar()`**（`app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java:385-429`）：该测试第 394、398、420-428 行显式查找 `R.id.btn_quick_time` 并断言其非空且点击后正文长度 > 15。若删除该按钮，需移除对应断言。 | 若保留 `R.id.btn_quick_time` 仅改文案/样式，测试无需改动；若移入菜单则需改写测试。 |

---

## 三、已发现的 `.trellis/spec/` 规范文件清单

供后续 `implement.jsonl` / `check.jsonl` 编排参考：
- `.trellis/spec/backend/index.md`
- `.trellis/spec/backend/directory-structure.md`
- `.trellis/spec/backend/database-guidelines.md`
- `.trellis/spec/backend/error-handling.md`
- `.trellis/spec/backend/logging-guidelines.md`
- `.trellis/spec/backend/quality-guidelines.md`
- `.trellis/spec/guides/index.md`
- `.trellis/spec/guides/code-reuse-thinking-guide.md`
- `.trellis/spec/guides/cross-layer-thinking-guide.md`
