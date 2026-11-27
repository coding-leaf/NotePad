# README 撰写对齐与实机截图交付 (README Alignment and Authoring)

## Goal

基于当前工作区最新代码（Schema v6 / AGP 8.13.2 / `compileSdk 37` / 纯原生 Android Platform SDK）与课程《移动软件开发期中实验：NotePad 记事本应用》评分细则，彻底重写根目录 `README.md`，并通过当前已连接的 Android 模拟器（`emulator-5554`）自动灌入演示数据、实机截取各功能模块运行效果图存放至 `docs/screenshots/`，交付一份结构严密、去 AI 营销腔、图文并茂的高分实验文档。

## Background & Confirmed Facts

- **基线对比**：原版 AOSP NotePad 基线终点为 commit `9279eab`（6 个平铺 Java 类、SQLite Schema v2 共 5 列、单行 `TextView` 列表、无搜索、Holo 黑底主题）。当前代码库已演进至 **25 个 Java 类（根包 + `data/` + `util/` + `widget/`）+ 70+ 矢量 Drawable + Schema v6（11 列）+ 4,773 行 JUnit 3 `androidTest`**（详见 `.trellis/tasks/11-27-readme-alignment/research/codebase-modifications-audit.md`）。
- **现有 `README.md` 缺陷**：停留在旧版 Schema v5 / API 11–23 / 5 色背景 / 已删除的 `🕒 时间` 按钮 / 错误的 `./gradlew test` 命令；缺少课程强制要求的「一、改造总览 → 二、基础模块（2.1 时间戳、2.2 搜索）→ 三、扩展模块」结构，缺少每个小节的“五件套”与运行截图。
- **模拟器环境可用**：`adb devices -l` 已确认 `emulator-5554`（`sdk_gphone64_x86_64`）在线，支持直接安装最新 Debug APK、构造演示笔记并通过 `adb exec-out screencap -p` 截取高清 PNG 及用 `read_file` 逐张核验视觉精度。

## Requirements

### R1. 整体三大块结构（严格对齐课程评分表）
1. **一、改造总览**：
   - 基于原版 `NotePad` 仓库的整体改动说明：工程架构分层（6 类 → 25 类职责表）、新增与重构的界面/布局/菜单资源清单、数据库表结构与无损升级方案（Schema v2 5 列 → Schema v6 11 列完整字段表 + `ALTER TABLE` 增量迁移 + `openFile` 长图流路由）。
2. **二、基础模块（10 分保底，单列置顶）**：
   - **2.1 笔记列表显示时间戳（5 分）**：涵盖 `NotesList.java`、`noteslist_item.xml`、`strings.xml`、`NoteEditor.java`、`TitleEditor.java`；讲清 `PROJECTION` 扩展读取 `modified`、`NoteViewHolder` + 复用 `Date`/`SimpleDateFormat` 渲染 `yyyy.MM.dd HH:mm` 及按月动态分组头（`MMMM yyyy`）的数据流转。
   - **2.2 笔记标题/内容搜索功能（5 分）**：涵盖 `list_options_menu.xml`、`NotesList.java`、`SearchHighlightHelper.java`、`notes_list.xml`；讲清顶栏原生 `SearchView`、200ms 输入防抖与提交即时查询、参数化 SQL `(title LIKE ? OR note LIKE ? OR tags LIKE ?)` 多维组合查询、`SearchHighlightHelper` 大小写不敏感暖黄加粗高亮及无结果专属空态。
3. **三、扩展模块（8 分封顶，深度写透 4 项 + 1 节进阶速览）**：
   - **3.1 UI 美化与纯原生现代屏幕适配**：浅色纸墨视觉体系（`Theme.Material.Light`、`#F7F7F8` 纸面底色、70+ 矢量图标与自适应桌面图标、`PaperDialogHelper` 统一圆角弹窗）、6 套纸感卡片（左侧 4dp 强调色条 + `RippleDrawable` 状态缓存复用）与 3 种书写底纹（纯白/横线/`BitmapShader` 点阵缓存）、编辑页去 ActionBar 自定义顶栏与底部三态互斥面板、`UiInsetsHelper` 全面屏/挖孔屏/手势条/平板适配。
   - **3.2 笔记本分类抽屉与结构化多标签筛选**：数据库 `category` (v3) 与 `tags` (v6) 列、纯原生全屏跟手侧滑抽屉 `NotebookHubDialog`、顶栏分类胶囊与右侧固定 `#` 标签筛选浮层解耦（方案 A1）、`TagHelper.buildExactTagSelection()` 逗号边界精确匹配防误命中、编辑页 `CategoryPickerDialog` 分类与标签管理。
   - **3.3 所见即所得（WYSIWYG）富文本排版、待办清单与撤销/重做**：`RichTextSpanHelper` 正文纯文本与 11 种自定义 Span 存 JSON（`style_spans` 列）解耦及输入法 `SPAN_COMPOSING` 隔离、`TodoHelper` 待办复选框点击划掉/回车自动续行/列表卡片进度徽章、`EditorUndoManager` 50 步双栈与 600ms 懒捕获防抖撤销/重做。
   - **3.4 三态生命周期管理（活跃/归档/回收站）、置顶分组、批量操作坞与多维排序**：`status` 软删除移入最近删除与只读恢复保护、`is_pinned` 置顶独立分组、`BatchActionBarView` 底部胶囊悬浮多选操作坞（全选/批量归档或恢复/批量换色/批量删除）、4 维排序（按修改时间/创建时间/标题/卡片配色分组头）。
   - **3.5 进阶知识闭环特性速览 + 构建与测试说明**：以精炼表格 + 截图呈现另外 4 项已实现扩展（`NoteStatsHelper` + `HeatmapView` 纯 Canvas 16×7 零 GC 记录热力图与按日反筛、`NoteCardRenderer` + `NotePadProvider.openFile` 720px 离屏长图分享、`RandomWalkDialog` 随机漫步抽卡回顾、`BackupRestoreHelper` Schema v6 本地 JSON 备份与幂等合并恢复），并在文末附准确的 Gradle 离线构建与仪器测试命令。

### R2. 每个功能小节严格落实“五件套”公式
`2.1`、`2.2`、`3.1`、`3.2`、`3.3`、`3.4` 每个小节均必须包含且清晰区分以下 5 项要素：
1. **改了哪些文件**：精确点名具体 Java / XML 文件。
2. **修改逻辑是什么**：用平实大白话讲清「原版怎样 → 怎么改的 → 数据/交互怎么流转」。
3. **实现了什么效果**：明确添加了什么、删掉了什么、用户最终看到什么。
4. **核心代码块 + 解释**：截取 15~30 行最关键的真实代码，并用 2~3 句话说明该代码块的作用。
5. **运行页面截图**：嵌入 `docs/screenshots/` 下的实机运行截图，直观对应功能效果。

### R3. 严守 4 条避坑红线与代码事实边界
- 拒绝“几张图 + 一句话介绍”：每节均具备完整文件清单、流转逻辑、核心代码与截图说明。
- 拒绝“AI 产品发布会腔”：全文采用务实工程汇报风（平实大白话），删除旧版夸张口号与 ASCII 宣传图。
- 拒绝虚构未实现功能：**严禁提及**深色模式（Dark Mode）、Material 3 / AndroidX / Jetpack / Room / 第三方库、云端备份、语音搜索、OCR、多媒体附件、桌面微件或外部字体文件。
- 拒绝整文件堆砌代码：每个代码块严格控制在 15~30 行核心逻辑。

### R4. 模拟器实机自动截图与精度自检
- 在 `emulator-5554` 上编译安装最新 Debug 包，灌入覆盖各场景的中文演示笔记数据，实机截取 `docs/screenshots/` 下的全套功能截图。
- 每张截图生成后必须通过 `read_file` 人工核验画面内容与清晰度；若个别交互态自动触发受限，则在文档中保留规范路径并向用户列出明确的手动补拍指引。

## Out of Scope

- 不新增或修改任何 Android 业务功能代码（仅在需要为截图准备演示数据时通过 `adb` 操作模拟器运行态数据库）。
- 不重写 `docs/需求分析与系统架构设计书.md`（本次聚焦交付根目录 `README.md` 及配套 `docs/screenshots/*.png`）。

## Acceptance Criteria

- [ ] `README.md` 严格按照「一、改造总览 → 二、基础模块（2.1 时间戳、2.2 搜索）→ 三、扩展模块（3.1 UI 美化、3.2 分类与标签、3.3 富文本/待办/撤销、3.4 生命周期/置顶/批量/排序、3.5 进阶特性速览）→ 四、构建与测试验证」排布。
- [ ] `2.1`、`2.2`、`3.1`、`3.2`、`3.3`、`3.4` 六个核心小节 100% 具备“五件套”（具体文件、大白话流转逻辑、实现效果、15~30 行真实核心代码 + 2~3 句解释、运行截图引用）。
- [ ] 全文所有类名、文件路径、数据库列名（Schema v6 共 11 列）、代码片段、构建命令与当前工作区代码 100% 一致，零虚构特性、零旧版残留（无 `API 11-23`、无 `Schema v5`、无 `🕒 时间` 按钮、无 `./gradlew test`）。
- [ ] `docs/screenshots/` 下所有被 `README.md` 引用的 `.png` 截图文件真实存在，且经 `read_file` 视觉核验清晰展示对应功能（如时间戳与月份头、搜索暖黄高亮、6 色卡片与外观底纹面板、侧滑分类抽屉与 `#` 标签筛选、富文本格式面板与待办删除线、置顶与底部批量操作坞等）。
