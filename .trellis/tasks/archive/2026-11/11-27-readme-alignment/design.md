# Technical Design: README 章节蓝图、代码块选型与模拟器实机截图方案

## 1. 整体架构与章节排布设计

为严格对齐课程评分表并杜绝“AI 发布会腔”或“整文件贴代码”，`README.md` 采用以下 4 大章节结构：

| 章节 | 标题 | 对齐评分项 | 呈现形式 |
| :--- | :--- | :--- | :--- |
| **一** | **改造总览** | 整体架构与表结构印象分 | ① 原版 vs 改造后核心对比；② 25 个 Java 类分层职责表（根包 / `data/` / `util/` / `widget/`）；③ 布局与菜单 XML 改造清单；④ SQLite Schema v2（5 列）→ v6（11 列）完整字段对比表 + `ALTER TABLE` 无损升级说明 |
| **二** | **基础模块（10 分保底）** | 2.1 笔记列表显示时间戳（5 分）<br>2.2 笔记标题/内容搜索功能（5 分） | 每节严格执行 **“五件套”**（改动文件 → 大白话修改逻辑 → 实现效果 → 15~30 行核心代码+解释 → 实机截图） |
| **三** | **扩展模块（8 分封顶）** | 3.1 UI 美化与纯原生屏幕适配<br>3.2 笔记本分类抽屉与多标签筛选<br>3.3 所见即所得富文本、待办清单与撤销重做<br>3.4 三态生命周期、置顶、批量操作坞与多维排序<br>3.5 进阶特性速览（热力图/长图分享/随机漫步/JSON 备份） | `3.1` ~ `3.4` 四大核心模块全部按 **“五件套”** 深度写透；`3.5` 采用紧凑表格 + 实机截图展示其余 4 项工程亮点 |
| **四** | **构建与自动化测试验证** | 工程规范性 | 准确的 Gradle 离线构建、Lint 检查与 `connectedDebugAndroidTest`（4,773 行 JUnit 3 测试）命令说明 |

---

## 2. 各功能小节“五件套”与核心代码块（15~30 行）精准映射表

所有代码块均直接截取自当前工作区真实源码，控制在 **15~30 行** 以内，绝不整文件粘贴：

### 2.1 笔记列表显示时间戳
- **改动文件**：
  - `app/src/main/java/com/example/android/notepad/NotesList.java`
  - `app/src/main/res/layout/noteslist_item.xml`
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/java/com/example/android/notepad/NoteEditor.java`、`TitleEditor.java`
- **选定核心代码块（约 26 行）**：
  - 来源：`NotesList.java:499-539`（精简提取读取 `COLUMN_INDEX_MODIFICATION_DATE`、复用 `reusableDate` 与 `timeFormat` 格式化 `yyyy.MM.dd HH:mm`、以及通过 `cursor.moveToPrevious()` 对比相邻行年月动态控制 `holder.monthHeader` 显隐的核心片段）。
- **配套截图**：`docs/screenshots/01-list-timestamp-and-month.png`

### 2.2 笔记标题/内容搜索功能
- **改动文件**：
  - `app/src/main/res/menu/list_options_menu.xml`
  - `app/src/main/java/com/example/android/notepad/NotesList.java`
  - `app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java`
  - `app/src/main/res/layout/notes_list.xml`
- **选定核心代码块（2 段，各 18~24 行）**：
  1. `NotesList.java:1596-1605, 1624-1645`（约 24 行）：在 `performQuery()` 中用参数化占位符 `?` 拼接 `(title LIKE ? OR note LIKE ? OR tags LIKE ?)` 并与当前工作区、分类、标签组合查询，通过 `mAdapter.changeCursor(cursor)` 刷新列表。
  2. `SearchHighlightHelper.java:61-86`（约 24 行）：使用 `regionMatches(true, ...)` 大小写不敏感匹配命中词，懒分配 `SpannableString` 渲染 `#FFF4D9` 暖黄背景与粗体深墨字。
- **配套截图**：`docs/screenshots/02-search-highlight.png`

### 3.1 UI 美化与纯原生现代屏幕适配
- **改动文件**：
  - `app/src/main/res/values/styles.xml`、`values-v28/styles.xml`、`colors.xml`、`colors_cards.xml`、`colors_editor.xml`、`values-sw600dp/dimens.xml`
  - `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`
  - `app/src/main/java/com/example/android/notepad/util/CardColorHelper.java`、`PaperPatternHelper.java`、`PaperDialogHelper.java`、`UiInsetsHelper.java`
- **真实边界声明**：明确写出基于 `@android:style/Theme.Material.Light` 构建浅色纸墨体系、6 色纸感卡片、3 种信纸底纹（纯白/横线/`BitmapShader` 点阵）、70+ 矢量图标与 Edge-to-Edge 适配；**如实说明未引入 Material 3 / AndroidX，也未做深色模式**。
- **选定核心代码块（约 26 行）**：
  - 来源：`CardColorHelper.java:301-329`（通过 `stateToken` 缓存卡片配色与多选状态，动态构建 12dp 圆角 `GradientDrawable` 与 `RippleDrawable` 按压水波纹，滚动时原地复用避免重复创建对象）。
- **配套截图**：
  - `docs/screenshots/03-ui-paper-theme-and-pattern.png`（编辑页展开「外观」二级面板：6 套纸感色卡 + 3 种书写底纹）

### 3.2 笔记本分类抽屉与结构化多标签筛选
- **改动文件**：
  - `app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java`、`CategoryPickerDialog.java`
  - `app/src/main/java/com/example/android/notepad/util/TagHelper.java`
  - `app/src/main/java/com/example/android/notepad/NotesList.java`、`NoteEditor.java`
  - `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`
- **选定核心代码块（约 24 行）**：
  - 来源：`TagHelper.java:143-173`（`buildExactTagSelection` 与 `buildExactTagArg`：对 `%`/`_`/`\` 转义后构造 `((',' || tags || ',') LIKE ? ESCAPE '\')`，从 SQL 层面防止搜索标签 `work` 时误命中 `workspace`）。
- **配套截图**：
  - `docs/screenshots/04-notebook-drawer.png`（左侧滑出「笔记本」分类抽屉）
  - `docs/screenshots/05-tag-filter-popup.png`（顶栏分类胶囊 + 右侧 `#` 标签筛选浮层）

### 3.3 所见即所得（WYSIWYG）富文本排版、待办清单与撤销/重做
- **改动文件**：
  - `app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java`
  - `app/src/main/java/com/example/android/notepad/util/TodoHelper.java`
  - `app/src/main/java/com/example/android/notepad/util/EditorUndoManager.java`
  - `app/src/main/java/com/example/android/notepad/NoteEditor.java`、`res/layout/note_editor.xml`
- **选定核心代码块（2 段，各 20~26 行）**：
  1. `RichTextSpanHelper.java:471-498`（约 26 行）：从 `style_spans` JSON 数组反序列化样式区间，将起止下标安全钳位到 `[0, len]` 后恢复 11 种自定义富文本 Span，实现正文纯文本与样式完全解耦。
  2. `TodoHelper.java:443-465`（约 23 行）：点按行首复选框在 `☐` 与 `☑` 之间原位切换，并仅对当前行局部刷新 `TodoStrikethroughSpan` 删除线与浅灰字色。
- **配套截图**：
  - `docs/screenshots/06-editor-richtext-and-todo.png`（编辑页含多级标题/暖黄高亮/引用块/已完成与未完成待办清单 + 底部展开「格式」面板 + 顶栏撤销/重做）

### 3.4 三态生命周期（活跃/归档/回收站）、置顶分组、批量操作坞与多维排序
- **改动文件**：
  - `app/src/main/java/com/example/android/notepad/NotesList.java`、`NoteEditor.java`
  - `app/src/main/java/com/example/android/notepad/widget/BatchActionBarView.java`
  - `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`res/menu/list_options_menu.xml`
- **选定核心代码块（约 24 行）**：
  - 来源：`NotesList.java:1575-1585, 1664-1670`（工作区 `status = ?` 隔离查询与 `is_pinned DESC, ...` 置顶优先排序）+ `NotesList.java:1852-1872`（底部批量操作坞批量归档/恢复或软删除的状态流转）。
- **配套截图**：
  - `docs/screenshots/07-batch-action-and-pinned.png`（置顶分组 + 多选模式底部悬浮胶囊操作坞 `BatchActionBarView`）
  - `docs/screenshots/08-recycle-bin-workspace.png`（「最近删除」回收站工作区横幅与防误删管理）

### 3.5 进阶特性速览（热力图看板 / 离屏长图分享 / 随机漫步 / JSON 备份）
- 以结构化表格说明 4 项扩展的改动文件、核心机制（`HeatmapView` 预分配 `Paint/RectF` 零 GC 绘制 16×7 矩阵与点按日期反筛、`NoteCardRenderer` 720px `StaticLayout` 离屏渲染 + `NotePadProvider.openFile` 零 `FileProvider` 跨进程分享、`RandomWalkDialog` 历史抽卡、`BackupRestoreHelper` 按 `created + title` 幂等合并恢复）。
- **配套截图**：
  - `docs/screenshots/09-insights-heatmap.png`（112 天记录热力图与 4 维数据统计弹窗）

---

## 3. 模拟器（`emulator-5554`）实机演示数据与自动截图设计

### 3.1 演示数据集设计（贴合课程实验场景）
在模拟器中安装最新 Debug APK 后，清理旧测试残留并插入 6~8 条具有真实课程/生活感的中文演示笔记，确保一张图就能看懂对应功能：
1. **《移动软件开发期中实验清单》**：置顶（`is_pinned=1`）、分类 `学习`、标签 `Android,实验`、配色 `暖阳黄`、正文含 `H1/H2` 标题、粗体、暖黄高亮、引用块以及 `☑ 完成时间戳显示`、`☑ 完成搜索高亮`、`☐ 撰写 README 文档`（展示 `2/3` 待办徽章与富文本）。
2. **《NotePad 数据库 Schema v6 设计笔记》**：置顶（`is_pinned=1`）、分类 `学习`、标签 `SQLite,架构`、配色 `极客蓝`、修改时间为本月。
3. **《本周算法与数据结构复习计划》**：普通、分类 `学习`、标签 `算法,待办`、配色 `护眼绿`、含 `1/3` 待办事项、修改时间为本月。
4. **《周末露营采购与出行备忘》**：普通、分类 `生活`、标签 `出行,清单`、配色 `珊瑚粉`、修改时间为本月。
5. **《读书摘录：软件设计的简洁之道》**：普通、分类 `灵感`、标签 `阅读`、配色 `雾霭紫`、修改时间设为**上个月（2026 年 10 月）**，使列表自然呈现出 `十一月 2026` 与 `十月 2026` 两个月份分组头。
6. **《大二上学期课程总结（已归档）》**：`status=1`（归档空间）。
7. **《临时草稿：旧版布局测试（待清理）》**：`status=2`（最近删除回收站空间）。

### 3.2 截图采集与视觉核验流程
- 使用 `adb shell am start` / `uiautomator dump` 获取控件精确坐标 + `adb shell input tap` 触发对应界面状态；
- 使用 `adb exec-out screencap -p > docs/screenshots/<name>.png` 保存原图；
- 每生成 2~3 张截图，立即调用 `read_file` 查看图片内容，确认无黑屏、无软键盘遮挡关键面板、文字与高亮清晰可读。
