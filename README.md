# 记事本 NotePad —— 移动软件开发期中实验

基于课程提供的 AOSP `NotePad` 示例（`ContentProvider + SQLite`，基线提交 `9279eab`）深度重构与扩展的记事本应用。在坚持 **100% 纯原生 Android Platform SDK（零 AndroidX、零 AppCompat、零 Material 3、零第三方库依赖）** 的工程约束下，**完成了全部 2 项基本要求**，并在此基础上实现了 **8 项扩展功能**（实验要求至少 2 项）。

> - **基本要求**：笔记列表时间戳显示（含按月动态分组头）、笔记标题/内容/标签搜索（含 200ms 防抖与暖黄高亮） —— **2 / 2 完成**
> - **扩展功能**：UI 纸墨美化与 3 种书写底纹、笔记本分类抽屉与多标签筛选、WYSIWYG 富文本与待办清单、三态生命周期（活跃/归档/回收站）与底部批量操作坞、置顶与 4 维排序、16×7 记录热力图看板、720px 离屏长图零依赖分享、随机漫步回顾与 JSON 备份恢复 —— **8 项完成**
> - **运行截图**：`docs/screenshots/` 下共 **15 张**实机运行截图，本文按「改造总览 → 基础模块 → 扩展模块」分区图文展示

| 项目 | 内容 |
| :--- | :--- |
| **开发语言** | Java（全量 UTF-8 简体中文 Javadoc 与行内注释） |
| **构建环境** | Android Gradle Plugin 8.13.2 / Gradle 8.13 / JDK 21 |
| **编译与目标版本** | `compileSdk 37`，`minSdk 23`（Android 6.0），`targetSdk 36`（Android 16） |
| **外部依赖** | **零外部依赖**（纯 Android Platform SDK 原生控件、`Canvas` 自绘与系统 `org.json`） |
| **数据库架构** | SQLite `note_pad.db`，由原版 Schema v2（5 列）经 `ALTER TABLE` 无损迁移至 **Schema v6（11 列）** |
| **测试环境与套件** | Android 16（API 36）Pixel 8 模拟器 + **4,773 行** JUnit 3 `androidTest` 仪器自动化测试 |
| **架构设计文档** | [`docs/需求分析与系统架构设计书.md`](docs/需求分析与系统架构设计书.md) |

---

## 目录

- [一、改造总览](#一改造总览)
  - [1.1 实验要求完成情况对照表](#11-实验要求完成情况对照表)
  - [1.2 原版 NotePad 源码分析、痛点与改造对照](#12-原版-notepad-源码分析痛点与改造对照)
  - [1.3 代码模块与分层架构总览（6 个类 → 25 个类）](#13-代码模块与分层架构总览6-个类--25-个类)
  - [1.4 界面布局与资源文件改造清单](#14-界面布局与资源文件改造清单)
  - [1.5 数据库表结构与平滑升级方案（Schema v2 → v6）](#15-数据库表结构与平滑升级方案schema-v2--v6)
- [二、基础模块（10 分保底，单列置顶）](#二基础模块10-分保底单列置顶)
  - [2.1 笔记列表显示时间戳（5 分）](#21-笔记列表显示时间戳5-分)
  - [2.2 笔记标题/内容搜索功能（5 分）](#22-笔记标题内容搜索功能5-分)
- [三、扩展模块（8 分封顶）](#三扩展模块8-分封顶)
  - [3.1 UI 美化与纯原生现代屏幕适配](#31-ui-美化与纯原生现代屏幕适配)
  - [3.2 笔记本分类抽屉与结构化多标签筛选](#32-笔记本分类抽屉与结构化多标签筛选)
  - [3.3 所见即所得（WYSIWYG）富文本排版、待办清单与撤销/重做](#33-所见即所得wysiwyg富文本排版待办清单与撤销重做)
  - [3.4 三态生命周期（活跃/归档/回收站）、置顶分组、批量操作坞与多维排序](#34-三态生命周期活跃归档回收站置顶分组批量操作坞与多维排序)
  - [3.5 进阶扩展功能（数据统计热力图 / 离屏长图分享 / 随机漫步 / JSON 备份恢复）](#35-进阶扩展功能数据统计热力图--离屏长图分享--随机漫步--json-备份恢复)
- [四、运行方法与自动化测试记录](#四运行方法与自动化测试记录)
- [五、说明与诚实边界](#五说明与诚实边界)
- [六、参考资料](#六参考资料)

---

## 一、改造总览

### 1.1 实验要求完成情况对照表

#### 1.1.1 基本要求（每个人必须完成）

| # | 实验要求 | 完成情况 | 主要实现位置 | 对应截图 |
| :---: | :--- | :---: | :--- | :--- |
| 1 | `NotesList` 界面中笔记条目增加时间戳显示 | ✅ 已完成 | `NotesList.java`（`PROJECTION` 扩展、`NoteViewHolder` 绑定 `text_time` 与月份分组头 `text_month_header`）、`noteslist_item.xml` | [01 列表时间戳与月份分组](docs/screenshots/01-list-timestamp-and-month.png) |
| 2 | 添加笔记查询功能（根据标题或内容查询） | ✅ 已完成 | `list_options_menu.xml`（`SearchView`）、`NotesList#performQuery`（200ms 防抖 + 参数化检索）、`util/SearchHighlightHelper` | [02 搜索命中高亮](docs/screenshots/02-search-highlight.png)、[10 搜索无结果空状态](docs/screenshots/10-search-empty-state.png) |

#### 1.1.2 附加扩展功能（要求至少 2 项，实际完成 8 项）

| # | 扩展功能 | 对应实验指导书建议 | 核心实现亮点 | 对应截图 |
| :---: | :--- | :--- | :--- | :--- |
| 1 | **UI 美化与信纸底纹** | UI 美化（主题设定、更改背景、优化编辑器） | 浅色纸墨主题、6 套纸感卡片（左侧 4dp 强调色条 + `RippleDrawable` 原地复用）、3 种书写底纹（无纹/横线/`BitmapShader` 点阵）、三态编辑面板、全面屏适配 | [01 6色卡片列表](docs/screenshots/01-list-timestamp-and-month.png)、[03 外观与底纹面板](docs/screenshots/03-ui-paper-theme-and-pattern.png) |
| 2 | **笔记本分类与多标签** | 笔记分类 | 纯原生左侧跟手滑出分类抽屉 `NotebookHubDialog`、顶栏分类胶囊与右侧 `#` 标签浮层解耦、`TagHelper` 逗号边界精确 SQL 防误命中 | [04 侧滑分类抽屉](docs/screenshots/04-notebook-drawer.png)、[05 标签筛选浮层](docs/screenshots/05-tag-filter-popup.png)、[11 编辑页选分类](docs/screenshots/11-editor-category-picker.png) |
| 3 | **WYSIWYG 富文本与撤销** | 优化编辑器 | 正文纯文本与 11 种自定义 Span 存 JSON（`style_spans` 列）解耦、隔离输入法 `SPAN_COMPOSING`、光标实时同步面板、50 步防抖撤销/重做 | [06 富文本与格式面板](docs/screenshots/06-editor-richtext-and-todo.png) |
| 4 | **图文混排待办清单** | 添加待办功能 | `TodoHelper` 支持行首点按 `☐`/`☑` 原位切换并局部渲染删除线、回车自动续行与空行退出、列表卡片自动统计 `☑ 2/3` 进度徽章 | [06 编辑页待办清单](docs/screenshots/06-editor-richtext-and-todo.png)、[01 列表待办进度徽章](docs/screenshots/01-list-timestamp-and-month.png) |
| 5 | **三态空间、回收站与批量操作** | 功能扩展（防误删恢复 / 批量管理） | `status` 区分活跃/已归档/最近删除（软删除防误删、回收站只读恢复）、长按呼出底部悬浮胶囊操作坞 `BatchActionBarView`（批量归档/换色/删除） | [07 底部批量操作坞](docs/screenshots/07-batch-action-and-pinned.png)、[08 最近删除回收站](docs/screenshots/08-recycle-bin-workspace.png) |
| 6 | **一键置顶与 4 维排序** | 笔记排序 | 卡片右侧焦点安全图钉一键置顶并独立成组；支持按修改时间、创建时间、中文标题（`Collator`）、按卡片配色分组 4 种排序 | [07 置顶分组](docs/screenshots/07-batch-action-and-pinned.png)、[12 按卡片配色分组排序](docs/screenshots/12-sort-by-color-grouping.png) |
| 7 | **数据统计与 16×7 记录热力图** | 统计洞察与按日检索 | `NoteStatsHelper` 统计 4 维指标，`HeatmapView` 纯 Canvas 零 GC 绘制 112 天翡翠绿热力矩阵，支持点击任意日期格反筛当天笔记 | [09 数据统计与热力图](docs/screenshots/09-insights-heatmap.png) |
| 8 | **离屏长图分享、随机漫步与 JSON 备份** | 导出笔记、备份和恢复 | `NoteCardRenderer` 720px 离屏长图 + `NotePadProvider#openFile` 零 `FileProvider` 跨进程分享、`RandomWalkDialog` 抽卡回顾、`BackupRestoreHelper` 幂等合并备份 | [13 随机漫步](docs/screenshots/13-random-walk-review.png)、[14 长图分享](docs/screenshots/14-share-and-long-image.png)、[15 备份恢复](docs/screenshots/15-backup-and-restore.png) |

---

### 1.2 原版 NotePad 源码分析、痛点与改造对照

#### 1.2.1 原版 NotePad 核心结构分析

| 原版文件 | 原版职责 | 原版关键实现与局限 |
| :--- | :--- | :--- |
| `NotePad.java` | 数据契约类 | 定义 `AUTHORITY`（`com.google.provider.NotePad`）、`content://` URI、MIME 类型与 5 个基础列名，`DEFAULT_SORT_ORDER = "modified DESC"` |
| `NotePadProvider.java` | 数据提供者 | `UriMatcher` 路由 `notes` 与 `notes/#`，`SQLiteOpenHelper` 建库（版本 2），`onUpgrade()` 直接 `DROP TABLE` 删表重建 |
| `NotesList.java` | 笔记列表页 | 继承 `ListActivity`，`PROJECTION` 仅查询 `_id` 和 `title`，`SimpleCursorAdapter` 仅将 `title` 绑定到单行 `android.R.id.text1` |
| `NoteEditor.java` | 笔记编辑页 | 处理 `ACTION_EDIT` / `ACTION_INSERT`，内部类 `LinedEditText` 在 `onDraw` 中画满行横线，`onPause` 自动保存，改标题需跳 `TitleEditor` |

#### 1.2.2 原版存在的 6 大痛点与本项目改造对照

| 原版痛点 | 原版实现 | 本项目改造方案 | 改造收益 |
| :--- | :--- | :--- | :--- |
| **1. 列表信息极度匮乏** | 单行 `TextView` 只显示标题，不查也不显示 `modified` 时间戳 | 扩展 10 列投影 + `NoteViewHolder` 纸感卡片，展示标题、2 行摘要、时间戳、月份/配色分组头、分类、待办进度、`#标签` 与置顶图钉 | 一眼看清笔记新旧、分类归属、内容摘要与待办完成度 |
| **2. 无任何搜索能力** | 无搜索菜单与过滤逻辑 | 顶栏原生 `SearchView` + 200ms 输入防抖 + `(title LIKE ? OR note LIKE ? OR tags LIKE ?)` 参数化查询 + 暖黄高亮 | 毫秒级跨标题、正文、标签检索，命中词醒目定位 |
| **3. 升级数据库即丢数据** | `onUpgrade()` 直接执行 `DROP TABLE IF EXISTS notes` | 改为按 `oldVersion < 3 / 4 / 5 / 6` 逐级执行 `ALTER TABLE notes ADD COLUMN ...` | 从 v2~v5 任意版本升级至 v6 均 100% 保留用户历史数据 |
| **4. 物理删除无法找回** | 点击删除直接执行 SQLite `DELETE` | 新增 `status` 列实现活跃（`0`）/ 归档（`1`）/ 最近删除（`2`）三态空间，回收站内默认只读保护 | 防止手滑误删，支持单条恢复、批量恢复与一键清空 |
| **5. 编辑器单一且无格式** | 仅支持纯文本，改标题需跳弹窗，无撤销栈 | 内联标题+正文同屏编辑，新增 11 种 WYSIWYG 富文本 Span（存 `style_spans` JSON）、待办清单与 50 步防抖撤销/重做 | 正文保持干净纯文本的同时支持丰富排版与任务推进 |
| **6. 陈旧黑底与全面屏遮挡** | Android 2.3/4.0 黑底 Holo 风格，在 Android 15/16 上与状态栏重叠 | `@android:style/Theme.Material.Light` 浅色纸墨体系 + 6 套色卡 + 3 种底纹 + `UiInsetsHelper` Edge-to-Edge 安全区避让 | 视觉清爽护眼，完美适配挖孔屏、手势导航条与平板大屏 |

#### 1.2.3 保留并延续的原版经典设计
- **延续 `ContentProvider + SQLiteOpenHelper` 数据共享架构**：所有新字段、多维过滤与 `openFile()` 长图流均在 `NotePadProvider` 与 `NotePad` 契约类上原生演进，未引入 Room 等外部 ORM 框架；
- **延续 `ListActivity + SimpleCursorAdapter` 游标绑定机制**：在保留原生组件骨架的同时，通过静态 `NoteViewHolder` 与 `CardColorHelper` 状态令牌缓存将列表滑动性能提升至现代水准；
- **延续“离开编辑器自动保存”与 Intent Filter 跨组件调用契约**：完整兼容原有的 `ACTION_EDIT`、`ACTION_INSERT`、`ACTION_PASTE` 以及全部 JUnit 3 仪器测试套件。

---

### 1.3 代码模块与分层架构总览（6 个类 → 25 个类）

```text
app/src/main/java/com/example/android/notepad/
├── NotePad.java                        # [扩展] 数据契约：Schema v6 11 列常量、3 态状态机、6 套色卡常量、share_image URI
├── NotePadProvider.java                # [扩展] 数据提供者：SQLite v2→v6 无损迁移、11 列投影、openFile() 只读长图流
├── NotesList.java                      # [重构] 主列表 Activity：时间戳与分组头、200ms 防抖搜索、分类/标签/日期筛选、批量管理、4 维排序
├── NoteEditor.java                     # [重构] 编辑器 Activity：内联标题+正文、自定义顶栏、底部三态面板、富文本/待办/底纹/撤销重做/只读回收站
├── TitleEditor.java                    # [维护] 兼容保留标题编辑弹窗，补充修改时间戳同步与现代浅色主题
├── NotesLiveFolder.java                # [维护] 兼容保留动态文件夹组件
│
├── data/                               # [新增包] 数据统计与备份序列化层（2 个类）
│   ├── NoteStatsHelper.java            # 112 天（16×7）日历热力图分桶、连续记录天数（Streak）、总字数与待办完成率计算
│   └── BackupRestoreHelper.java        # Schema v6 全量 JSON 本地备份导出、按 created+title 联合键幂等合并恢复（兼容 v4/v5）
│
├── util/                               # [新增包] 渲染、富文本与交互工具层（11 个类）
│   ├── CardColorHelper.java            # 6 套纸感卡片配色、左侧 4dp 强调色条、RippleDrawable 状态令牌原地复用、3×2 色卡选择弹窗
│   ├── PaperPatternHelper.java         # 3 种书写底纹（纯净无纹/极细横线/柔和点阵）偏好持久化
│   ├── PaperDialogHelper.java          # 全局 AlertDialog 纸墨化圆角白底、响应式宽度与主操作/危险操作语义化按钮着色
│   ├── RichTextSpanHelper.java         # 11 种 WYSIWYG 富文本自定义 Span 渲染、style_spans JSON 序列化/反序列化、输入法 Span 隔离
│   ├── TodoHelper.java                 # 待办清单（☐/☑）行首点按切换、局部删除线渲染、待办与有序/无序列表回车自动续行、进度统计
│   ├── EditorUndoManager.java          # 50 步双栈撤销/重做管理器（打字 600ms 懒捕获防抖合并 + 格式操作立即入栈）
│   ├── SearchHighlightHelper.java      # 搜索命中词大小写不敏感匹配与暖黄底色（#FFF4D9）+ 深墨粗体高亮
│   ├── TagHelper.java                  # 结构化多标签 CSV 解析、去重归一化、SQLite 精确逗号边界查询子句与通配符转义
│   ├── NoteCardRenderer.java           # 基于 Bitmap + Canvas + StaticLayout 的 720px 离屏信纸长图渲染（含 8000px 截断与 OOM 降级）
│   ├── NoteShareHelper.java            # 多渠道分享调度（分享长图 / 分享纯文本 / 复制到剪贴板）
│   └── UiInsetsHelper.java             # Android 全面屏 Edge-to-Edge、刘海/挖孔安全区、底部手势条与软键盘（IME）高度动态避让
│
└── widget/                             # [新增包] 纯原生自定义 View 与弹窗组件层（6 个类）
    ├── NotebookHubDialog.java          # 纯原生全屏透明 Dialog + ValueAnimator + VelocityTracker 左侧跟手滑出分类抽屉
    ├── CategoryPickerDialog.java       # 编辑页纸墨风分类选择弹窗（未分类 + 5 个预设分类 + 自定义新建）
    ├── BatchActionBarView.java         # 列表底部悬浮胶囊多选操作坞（全选/反选、批量归档或恢复、批量换色、批量删除）
    ├── HeatmapView.java                # 纯 Canvas 绘制 16 周 × 7 天翡翠绿记录热力图（onDraw 零内存分配、支持坐标反算点击选日）
    ├── InsightsHeatmapDialog.java      # 数据统计与热力图看板弹窗（4 维核心指标 + 点击日期一键反筛当天笔记）
    └── RandomWalkDialog.java           # 历史笔记随机抽卡回顾弹窗（还原色卡与富文本、显示“N 天前”、支持换一篇与立即编辑）
```

---

### 1.4 界面布局与资源文件改造清单

- **布局文件（`app/src/main/res/layout/`）**：
  - **新增 `notes_list.xml`**：为 `NotesList` 构建完整页面骨架，包含顶部导航栏（左侧分类抽屉按钮 + 中间横向分类胶囊 + 右侧固定 `#` 标签筛选按钮 / 工作区状态横幅）、热力图单日筛选提示条、6 场景动态空状态视图（`@android:id/empty`）、右下角新建悬浮按钮（FAB）与底部 `BatchActionBarView`。
  - **重构 `noteslist_item.xml`**：由原版单个 `TextView` 升级为结构化纸感卡片，包含顶部动态分组头（`text_month_header`）、左侧 4dp 强调色条（`view_card_accent_stripe`）、多选勾选框、标题、2 行正文摘要、底部元信息行（修改时间戳 `text_time` + 分类徽章 + 状态徽章 + 待办进度徽章）、`#标签` 徽章行与右侧 48dp 非抢焦点置顶图钉（`btn_pin`）。
  - **重构 `note_editor.xml`**：由原版单一输入框升级为自定义纯墨顶栏（返回、居中撤销/重做、分享/完成、更多、回收站恢复/彻底删除）、无框元信息行（修改时间与实时字数 + 分类胶囊 + 置顶图钉）、横向多标签管理栏、内联标题与正文编辑区、以及底部三态互斥操作区（空闲悬浮胶囊 Dock / 贴键盘一级快捷条 / 独占式二级面板：格式、外观、插入）。
- **菜单与视觉资源（`app/src/main/res/menu/`、`drawable/`、`values/`）**：
  - 重构 `list_options_menu.xml`（接入原生 `SearchView` 搜索框、数据统计热力图、随机漫步、批量管理、4 维排序子菜单、本地 JSON 备份与恢复）、`list_context_menu.xml` 与 `editor_options_menu.xml`。
  - 新增 **70+ 个纯原生 Vector Drawable / Shape XML** 矢量图标与圆角背景，新增 `mipmap-anydpi-v26` 自适应桌面图标，新增 `values-v28/styles.xml`（刘海屏 `shortEdges`）与 `values-sw600dp/dimens.xml`（平板大屏弹窗宽度适配）。

---

### 1.5 数据库表结构与平滑升级方案（Schema v2 → v6）

在 `NotePad.java` 与 `NotePadProvider.java` 中，数据库版本从原版 `2` 升级至 **`6`**，数据表 `notes` 由原版 5 列扩展为 **11 列**：

| 列名 (Column) | SQLite 类型 | 默认值 | 引入版本 | 字段说明 |
| :--- | :--- | :--- | :--- | :--- |
| `_id` | `INTEGER PRIMARY KEY` | 自增 | 原版 v2 | 笔记唯一主键 |
| `title` | `TEXT` | `<Untitled>` | 原版 v2 | 笔记标题 |
| `note` | `TEXT` | `""` | 原版 v2 | 笔记纯文本正文（含 `☐ `/`☑ ` 待办前缀，不掺杂 HTML 标签） |
| `created` | `INTEGER` | 当前毫秒时间戳 | 原版 v2 | 创建时间（`System.currentTimeMillis()`） |
| `modified` | `INTEGER` | 当前毫秒时间戳 | 原版 v2 | 最后修改时间（`System.currentTimeMillis()`） |
| `category` | `TEXT` | `''` | **改造 v3** | 所属笔记本分类名称（空串表示“未分类”） |
| `color` | `INTEGER` | `-1` (`0xFFFFFFFF`) | **改造 v4** | 6 套纸感信纸/卡片 ARGB 整型色值 |
| `is_pinned` | `INTEGER` | `0` | **改造 v4** | 置顶标记：`1` = 已置顶，`0` = 普通笔记 |
| `status` | `INTEGER` | `0` | **改造 v5** | 生命周期状态：`0` = 活跃，`1` = 已归档，`2` = 最近删除（回收站） |
| `tags` | `TEXT` | `''` | **改造 v6** | 结构化多标签，以英文逗号分隔存储（如 `"Android,实验"`） |
| `style_spans` | `TEXT` | `''` | **改造 v6** | WYSIWYG 富文本样式区间 JSON 数组（如 `[{"s":0,"e":6,"t":"H1"}]`） |

---

## 二、基础模块（10 分保底，单列置顶）

### 2.1 笔记列表显示时间戳（5 分）

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/NotesList.java`
- `app/src/main/res/layout/noteslist_item.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/java/com/example/android/notepad/NoteEditor.java`
- `app/src/main/java/com/example/android/notepad/TitleEditor.java`

#### 2. 修改逻辑是什么
- **原来怎样**：原版数据库中虽然存了 `modified`（`COLUMN_NAME_MODIFICATION_DATE`）毫秒时间戳列，但 `NotesList.PROJECTION` 只查询了 `_id` 和 `title` 两列，`noteslist_item.xml` 也只有一个单行 `TextView`，因此列表页完全不查也不显示时间；同时 `TitleEditor` 修改标题时漏掉了对 `modified` 字段的更新。
- **怎么改的**：
  1. 在 `NotesList.PROJECTION` 中加入 `COLUMN_NAME_MODIFICATION_DATE`（静态索引 `COLUMN_INDEX_MODIFICATION_DATE = 3`），并在 `NoteEditor.updateNote()` 与 `TitleEditor` 保存时统一写入 `System.currentTimeMillis()`。
  2. 在 `noteslist_item.xml` 卡片底部元信息行新增 `@+id/text_time`，在卡片顶部新增分组标题 `@+id/text_month_header`。
  3. 在 `NotesList` 初始化列表适配器时，预创建 `SimpleDateFormat("yyyy.MM.dd HH:mm")`、`SimpleDateFormat("MMMM yyyy")` 以及复用的 `Date` 实例（避免列表滑动时在 `bindView` 内频繁 `new Date()` 产生内存抖动）。
  4. 在 `bindView()` 中通过 `NoteViewHolder` 读取 `cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE)`，格式化后填入 `holder.time`；同时在按修改时间排序时，利用 `cursor.moveToPrevious()` 对比当前笔记与上一条笔记的年月字符串（并在 `finally` 块中恢复游标位置），自动决定是否显示月份分组头。
- **数据流转**：编辑器保存写入 `System.currentTimeMillis()` 到 SQLite `modified` 列 → `NotePadProvider.query()` 返回含 `modified` 列的 `Cursor` → `NotesList` 的 `SimpleCursorAdapter.bindView()` 读取长整型毫秒值 → `reusableDate.setTime(modified)` → `timeFormat.format()` 渲染卡片时间戳，并联动 `monthFormat.format()` 渲染月份分组头。

#### 3. 实现了什么效果
- **添加了什么**：每张笔记卡片左下角直观显示精确到分钟的最后修改时间（格式如 `2026.11.27 07:45`）；按修改时间排序时列表自动按月份（如 `November 2026`、`October 2026`）插入分组标题头；进入编辑页后顶部元信息栏同步展示修改时间与实时字数（如 `2026.11.27 06:20 · 151 字`）。
- **删掉了什么**：废弃了原版只显示一行孤立标题、无法分辨笔记新旧的简陋列表项样式。

#### 4. 核心代码块 + 解释
以下代码截取自 `NotesList.java`（第 `500-539` 行与 `637-641` 行核心逻辑）：

```java
// 1. 读取修改时间戳并复用 Date 实例计算所属月份与精确时间（NotesList.java）
long modified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
reusableDate.setTime(modified);
String currentMonth = monthFormat.format(reusableDate);
holder.time.setText(timeFormat.format(reusableDate));

// 2. 按修改时间排序时，对比上一条笔记的年月，动态控制月份分组头显隐
if (position == 0) {
    showHeader = true;
    headerText = currentMonth;
} else {
    try {
        if (cursor.moveToPrevious()) {
            boolean prevPinned = !cursor.isNull(COLUMN_INDEX_IS_PINNED)
                    && cursor.getInt(COLUMN_INDEX_IS_PINNED) != 0
                    && mCurrentWorkspace == WORKSPACE_ACTIVE;
            long prevModified = cursor.getLong(COLUMN_INDEX_MODIFICATION_DATE);
            reusablePrevDate.setTime(prevModified);
            String prevMonth = monthFormat.format(reusablePrevDate);
            if (prevPinned || !currentMonth.equals(prevMonth)) {
                showHeader = true;
                headerText = currentMonth;
            }
        }
    } finally {
        cursor.moveToPosition(position); // 严格恢复 Cursor 游标位置
    }
}
```

> **代码解释**：上半部分从 `Cursor` 读取 `modified` 毫秒值，通过预分配的 `reusableDate` 与 `timeFormat` 将时间戳格式化为 `yyyy.MM.dd HH:mm` 绑定到卡片底部；下半部分通过 `cursor.moveToPrevious()` 检查前一条笔记是否处于置顶区或属于不同月份，一旦跨月则展示月份分组标题，并通过 `try...finally` 确保 `Cursor` 游标位置绝对安全。

#### 5. 运行页面截图

<p align="center">
  <img src="docs/screenshots/01-list-timestamp-and-month.png" width="310" alt="笔记列表显示时间戳与月份分组头" />
</p>

---

### 2.2 笔记标题/内容搜索功能（5 分）

#### 1. 改了哪些文件
- `app/src/main/res/menu/list_options_menu.xml`
- `app/src/main/java/com/example/android/notepad/NotesList.java`
- `app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java`
- `app/src/main/res/layout/notes_list.xml`
- `app/src/main/res/values/strings.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版 `NotesList` 没有任何搜索框或过滤逻辑，笔记多了以后只能靠肉眼全列表滚动查找。
- **怎么改的**：
  1. **顶栏集成原生 `SearchView`**：在 `list_options_menu.xml` 中新增 `menu_search` 菜单项，指定 `android:actionViewClass="android.widget.SearchView"` 与 `showAsAction="ifRoom|collapseActionView"`，使其成为顶栏唯一常驻图标；在 `NotesList.onCreateOptionsMenu()` 中为其设置浅色圆角底板（`#ECEEF2`）与深墨色文字/图标。
  2. **200ms 防抖实时搜索 + 提交即时响应**：监听 `OnQueryTextListener`，输入变化（`onQueryTextChange`）时调用 `scheduleDebouncedQuery()`，若输入被清空则立即还原全量列表，若非空则通过 `Handler.postDelayed(..., 200L)` 延迟 200ms 执行查询，避免连续打字频繁查库卡顿；按下键盘搜索键（`onQueryTextSubmit`）则取消延迟并立即执行 `performQuery()`。
  3. **多字段参数化 SQL 组合检索**：在 `performQuery(queryText)` 中使用 `?` 占位符构造 `(title LIKE ? OR note LIKE ? OR tags LIKE ?)`，同时检索**标题、正文和标签**，并与当前工作区状态（活跃/归档/回收站）、当前选中的笔记本分类和标签筛选通过 `AND` 动态拼接，调用 `getContentResolver().query()` 获取新 `Cursor` 后交由 `mAdapter.changeCursor(cursor)` 刷新界面。
  4. **关键词暖黄高亮与专属空状态**：列表项绑定时调用 `SearchHighlightHelper.highlight()`，利用 `String.regionMatches(true, ...)` 对命中词进行大小写不敏感匹配，施加 `#FFF4D9` 暖黄背景与深墨粗体；当无匹配结果时，`updateEmptyState()` 自动将 `@android:id/empty` 切换为“未找到匹配的笔记”提示。

#### 3. 实现了什么效果
- **添加了什么**：顶栏一键展开的纸墨风搜索框；输入关键词即刻跨标题、正文、标签联合检索；列表卡片中所有命中的关键词片段自动呈现暖黄底色+加粗高亮；无结果时显示清晰空状态插画与提示文案；点击清空或返回键无损恢复原列表。
- **删掉了什么**：无需跳转到额外的独立搜索 Activity，把原本占用顶栏空间的“新建笔记”按钮移至右下角悬浮按钮（FAB），让顶栏专注服务于检索。

#### 4. 核心代码块 + 解释
以下代码分别截取自 `NotesList.java`（第 `1596-1647` 行核心检索逻辑）与 `SearchHighlightHelper.java`（第 `68-87` 行高亮逻辑）：

```java
// 1. 参数化构造标题/正文/标签联合检索条件并与分类筛选组合（NotesList.java）
if (queryText != null && queryText.trim().length() > 0) {
    selectionParts.add("(" + NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
            + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ? OR "
            + NotePad.Notes.COLUMN_NAME_TAGS + " LIKE ?)");
    String pattern = "%" + queryText.trim() + "%";
    selectionArgsList.add(pattern);
    selectionArgsList.add(pattern);
    selectionArgsList.add(pattern);
}
// ... 与当前工作区 status、分类 category、标签 tags 条件通过 AND 拼接 ...
Cursor cursor = getContentResolver().query(
        uri, PROJECTION, selection, selectionArgs, buildEffectiveSortOrder());
if (mAdapter != null) {
    mAdapter.changeCursor(cursor);
}
```

```java
// 2. 大小写不敏感关键词匹配与懒分配 SpannableString 暖黄加粗高亮（SearchHighlightHelper.java）
SpannableString spannable = null;
for (int i = 0; i <= textLen - queryLen; ) {
    if (text.regionMatches(true, i, trimmedQuery, 0, queryLen)) {
        if (spannable == null) {
            spannable = new SpannableString(text);
        }
        int end = i + queryLen;
        spannable.setSpan(new BackgroundColorSpan(HIGHLIGHT_BG_COLOR),
                i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannable.setSpan(new ForegroundColorSpan(HIGHLIGHT_FG_COLOR),
                i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannable.setSpan(new StyleSpan(Typeface.BOLD),
                i, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        i += queryLen;
    } else {
        i++;
    }
}
return (spannable != null) ? spannable : text;
```

> **代码解释**：第一段代码在 `performQuery()` 中通过参数化 `?` 占位符（防止 SQL 注入）同时对 `title`、`note`、`tags` 三列执行模糊匹配，并通过 `changeCursor()` 驱动列表即时刷新；第二段代码使用 `regionMatches(true, ...)` 实现大小写不敏感查找，仅在真正命中关键词时才按需分配 `SpannableString`，为命中区间叠加暖黄底色（`#FFF4D9`）、深墨字色与粗体样式。

#### 5. 运行页面截图

| 按标题与正文联合搜索（命中词暖黄加粗高亮） | 搜索无匹配结果（专属空状态提示） |
| :---: | :---: |
| <img src="docs/screenshots/02-search-highlight.png" width="290" alt="笔记标题与正文搜索及关键词暖黄高亮" /> | <img src="docs/screenshots/10-search-empty-state.png" width="290" alt="搜索无匹配结果专属空状态" /> |

---

## 三、扩展模块（8 分封顶）

### 3.1 UI 美化与纯原生现代屏幕适配

#### 1. 改了哪些文件
- 主题与资源：`app/src/main/res/values/styles.xml`、`values-v28/styles.xml`、`colors.xml`、`colors_cards.xml`、`colors_editor.xml`、`dimens.xml`、`values-sw600dp/dimens.xml`
- 布局文件：`app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`
- 渲染与适配工具类：`app/src/main/java/com/example/android/notepad/util/CardColorHelper.java`、`PaperPatternHelper.java`、`PaperDialogHelper.java`、`UiInsetsHelper.java`、`NoteEditor.java`（内部类 `LinedEditText`）

#### 2. 修改逻辑是什么
- **原来怎样**：原版采用 Android 早期黑底 Holo 主题与高饱和蓝色调，列表只是密密麻麻的单行文字，编辑器只有固定粗黄线背景，图标是低分辨率旧位图，且在现代 Android 15/16（`targetSdk 36`）全面屏手机上内容会与状态栏、挖孔区及底部手势条重叠。
- **怎么改的**：
  1. **浅色纸墨视觉体系**：在 `styles.xml` 中以 `@android:style/Theme.Material.Light` 为基座，全局统一为柔和纸面灰底（`#F7F7F8`）、纯白卡片（`#FFFFFF`）、1dp 细描边（`#ECEEF2`）、深墨主文字（`#1A1A1A`）与暖黄选中态（`#FFF4D9`）；重绘 70+ 个矢量 Vector Drawable 图标，并通过 `PaperDialogHelper` 将所有系统 `AlertDialog` 统一为 12dp 圆角白底卡片与语义化按钮配色。
  2. **6 套纸感色卡与原地复用优化**：`CardColorHelper` 内置**纯净白、暖阳黄、护眼绿、极客蓝、珊瑚粉、雾霭紫** 6 套低饱和护眼主题（每套包含底色、边框色、左侧 4dp 强调色条及徽章配色），结合 `RippleDrawable` 水波纹与 12dp 圆角轮廓；通过 `View.setTag()` 缓存 `stateToken`，滑动列表时原地修改底层 `GradientDrawable` 色值而不重复创建对象。
  3. **3 种信纸书写底纹**：升级 `NoteEditor.LinedEditText` 与 `PaperPatternHelper`，支持**纯净无纹、极细横线、柔和点阵** 3 种底纹实时切换并持久化；其中点阵底纹通过预渲染单格 `BitmapShader`（`TileMode.REPEAT`）平铺绘制，消除每帧循环调用数百次 `drawCircle()` 造成的掉帧。
  4. **沉浸式编辑器与现代屏幕适配**：编辑器去掉系统 ActionBar，改用自定义顶栏与底部三态互斥面板（空闲悬浮胶囊 Dock / 贴键盘快捷条 / 18dp 顶圆角二级面板）；`UiInsetsHelper` 统一处理状态栏、刘海屏（`shortEdges`）、底部导航手势条与软键盘（IME）动态高度避让，并提供 `values-sw600dp` 平板宽度适配。（*注：本工程坚持纯原生 SDK 实现，未引入 Material 3 / AndroidX，也未配置 `values-night` 深色模式，全应用保持统一的浅色纸墨体验*）。

#### 3. 实现了什么效果
- **添加了什么**：温润护眼的浅色纸墨主界面、带左侧 4dp 强调色条的 6 色圆角卡片、右下角新建 FAB、编辑页底部「外观」面板（6 种信纸颜色 + 3 种书写底纹即时预览切换）、统一的圆角纸墨弹窗以及全面屏/挖孔屏无遮挡适配。
- **删掉了什么**：彻底移除了原版黑底 Holo 样式、模糊位图图标、编辑页笨重的传统 ActionBar 以及代码中原有的 27 处装饰性 Emoji 噪点。

#### 4. 核心代码块 + 解释
以下代码截取自 `CardColorHelper.java`（第 `301-329` 行：6 色纸感卡片渲染与状态缓存复用）：

```java
public static void applyCardColor(View cardContainer, int color, boolean isSelected) {
    if (cardContainer == null) {
        return;
    }
    CardTheme theme = getTheme(color);
    long stateToken = (((long) theme.colorValue) << 1) | (isSelected ? 1L : 0L);
    Object existingTag = cardContainer.getTag(R.id.card_container);
    Drawable existingBg = cardContainer.getBackground();
    if (existingTag instanceof Long
            && ((Long) existingTag).longValue() == stateToken
            && existingBg instanceof RippleDrawable) {
        return; // 配色与选中态未变化，直接命中缓存跳过重绘
    }

    Context context = cardContainer.getContext();
    int strokeColor = isSelected ? COLOR_SELECTED_STROKE : theme.strokeColor;
    int strokeWidth = Math.max(isSelected ? 2 : 1,
            UiInsetsHelper.dpToPx(context, isSelected ? 2f : 1f));
    int rippleColor = isSelected
            ? COLOR_SELECTED_RIPPLE
            : buildLowAlphaRippleColor(theme.accentColor);
```

> **代码解释**：`applyCardColor()` 将当前笔记的纸张色值与多选选中态编码为一个 64 位 `stateToken` 缓存在卡片视图的 `Tag` 中。当 `ListView` 快速滚动复用视图时，若状态令牌未变则直接返回；若状态改变则动态切换 1dp 常规细描边或 2dp 深墨选中边框，并原地复用已有的 `RippleDrawable` 与 `GradientDrawable`。

#### 5. 运行页面截图

| 6 色纸感卡片主列表 | 编辑页「外观」面板（6 色信纸 + 3 种底纹） |
| :---: | :---: |
| <img src="docs/screenshots/01-list-timestamp-and-month.png" width="290" alt="6色纸感卡片主列表" /> | <img src="docs/screenshots/03-ui-paper-theme-and-pattern.png" width="290" alt="编辑页6色信纸与3种书写底纹面板" /> |

---

### 3.2 笔记本分类抽屉与结构化多标签筛选

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java`
- `app/src/main/java/com/example/android/notepad/widget/CategoryPickerDialog.java`
- `app/src/main/java/com/example/android/notepad/util/TagHelper.java`
- `app/src/main/java/com/example/android/notepad/NotesList.java`、`NoteEditor.java`
- `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`、`note_editor.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版所有笔记全部混在同一个平面列表里，既不能按课程/生活分笔记本归类，也不能给笔记打标签交叉检索。
- **怎么改的**：
  1. **表结构双维扩展**：数据库在 v3 新增 `category` 列（单归属笔记本分类），在 v6 新增 `tags` 列（以英文逗号分隔存储多个标签，如 `"Android,实验"`）。
  2. **手写纯原生左侧滑出分类抽屉（`NotebookHubDialog`）**：在不使用 AndroidX `DrawerLayout` 的前提下，基于全屏透明 `Dialog` + `ValueAnimator` + `VelocityTracker` 实现支持手指跟手左滑收起与预测性返回的侧边抽屉，分组展示「全部笔记」、「我的分类」（含工作/生活/学习/灵感/待办预设及自定义新建、长按删除）、「未分类 / 已归档 / 最近删除」及各自实时笔记篇数。
  3. **顶栏“分类胶囊 + 右侧 `#` 标签浮层”解耦设计**：主界面顶栏左侧固定抽屉按钮，中间为横向滚动的分类胶囊栏，右侧固定 `#` 标签筛选按钮（点击弹出 `PopupWindow`，仅展示当前分类下实际存在的标签，选中后变为 `#标签 ×` 高亮胶囊）。
  4. **SQL 逗号边界精确匹配**：在 `TagHelper.buildExactTagSelection()` 中构造 `((',' || tags || ',') LIKE ? ESCAPE '\')` 并对 `%`、`_`、`\` 进行转义，从根源上杜绝筛选标签 `work` 时误把包含 `workspace` 的笔记查出来。

#### 3. 实现了什么效果
- **添加了什么**：左侧跟手滑出的「笔记分类」抽屉（实时统计各分类篇数、支持新建与长按删除分类）；顶栏分类胶囊一键切换与右侧 `#` 标签下拉筛选浮层；编辑页顶部一键切换所属分类（`CategoryPickerDialog`）与增删 `#标签`；列表卡片底部直观展示分类徽章与可点击触发筛选的 `#标签` 胶囊。
- **删掉了什么**：解决了笔记增多后全部堆砌在单一列表、无法按学科或主题分门别类整理的问题。

#### 4. 核心代码块 + 解释
以下代码截取自 `TagHelper.java`（第 `151-178` 行：精确逗号边界 SQL 构造与通配符转义）：

```java
public static String buildExactTagSelection() {
    return "((',' || " + NotePad.Notes.COLUMN_NAME_TAGS + " || ',') LIKE ? ESCAPE '\\')";
}

public static String buildExactTagSelectionArg(String tag) {
    String normalized = normalizeSingleToken(tag);
    if (normalized.length() == 0) {
        return "%,,%";
    }
    // 对 LIKE 特殊通配字符做转义，避免标签自身包含 % 或 _ 时破坏精确匹配语义
    StringBuilder escaped = new StringBuilder(normalized.length());
    for (int i = 0; i < normalized.length(); i++) {
        char c = normalized.charAt(i);
        if (c == '\\' || c == '%' || c == '_') {
            escaped.append('\\');
        }
        escaped.append(c);
    }
    return "%," + escaped.toString() + ",%";
}
```

> **代码解释**：由于多标签以英文逗号拼接存储在 `tags` 列（如 `"Android,实验"`），若直接用 `tags LIKE '%实验%'` 会误命中 `"实验报告"`。上述代码在 SQL 表达式两侧动态包裹逗号 `',' || tags || ','` 并配合转义后的 `"%,实验,%"` 参数进行匹配，保证只命中完整的独立标签词元。

#### 5. 运行页面截图

| 左侧滑出「笔记分类」抽屉 | 顶栏分类胶囊与 `#` 标签筛选浮层 | 编辑页「选择分类」纸墨弹窗 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/04-notebook-drawer.png" width="230" alt="左侧滑出笔记分类抽屉" /> | <img src="docs/screenshots/05-tag-filter-popup.png" width="230" alt="顶栏分类胶囊与右侧标签筛选浮层" /> | <img src="docs/screenshots/11-editor-category-picker.png" width="230" alt="编辑页选择分类弹窗" /> |

---

### 3.3 所见即所得（WYSIWYG）富文本排版、待办清单与撤销/重做

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java`
- `app/src/main/java/com/example/android/notepad/util/TodoHelper.java`
- `app/src/main/java/com/example/android/notepad/util/EditorUndoManager.java`
- `app/src/main/java/com/example/android/notepad/NoteEditor.java`、`NotesList.java`
- `app/src/main/res/layout/note_editor.xml`、`noteslist_item.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版 `NoteEditor` 只是一个裸 `EditText`，不支持任何文字格式（如标题、加粗、高亮、引用）、不支持待办复选框、也没有分步撤销与重做功能。
- **怎么改的**：
  1. **正文纯文本与 `style_spans` JSON 解耦持久化**：`RichTextSpanHelper` 实现了 **11 种自定义专属 Span**（行内：粗体 `B`、斜体 `I`、下划线 `U`、删除线 `S`、暖黄高亮 `HL`；段落：标题 `H1`、副标题 `H2`、小标题 `H3`、引用左竖线 `QT`、居中 `AC`、右对齐 `AR`）。保存时 `note` 列依然只存干净纯文本（不写 HTML 标签或 Markdown 符号，避免污染 SQL 搜索与列表摘要），而将样式区间合并后序列化为 `[{"s":0,"e":6,"t":"H1"},...]` 存入 Schema v6 的 `style_spans` 列；同时读写 Span 时严格跳过输入法组合态 `SPAN_COMPOSING`，防止中文拼音输入被打断。
  2. **格式面板与光标双向同步**：重写 `LinedEditText.onSelectionChanged()`，光标移动时实时同步底部「格式」面板中各按钮的暖黄激活态；展开格式面板时自动临时设置 `setShowSoftInputOnFocus(false)`，允许用户直接点选正文任意段落调整格式而不被软键盘顶起打断。
  3. **图文混排待办清单与自动续行**：`TodoHelper` 支持在正文中任意插入 `☐ ` / `☑ ` 待办行、无序列表（`• `）与有序列表（`1. `）。点按行首复选框即可原位切换完成状态并仅对该行局部渲染 `TodoStrikethroughSpan` 删除线与浅灰文字；在待办/列表行末尾按回车自动续接下一项，在空前缀行按回车自动清除前缀退出列表模式；主列表卡片自动统计并展示 `☑ 2/3` 进度徽章。
  4. **50 步懒捕获防抖撤销/重做**：`EditorUndoManager` 维护容量为 50 步的 Undo/Redo 双栈，连续打字通过 600ms 防抖合并并在定时器到期时才懒捕获 Span 快照，点击格式或待办按钮则调用 `commitImmediate()` 立即入栈。

#### 3. 实现了什么效果
- **添加了什么**：底部「格式」二级面板（支持大标题/副标题/小标题/正文/引用块、加粗/斜体/删除线/暖黄高亮/下划线/清除格式、无序/有序列表、左/中/右对齐、待办开关）；正文中点按复选框即刻划掉待办、回车智能续行；列表卡片显示待办完成进度徽章；顶栏居中提供实时激活/置灰的撤销与重做按钮。
- **删掉了什么**：告别了只能记纯文本流水账的局限，同时避免了 Markdown 符号外露或 HTML 存储破坏搜索的问题。

#### 4. 核心代码块 + 解释
以下代码分别截取自 `RichTextSpanHelper.java`（第 `471-497` 行：从 JSON 还原富文本 Span）与 `TodoHelper.java`（第 `453-464` 行：行首点按切换待办状态）：

```java
// 1. 从 style_spans JSON 反序列化并安全钳位还原 11 种富文本 Span（RichTextSpanHelper.java）
JSONArray array = new JSONArray(json);
for (int i = 0; i < array.length(); i++) {
    JSONObject obj = array.optJSONObject(i);
    if (obj == null) continue;
    int start = Math.max(0, Math.min(obj.optInt("s", -1), len));
    int end = Math.max(0, Math.min(obj.optInt("e", -1), len));
    String type = obj.optString("t", "");
    if (start >= end) continue;
    Object span = createSpanForType(type);
    if (span == null) continue;
    int flags = isBlockSpanType(type)
            ? Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            : Spanned.SPAN_EXCLUSIVE_INCLUSIVE;
    text.setSpan(span, start, end, flags);
}
```

```java
// 2. 识别正文行首复选框点按并原位切换 ☐ / ☑ 待办状态（TodoHelper.java）
Editable editable = editText.getText();
String text = editable.toString();
int lineStart = text.lastIndexOf('\n', Math.max(0, selStart - 1)) + 1;
int offsetInLine = selStart - lineStart;
if (offsetInLine >= 0 && offsetInLine <= 2 && lineStart < text.length()) {
    char firstChar = text.charAt(lineStart);
    if (firstChar == '\u2610' || firstChar == '\u2611') {
        toggleCurrentLineTodo(editText);
        return true;
    }
}
```

> **代码解释**：第一段代码从 `style_spans` 列解析 JSON 数组，将每个样式区间的起止偏移量安全钳位到 `[0, len]` 范围内（防止任何越界崩溃），并根据块级或行内类型恢复对应的自定义 Span；第二段代码在用户点按编辑器正文时计算光标与当前行首的距离，若落在行首复选框（`☐`/`☑`）2 个字符范围内，则立即触发 `toggleCurrentLineTodo()` 切换勾选状态并局部刷新删除线。

#### 5. 运行页面截图

| WYSIWYG 富文本、待办清单与底部「格式」面板 | 编辑器信纸横线底纹与底部外观面板 |
| :---: | :---: |
| <img src="docs/screenshots/06-editor-richtext-and-todo.png" width="290" alt="所见即所得富文本排版、待办清单与底部格式面板" /> | <img src="docs/screenshots/03-ui-paper-theme-and-pattern.png" width="290" alt="编辑器信纸底纹与外观面板" /> |

---

### 3.4 三态生命周期（活跃/归档/回收站）、置顶分组、批量操作坞与多维排序

#### 1. 改了哪些文件
- `app/src/main/java/com/example/android/notepad/NotesList.java`、`NoteEditor.java`
- `app/src/main/java/com/example/android/notepad/widget/BatchActionBarView.java`
- `app/src/main/res/layout/notes_list.xml`、`noteslist_item.xml`
- `app/src/main/res/menu/list_options_menu.xml`、`list_context_menu.xml`

#### 2. 修改逻辑是什么
- **原来怎样**：原版点击删除直接执行 SQLite `DELETE` 物理抹除，误删后完全无法恢复；不支持重要笔记置顶；只能逐条长按操作，不支持多选批量处理；排序也写死为单一的修改时间倒序。
- **怎么改的**：
  1. **三态工作区与软删除保护**：利用 Schema v5 `status` 列划分**活跃（`0`）、已归档（`1`）、最近删除（`2`）**三个独立工作区。常规删除操作只将 `status` 更新为 `2`（同时将 `is_pinned` 置 `0`）移入「最近删除」；在「最近删除」中点开笔记会自动进入**只读保护模式**（禁止键盘编辑，顶栏仅展示“恢复”与“彻底删除”按钮），支持单条恢复或一键清空回收站。
  2. **一键置顶与焦点安全**：在 `noteslist_item.xml` 卡片右侧增加 48dp 置顶图钉按钮，显式声明 `android:focusable="false"`（确保图钉可独立点击的同时绝不抢夺 `ListView` 整卡点击进入编辑器的焦点）；活跃空间查询默认按 `is_pinned DESC, <二级排序>` 排序，使置顶笔记始终聚合在顶部「置顶笔记」分组下。
  3. **底部悬浮胶囊批量操作坞（`BatchActionBarView`）**：长按任意卡片（或从菜单点击“批量管理”）进入多选模式，卡片左侧滑出勾选框、边框加粗为 2dp 深墨色，列表底部弹出 `BatchActionBarView`，实时显示“已选 N 项”，支持**全选/反选、批量归档（在归档/回收站下自动变为批量恢复）、批量修改卡片配色（弹出 3×2 色卡面板）、批量删除**。
  4. **4 维排序与配色分组头**：溢出菜单新增“排序方式”子菜单，支持**按修改时间、按创建时间、按标题（支持中文 Collator 本地化排序）、按卡片配色分组** 4 种维度；切换为按配色排序时，列表自动插入带彩色圆点的分组头（如 `● 护眼绿`、`● 雾霭紫`）。

#### 3. 实现了什么效果
- **添加了什么**：卡片右侧一键置顶图钉与顶部「置顶笔记」专属分组；长按卡片呼出底部深墨色圆角胶囊批量操作坞；侧边抽屉可随时切换到「已归档」和「最近删除」回收站空间（顶部带空间篇数提示横幅与“返回全部笔记”快捷按钮）；4 种列表排序规则与彩色分组头自由切换。
- **删掉了什么**：消除了原版一点删除就永久丢失数据的风险，省去了多条笔记需要逐个改色、归档或删除的繁琐操作。

#### 4. 核心代码块 + 解释
以下代码截取自 `NotesList.java`（第 `1854-1880` 行：批量归档与批量恢复状态机流转）：

```java
int targetStatus = (mCurrentWorkspace == WORKSPACE_ACTIVE)
        ? NotePad.Notes.STATUS_ARCHIVED
        : NotePad.Notes.STATUS_ACTIVE;
int toastRes = (mCurrentWorkspace == WORKSPACE_ACTIVE)
        ? R.string.batch_archived_format
        : R.string.batch_restored_format;

int count = 0;
for (Long id : mSelectedIds) {
    Uri uri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, id);
    ContentValues values = new ContentValues();
    values.put(NotePad.Notes.COLUMN_NAME_STATUS, targetStatus);
    if (targetStatus == NotePad.Notes.STATUS_ARCHIVED) {
        values.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0); // 归档时自动取消置顶
    }
    getContentResolver().update(uri, values, null, null);
    count++;
}
Toast.makeText(this, String.format(getString(toastRes), count), Toast.LENGTH_SHORT).show();
exitBatchMode();
refreshCategoryFilterBar();
performQuery(mCurrentFilter);
```

> **代码解释**：当用户在底部批量操作坞点击“归档/恢复”按钮时，代码根据当前所处工作区自动决定目标状态（活跃空间下批量转为 `STATUS_ARCHIVED` 并自动解除置顶标记；归档或回收站空间下则批量恢复为 `STATUS_ACTIVE`），更新完成后自动退出多选模式并刷新分类计数与当前列表。

#### 5. 运行页面截图

| 置顶分组与底部胶囊批量操作坞 | 「最近删除」回收站工作区 | 4 维排序之按卡片配色分组头 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/07-batch-action-and-pinned.png" width="230" alt="置顶笔记分组与底部批量操作坞" /> | <img src="docs/screenshots/08-recycle-bin-workspace.png" width="230" alt="最近删除回收站工作区" /> | <img src="docs/screenshots/12-sort-by-color-grouping.png" width="230" alt="按卡片配色分组排序" /> |

---

### 3.5 进阶扩展功能（数据统计热力图 / 离屏长图分享 / 随机漫步 / JSON 备份恢复）

除上述 4 项重点模块外，本项目还完整实现了另外 4 项实用扩展功能：

| 扩展功能 | 涉及核心文件 | 实现逻辑与最终效果 |
| :--- | :--- | :--- |
| **1. 数据统计与 16×7 记录热力图** | `data/NoteStatsHelper.java`<br>`widget/HeatmapView.java`<br>`widget/InsightsHeatmapDialog.java`<br>`NotesList.java` | 扫描有效笔记计算 **累计笔记、累计字数、连续记录天数（Streak）、待办完成率** 4 项指标；`HeatmapView` 继承原生 `View` 预分配所有 `Paint`/`RectF`（`onDraw` 零内存分配）绘制最近 112 天（16 周 × 7 天）翡翠绿 5 阶矩阵，支持点按任意日期格一键反筛当天笔记。 |
| **2. 720px 离屏长图渲染与零依赖分享** | `util/NoteCardRenderer.java`<br>`util/NoteShareHelper.java`<br>`NotePadProvider.java` (`openFile`) | 支持 **分享便签长图 / 分享纯文本 / 复制剪贴板**；`NoteCardRenderer` 基于 `Bitmap + Canvas + StaticLayout` 离屏绘制 720px 高清信纸长图（含 8000px 截断与 `RGB_565` OOM 降级保护）；通过重写 `NotePadProvider.openFile()` 响应 `content://.../share_image/#` 只读文件流，无需引入 AndroidX `FileProvider` 即可跨进程调起系统分享。 |
| **3. 随机漫步历史笔记回顾** | `widget/RandomWalkDialog.java`<br>`NotesList.java` | 从活跃与归档库（排除回收站并避开上一篇）随机抽取历史笔记，按原纸张色卡与完整富文本 Span 渲染为回顾卡片并显示“N 天前”，支持「换一篇」连续漫步或「立即编辑」。 |
| **4. 本地 JSON 全量备份与幂等合并恢复** | `data/BackupRestoreHelper.java`<br>`NotesList.java` | 基于原生 `org.json` 将全库 11 列导出为 Schema v6 JSON 备份文件（`notepad_backup.json`）；恢复时向后兼容 v4/v5 旧备份，按 `created + title` 联合键查找既有记录，存在则更新、不存在则插入，实现**不清空现有笔记的无损幂等合并恢复**。 |

#### 零 `FileProvider` 跨进程分享长图核心代码（`NotePadProvider.java:677-698`）

```java
@Override
public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    if (sUriMatcher.match(uri) != SHARE_IMAGE) {
        throw new FileNotFoundException("Unknown URI: " + uri);
    }
    if (!"r".equals(mode)) {
        throw new FileNotFoundException("Read-only access supported for " + uri);
    }
    long noteId;
    try {
        noteId = Long.parseLong(uri.getPathSegments().get(1)); // 强校验数字 ID 防路径穿越
    } catch (Exception e) {
        throw new FileNotFoundException("Invalid share image ID in URI: " + uri);
    }
    File cacheFile = new File(getContext().getCacheDir(), "shared_note_" + noteId + ".png");
    if (!cacheFile.exists()) {
        throw new FileNotFoundException("Cached share image not found: " + cacheFile.getAbsolutePath());
    }
    return ParcelFileDescriptor.open(cacheFile, ParcelFileDescriptor.MODE_READ_ONLY);
}
```

> **代码解释**：在纯原生 SDK（无 AndroidX `FileProvider`）且 `targetSdk 36` 严禁裸露 `file://` URI 的约束下，通过扩展 `NotePadProvider.openFile()` 暴露 `content://com.google.provider.NotePad/share_image/<id>` 只读流，既通过 `Long.parseLong()` 杜绝了路径穿越风险，又让系统分享面板能安全读取渲染好的便签长图。

#### 进阶扩展功能运行页面截图

| 数据统计与 16×7 记录热力图 | 随机漫步历史笔记抽卡回顾 |
| :---: | :---: |
| <img src="docs/screenshots/09-insights-heatmap.png" width="290" alt="数据统计与16x7记录热力图弹窗" /> | <img src="docs/screenshots/13-random-walk-review.png" width="290" alt="随机漫步历史笔记抽卡回顾弹窗" /> |

| 多渠道分享（长图 / 纯文本 / 剪贴板） | 本地 JSON 全量备份与幂等合并恢复 |
| :---: | :---: |
| <img src="docs/screenshots/14-share-and-long-image.png" width="290" alt="便签长图与纯文本多渠道分享弹窗" /> | <img src="docs/screenshots/15-backup-and-restore.png" width="290" alt="本地JSON全量备份与合并恢复弹窗" /> |

---

## 四、运行方法与自动化测试记录

### 4.1 运行方法

#### 方式一：Android Studio 图形化运行
1. 打开 Android Studio，选择 `File → Open`，选中本项目根目录 `NotePad`；
2. 等待 Gradle Sync 自动完成（首次同步请确保 `local.properties` 中的 `sdk.dir` 指向本机 Android SDK 路径）；
3. 启动任意 Android 6.0+（API 23+）模拟器或连接真机，点击顶部 **Run (`Shift + F10`)** 即可安装运行。

#### 方式二：命令行构建、静态检查与自动化测试

```powershell
# 1. 离线全量质量门禁（编译 Debug APK + 编译 AndroidTest 测试源码 + 运行 Lint 检查）
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# 2. 安装 Debug 包到已连接的模拟器或真机
.\gradlew.bat installDebug

# 3. 在已连接设备/模拟器上运行全量 JUnit 3 仪器自动化测试（共 4,773 行测试代码）
.\gradlew.bat connectedDebugAndroidTest
```

### 4.2 功能与自动化测试验证记录

测试在 **Android 16（API 36）Pixel 8 模拟器** 上结合实机交互与 `app/src/androidTest/` 下的 4 个 JUnit 3 仪器测试类（`NotePadProviderTest`、`NotePadActivityTest`、`NoteEditorTest`、`TitleEditorTest`）完成验证：

| 编号 | 测试模块 | 操作步骤 / 测试用例 | 预期结果 | 结果 |
| :---: | :--- | :--- | :--- | :---: |
| 1 | **时间戳与月份分组** | 新建并修改不同月份的笔记，返回主列表观察 | 卡片左下角显示 `yyyy.MM.dd HH:mm` 修改时间，跨月自动显示 `November 2026` 等分组头 | ✅ 通过 |
| 2 | **标题/正文/标签搜索** | 点击顶栏搜索图标输入 `Android` | 200ms 防抖过滤，同时匹配标题、正文和标签，命中词呈现暖黄底色+粗体高亮 | ✅ 通过 |
| 3 | **搜索无结果与还原** | 输入不存在的词 `NotFoundXYZ`，随后点击清空/关闭 | 无结果时切换“未找到匹配的笔记”空状态视图；清空后无损恢复全量列表 | ✅ 通过 |
| 4 | **6 色信纸与 3 种底纹** | 在编辑页展开底部「外观」面板切换配色与横线/点阵底纹 | 编辑页背景与书写底纹即时切换，返回列表后卡片底色与左侧 4dp 强调色条同步更新 | ✅ 通过 |
| 5 | **侧滑分类抽屉管理** | 点击左上角分类按钮滑出抽屉，新建/切换分类或长按删除 | 抽屉跟手滑出并显示各分类实时篇数，切换后顶栏分类胶囊与列表同步过滤 | ✅ 通过 |
| 6 | **结构化多标签精确筛选** | 为笔记添加 `#Android` `#实验`，在主界面右上角点 `#` 筛选 | 逗号边界 SQL 精确命中包含目标标签的笔记，不会误命中前缀相似词 | ✅ 通过 |
| 7 | **WYSIWYG 富文本持久化** | 在编辑页设置大标题、加粗、暖黄高亮、引用块后退出重进 | `note` 列保持干净纯文本，`style_spans` JSON 准确反序列化还原全部 11 种样式 | ✅ 通过 |
| 8 | **待办清单点按与续行** | 在正文点按 `☐` 复选框，并在待办行末尾按回车 | 点按即切换为 `☑` 并叠加浅灰删除线；回车自动续接下一行 `☐ `，列表显示 `☑ 2/3` 徽章 | ✅ 通过 |
| 9 | **50 步防抖撤销与重做** | 连续输入文字并切换格式，依次点击顶栏撤销 `↶` 与重做 `↷` | 文本与富文本 Span 状态按操作步进精准回退与重放，按钮可用态实时同步 | ✅ 通过 |
| 10 | **一键置顶与 4 维排序** | 点击卡片右侧图钉；在菜单切换修改时间/创建时间/标题/配色排序 | 置顶卡片固定在顶部「置顶笔记」分组；按配色排序时自动生成 `● 护眼绿` 等彩色分组头 | ✅ 通过 |
| 11 | **软删除与只读回收站** | 删除笔记后从侧边抽屉进入「最近删除」，点开笔记并执行恢复 | 删除仅将 `status` 置为 `2`；回收站内打开笔记为只读态，点击恢复后回到原活跃分类 | ✅ 通过 |
| 12 | **底部胶囊批量操作坞** | 长按列表卡片勾选多项，测试批量换色、批量归档与批量删除 | 底部弹出 `BatchActionBarView` 实时显示已选数量，批量操作一次性更新并刷新列表 | ✅ 通过 |
| 13 | **记录热力图与按日反筛** | 打开菜单「数据统计与热力图」，点选绿色日期格筛选当天笔记 | 准确显示 4 维统计指标与 16×7 矩阵，点击筛选后主列表仅展示当日创建或修改的笔记 | ✅ 通过 |
| 14 | **离屏长图分享与 JSON 备份** | 测试导出便签长图、随机漫步抽卡、本地 JSON 备份与合并恢复 | `NotePadProvider#openFile` 正常输出只读 PNG 流；JSON 备份恢复按 `created+title` 无损合并 | ✅ 通过 |
| 15 | **数据库 v2→v6 无损迁移** | 运行 `NotePadProviderTest` 模拟 v2/v3/v4/v5 旧库升级至 v6 | `ALTER TABLE` 增量补齐新列，历史记录与默认值 100% 保留，零数据丢失 | ✅ 通过 |

---

## 五、说明与诚实边界

1. **纯原生 Platform SDK 工程约束**：本项目严格只使用 Android Platform SDK 原生 API（`android.app.Activity`、`ListView`、`SimpleCursorAdapter`、`ContentProvider`、`SQLiteOpenHelper`、`Canvas`、`org.json`），**未引入** AndroidX、AppCompat、Material 3 组件库、RecyclerView 或 Room。
2. **统一浅色纸墨主题（未做深色模式）**：全应用围绕护眼浅色纸墨视觉体系（`#F7F7F8` 纸面底色 + 6 套柔和信纸色卡）深度打磨，未配置 `values-night` 深色模式，亦未加载外部第三方 `.ttf` 字体文件。
3. **本地存储与备份说明**：笔记数据保存在应用私有 SQLite 数据库 `note_pad.db` 中，JSON 备份默认导出至应用私有文件目录 `notepad_backup.json`（无需申请敏感外部存储权限），卸载应用前可通过备份功能导出留存。
4. **模拟器时区说明**：`docs/screenshots/` 下的 15 张运行截图均采集自 Android 16（API 36）Pixel 8 模拟器，列表时间戳按模拟器系统时区格式化展示。
5. **功能范围边界**：本项目聚焦于文本知识记录、富文本排版、待办清单、分类标签组织、生命周期保护与数据统计分享，未涉及语音识别、OCR 扫描或音视频附件存储。

---

## 六、参考资料

- 课程原版 NotePad 源码仓库：<https://github.com/fjnu-cse/NotePad>
- NotePad 源码深度分析：<https://blog.csdn.net/llfjfz/article/details/67638499>
- Android 官方文档 —— 数据存储概览：<https://developer.android.google.cn/guide/topics/data/data-storage>
- Android 官方文档 —— 使用 SQLite 保存数据：<https://developer.android.google.cn/training/data-storage/sqlite>
- Android 官方文档 —— ContentProvider 基础与创建：<https://developer.android.google.cn/guide/topics/providers/content-provider-basics>
