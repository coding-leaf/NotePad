# 标签、正文格式、时间 tag 与自定义背景评估改造 (PRD)

## Goal

解决实测中暴露的三大核心编辑与归档体验痛点，并固化自定义背景技术评估结论：
1. **结构化多标签（脱离正文）**：消除“标签放正文还是单独一行”的交互歧义，提供独立于正文的头部多标签胶囊管理与列表按标签展示/筛选。
2. **无符号所见即所得（WYSIWYG）富文本与列表排版**：在不向正文引入任何控制符（`**`、HTML 等）且不污染全文检索与摘要的前提下，提供标题、加粗、斜体、下划线、荧光笔高亮及无序/有序列表自动续行。
3. **清理冗余“时间 tag”按钮**：移除编辑器快捷栏中语义不明且与顶部元数据重复的 `🕒 时间` 胶囊按钮，释放格式工具栏空间。

## Background & Codebase Evidence

基于代码库实证（详见 `.trellis/tasks/11-16-note-tags-format-bg-ux/research/tags-and-time-tag.md` 与 `format-and-background.md`）：
- **技术基线**：纯 Android Platform SDK（Java，`minSdkVersion 11`、`targetSdkVersion 23`、`compileSdkVersion 23`，`app/build.gradle:5-22` 零外部依赖）。
- **标签现状**：`NotePad.java:145-190` 与 `NotePadProvider.java:66,220-259`（`DATABASE_VERSION = 5`）仅存单值分类 `COLUMN_NAME_CATEGORY`；`NoteEditor.java:273-281,417-429` 的 `btn_quick_tag`（`# 标签`）仅往正文光标处插入纯文本 `" #"`，无提取或筛选能力，且 `NotesList.java:406-417` 会将换行压平为空格导致正文标签行与摘要混排。
- **正文格式现状**：`COLUMN_NAME_NOTE`（`NotePad.java:151`）被 `NotesList.java:406-417,797-803`（摘要与 SQL `LIKE` 搜索）、`NoteCardRenderer.java:225-245`（长图）、`NoteShareHelper.java:45-66,117-129`、`BackupRestoreHelper.java:86,160,173`、`NoteStatsHelper.java:45`、`RandomWalkDialog.java:166-168`、`NotePadProvider.java:454-525` 直接按纯文本消费；`TodoHelper.java:170-179` 在每次输入重绘时会全量清除全文 `StrikethroughSpan` 与 `ForegroundColorSpan`。
- **时间 tag 现状**：`note_editor.xml:128-140` 的 `btn_quick_time`（`🕒 时间`）复用胶囊外观 `bg_category_chip.xml:1-9`，点击调用 `NoteEditor.java:431-441` 往正文插入硬编码格式时间文本，与编辑器顶部常驻 `note_meta`（`note_editor.xml:49-55`）及列表卡片 `text_time`（`noteslist_item.xml:117-122`）高度重复；`NoteEditorTest.java:385-429` 对 `R.id.btn_quick_time` 有显式断言。
- **自定义背景现状与决策**：项目已支持单篇笔记 5 种预设浅色信纸（`NotePad.java:175,202-206`、`NoteEditor.java:495-511`、`CardColorHelper.java:36-99`）；经评估（见 `format-and-background.md` 第 3 节），本次迭代维持现有 5 种预设信纸色不变，不扩展自定义背景。

## Requirements

### R1 — 数据库 Schema v6 与全链路数据契约
- 在 `NotePad.Notes` 新增契约常量 `COLUMN_NAME_TAGS = "tags"` 与 `COLUMN_NAME_STYLE_SPANS = "style_spans"`。
- `NotePadProvider` 升级 `DATABASE_VERSION = 6`：在 `onCreate()` 建表语句、`sNotesProjectionMap`、`insert()` 默认值（空串 `""`）中注册两列；在 `onUpgrade()` 中对 `oldVersion < 6` 执行非破坏性 `ALTER TABLE notes ADD COLUMN` 迁移，保留全部历史数据。
- `BackupRestoreHelper` JSON 导出包含 `tags` 与 `style_spans`，导入时对旧版无该字段的备份以 `optString(..., "")` 向后兼容恢复。

### R2 — 独立结构化多标签系统（脱离正文）
- **编辑器头部多标签栏**：在 `NoteEditor` 头部区域（分类胶囊所在元数据区旁/下方）提供独立多标签胶囊栏，支持点击 `+ 添加标签`（弹窗可输入新标签或勾选已有历史标签，自动去重、去除首尾空白与前导 `#`、拆分逗号分隔项）及点击单个标签移除；从底部/快捷栏移除原 `btn_quick_tag`（`# 标签`）按钮与 `insertTagAtCursor()`。
- **列表展示与筛选**：`NotesList` 卡片底部角标区展示笔记标签（如 `#标签1 #标签2`，超出上限显示 `+N`；若角标可交互须设置 `setFocusable(false)` 不抢占 `ListView` 行点击）；支持按指定标签精确边界匹配筛选（避免 `#工作` 误命中 `#工作计划`），且关键词搜索覆盖 `tags` 列。
- **长图与漫步联动**：`NoteCardRenderer` 分享长图与 `RandomWalkDialog` 随机漫步卡片同步展示笔记结构化标签。

### R3 — 无符号所见即所得（WYSIWYG）富文本与列表排版
- **双列解耦存储**：`COLUMN_NAME_NOTE` 始终只保存无控制符的纯文本；`COLUMN_NAME_STYLE_SPANS` 以紧凑 JSON 数组持久化字符区间样式，非法/越界区间在反序列化时安全裁剪降级、绝不崩溃。
- **行内与标题 WYSIWYG 样式**：编辑器快捷栏提供 **标题 (`H`)、加粗 (`B`)、斜体 (`I`)、下划线 (`U`)、荧光笔高亮** 按钮：
  - 选中文本时点击按钮：对该选区切换（添加或精确拆分移除）对应样式 Span；
  - 光标未选中文本时点击行内样式按钮：切换当前输入态开关（按钮呈现激活高亮态），后续新输入字符自动带上对应样式；标题按钮作用于光标所在整行。
- **列表块级自动续行**：编辑器快捷栏提供 **无序列表 (`• `)** 与 **有序列表 (`1. `)** 按钮（与现有 `☐ 待办` 前缀互斥替换而非叠加前缀）：
  - 在非空列表行末按回车自动续行（无序列表续 `• `，有序列表自动递增为 `2. `、`3. `……）；
  - 在仅有列表前缀的空行按回车自动清除前缀退出列表模式。
- **Span 隔离与下游渲染**：改造 `TodoHelper.applyTodoCompletedSpans()` 使用专属 Span 子类标记已完成待办行，严禁清除用户富文本 Span；`NoteCardRenderer` 长图导出与 `RandomWalkDialog` 完整还原 `style_spans` 富文本视觉效果。

### R4 — 移除编辑器快捷栏“时间 tag”按钮
- 从 `note_editor.xml`、`NoteEditor.java` 与 `strings.xml` 中移除 `btn_quick_time`（`🕒 时间`）按钮及 `insertTimeAtCursor()` 逻辑。
- 完整保留编辑器顶部 `note_meta`（修改时间 + 字数）与列表项底部 `text_time` 的正常修改时间元数据展示。
- 同步更新 `NoteEditorTest` 中针对编辑器快捷栏的仪器测试断言，补充 Schema v6、多标签、富文本序列化与列表续行的 JUnit 3 测试覆盖。

## Out of Scope

- **自定义背景扩展**（纸张纹理、自由调色盘、系统相册选图背景）：已完成工程可行性与风险评估，本次迭代维持现有 5 种预设信纸色不变。
- **正文内联 `#tag` 语法解析**：标签已统一收口至独立结构化 `tags` 字段与头部胶囊栏，不在正文中做 `#词` 正则解析。
- **第三方富文本库或 HTML 存储**：严格遵守零外部依赖规范，不使用 `Html.toHtml` 污染 `COLUMN_NAME_NOTE`。

## Acceptance Criteria

- [x] **AC1 (R1 - Schema v6 迁移与契约)**：从 DB v2/v4/v5 升级至 v6 时原笔记数据零丢失，`tags` 与 `style_spans` 默认回填 `""`；`NotePadProvider` 的 CRUD 与 `sNotesProjectionMap` 完整映射两列。
- [x] **AC2 (R1 - 备份恢复兼容)**：JSON 备份包含 `tags` 与 `style_spans` 并可无损恢复；导入不含这两项的旧版备份文件不会报错。
- [x] **AC3 (R2 - 编辑器多标签交互)**：`NoteEditor` 头部可添加多个标签、复用已有历史标签、移除单个标签，保存重进后完整保留；原快捷栏 `# 标签` 按钮已移除。
- [x] **AC4 (R2 - 列表标签展示与精确筛选)**：`NotesList` 卡片正确显示标签角标且不阻断列表项点击进入编辑；按标签筛选 `#工作` 仅命中含 `工作` 标签的笔记，不会误命中 `#工作计划`；搜索框输入标签词可搜出对应笔记。
- [x] **AC5 (R3 - 无符号行内与标题富文本)**：选中文本或切换输入态可正常施加/取消标题、加粗、斜体、下划线、荧光笔高亮，正文中不出现任何控制符，退出重进样式无损还原；同时 `NotesList` 摘要与纯文本分享不含任何样式标记乱码。
- [x] **AC6 (R3 - 列表自动续行与前缀互斥)**：无序列表 (`• `) 回车自动续行、有序列表 (`1. `) 回车自动递增序号、空列表项回车自动退出；在列表行与待办行之间切换时前缀干净替换不堆叠。
- [x] **AC7 (R3 - 待办 Span 互不干扰与长图还原)**：勾选/取消 `☑` 待办行不会清除同一篇笔记或同一行内的加粗/斜体/下划线/高亮等用户样式；生成分享长图与随机漫步弹窗能正确渲染富文本样式与标签。
- [x] **AC8 (R4 - 时间按钮移除)**：编辑器快捷栏不再出现 `🕒 时间` 胶囊按钮，顶部 `note_meta` 与列表 `text_time` 修改时间正常显示。
- [x] **AC9 (质量门禁)**：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 零错误通过（在线 AVD `emulator-5554` 执行 `connectedDebugAndroidTest` 53/53 全部通过）。
