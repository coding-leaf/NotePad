# UI 风格统一、标签筛选、格式随光标与性能卡顿排查修复

## Goal & User Value
针对用户在 NotePad 实测中反馈的 5 类核心体验问题，在纯 Android Platform SDK（API 23+，零第三方依赖）约束下完成彻底修复与性能优化，提升视觉一致性、筛选直觉、富文本编辑跟手度与整体流畅度。

## Confirmed Facts (from Phase 1 Multi-Angle Research)
- 调研报告均已落盘：
  - `.trellis/tasks/11-26-ui-ux-perf-audit/research/emoji-and-style-audit.md`
  - `.trellis/tasks/11-26-ui-ux-perf-audit/research/tag-filter-logic.md`
  - `.trellis/tasks/11-26-ui-ux-perf-audit/research/editor-format-cursor.md`
  - `.trellis/tasks/11-26-ui-ux-perf-audit/research/perf-and-emulator.md`
- **Issue #1**：共确认 27 处装饰性 Emoji 残留（`strings.xml` 17 处、`CategoryPickerDialog.java` 8 处、`NoteCardRenderer.java` 2 处）。功能性待办标记 `☐`/`☑` 须保留。
- **Issue #2**：`NotesList.java:960-962` 在选中标签时动态插入 `全部标签` 引起布局跳动；分类与标签混排且样式一致、分隔线极淡；`TagHelper.queryDistinctTags()` 查全库且遗漏 `status IS NULL`；选中分类时标题隐藏了 `#tag`。
- **Issue #3**：`LinedEditText.onSelectionChanged` → `syncFormatButtonStates()` 基础设施已具备；核心阻塞点为点击正文立刻 `closeSecondaryPanel(true)` 关面板、高亮 `"A"` 静态写死黄底、标题框聚焦未隔离、跨行选区块级样式因 `\n` 误判。
- **Issue #4**：`CategoryPickerDialog.java` 停留在旧版蓝色主题且 `:430` `InsetDrawable` 覆盖了 `:418` 的水平 padding 导致 `+ 添加分类` 裁切；另存在 `SearchHighlightHelper` 亮蓝高亮、`bg_icon_button.xml` 按压闪蓝、多处原生 `AlertDialog` 未套纸墨圆角规范、`NoteCardRenderer` 冷灰配色。
- **Issue #5**：在线 `emulator-5554` 实测确认卡顿为“模拟器内嵌模式管线阻塞（系统桌面掉帧 61.6%，p50=48ms）”与“NotePad 代码热路径（掉帧 98.52%，p50=93ms，Slow UI Thread 56.6%）”双重叠加；代码热点集中于编辑器逐字快照+JSON序列化/全文Span重建/布局重测（C1）、IME Insets 每帧双重 `setPadding`（C2）、列表无 ViewHolder 与逐行新建 Drawable/正则（C3）、顶部筛选栏全量销毁重建与无防抖搜索（C4）、点阵底纹高频 `drawCircle`（C5）。

## Requirements

### R1. 彻底清理装饰性 Emoji（Issue #1）
1. 清理 `app/src/main/res/values/strings.xml` 中全部 17 处装饰性 Emoji 前缀/图标（包括菜单项「数据统计与热力图」「随机漫步」、置顶分组头、归档/回收站横幅、批量模式、热力图、分享弹窗、快速插入图片、随机漫步弹窗文案与按钮）。
2. 清理 `CategoryPickerDialog.java` 中全部 8 处分类 Emoji，改为复用 `NotebookHubDialog` 同款 `18dp` 单色矢量图标（`sidebar_ic_uncategorized`、`sidebar_ic_folder` 等，按选中/未选中态着纸墨色）。
3. 清理 `NoteCardRenderer.java` 中导出长图绘制的 `🏷️`、`📅` Emoji，改为简洁纸墨文本分隔（如 `#标签` / 纯日期文本）。
4. 移除 `InsightsHeatmapDialog` 与 `RandomWalkDialog` 中因历史遗留 Emoji 而引入的冗余 `stripLeadingEmoji()` 补丁（若已无其他调用点）。
5. **严禁改动** `TodoHelper` / `NoteEditor` 中的功能性待办字符 `☐` (`\u2610`) 与 `☑` (`\u2611`)。

### R2. 重构顶部分类/标签筛选栏为方案 A1（Issue #2）
1. **顶部横向栏解耦**：`category_chips_container` 仅展示笔记本分类胶囊（`全部笔记`、各分类、`未分类`），彻底移除混排在分类栏中的分隔线、动态插拔的 `全部标签` 及 `#标签` 胶囊。
2. **右侧固定 `#` 标签筛选入口**：在顶部筛选栏最右侧固定放置一个轻量的标签筛选按钮：
   - 未选标签时：展示纸墨风格 `#` 图标/按钮（无可用标签时仍可点击提示“暂无标签”或自动隐藏/置灰，推荐无标签时轻态隐藏或禁用并保持稳定不跳动；有标签时常驻显示 `#`）。
   - 已选标签时：按钮呈现黑底选中态胶囊 `#阅读 ×`（点击 `×` 或在浮层中再次点选/点「全部标签」即可一键清除标签筛选）。
3. **纸墨风格标签筛选浮层**：点击 `#` 按钮弹出与主风格一致的圆角纸墨浮层（`PopupWindow` 或轻量圆角弹窗，适配响应式窗口），展示「全部标签」重置项与**当前分类下实际存在的标签列表**（含选中对勾与按压水波纹）。
4. **查询与标题联动**：
   - 扩展 `TagHelper.queryDistinctTags` 支持按当前分类过滤（`null` 表示全库，`""` 表示未分类，非空表示指定分类），同时修复 `WHERE` 条件兼容 `(status IS NULL OR status = 0)`。
   - 切换分类时，若当前已选 `mSelectedTag` 在目标分类下不存在（或切换至归档/回收站），自动清除 `mSelectedTag`，避免切分类后陷入意外空列表。
   - 同时选中分类与标签时，顶部大标题联动展示为 `分类名 · #标签名`（如 `未分类 · #阅读`）；全部分类下选中标签展示 `#标签名`。
   - `mCurrentCategory` 同步纳入 `onSaveInstanceState` 保存与恢复。

### R3. 编辑器格式面板跟随光标实时同步（Issue #3）
1. **格式面板展开态可自由点选正文移动光标**：
   - 当 `mActivePanel == BottomPanelMode.FORMAT` 时，设置 `mText.setShowSoftInputOnFocus(false)`（`minSdk 23` 支持），并取消点击 `mText` 自动关闭格式面板的行为，使点击正文/拖动选区手柄时**格式面板保持展开、软键盘不弹出、`onSelectionChanged` 实时驱动格式按钮高亮同步**。
   - 提供清晰自然的返回输入路径：点击格式面板关闭按钮 `×`、按返回键、切换其他面板后关闭、或再次点底栏键盘/收起动作时，**在所有退出路径严格恢复 `mText.setShowSoftInputOnFocus(true)`**，保证用户关闭面板后点击正文能正常拉起软键盘。
2. **修复「高亮 A」视觉误导**：移除 `NoteEditor.java:647-652` 写死在 `"A"` 上的永久黄底 `BackgroundColorSpan`，使高亮按钮未选中时为中性灰底+清晰的 `A` 图标/文字（或仅在 `isSelected() == true` 时呈现暖黄高亮），并确保选中态 `#FFF4D9`（或加暖琥珀描边）与未选中 `#F5F5F7` 区分清晰。
3. **隔离标题框聚焦**：在 `syncFormatButtonStates()` 开头判断若 `mTitleText != null && mTitleText.hasFocus()`，将正文格式/列表/对齐按钮统一重置为未选中态，不再拿正文残留光标状态误标。
4. **修复跨行选区块级样式与列表判断**：
   - `RichTextSpanHelper.isBlockStyleOnLine()` 改为逐非空行检查，跳过 `\n` 字符，避免跨多行标题/对齐因 `\n` 间隙误判为正文/左对齐。
   - 列表检测（项目符号/编号/待办）在跨行选区时检查覆盖的全部非空行是否一致为该列表类型。

### R4. 纸墨极简视觉风格全局统一（Issue #4）
1. **重构 `CategoryPickerDialog`（「选择分类」弹窗）**：
   - 彻底移除 `#2563EB`/`#EFF6FF`/`#BFDBFE` 蓝色系与冷灰 `#F8FAFC`/`#E2E8F0`/`#64748B`，统一为纸墨体系（`#F7F7F8` 弹窗壳体、`12dp` 圆角、`#ECEEF2` 描边、`#FFFFFF` 分组卡片、`14dp` 内缩细分割线、`#FFF4D9` 暖黄选中态 + `#1A1A1A` 墨黑文字与对勾 + `RippleDrawable`、`18dp` 单色矢量图标）。
   - 修复 `+ 添加分类` 按钮文字裁切 Bug：先设背景（或使用不覆写 padding 的容器/在 `setBackground` 之后调用 `setPadding`），并改为纸墨中性胶囊按钮。
   - 内部「新增分类」弹窗同步套用纸墨圆角弹窗样式。
2. **消除运行时蓝色残留**：
   - `SearchHighlightHelper.java`：搜索关键词高亮从亮蓝底蓝字（`#DBEAFE`/`#2563EB`）改为暖黄纸墨高亮（`#FFF4D9` / `#66FFE58F` 底 + `#1A1A1A` 粗体）。
   - `res/drawable/bg_icon_button.xml`：按下态从 `#E0E7FF` 蓝闪改为中性浅灰 `#EAECEF`（或 `#121A1A1A`）。
3. **统一全局原生 `AlertDialog` 为纸墨圆角弹窗规范**：
   - 抽离或复用统一弹窗样式工具方法（如在 `UiInsetsHelper` 或新增轻量 `PaperDialogHelper`），统一设置 `12dp` `#FFFFFF` 圆角背景、`UiInsetsHelper.applyResponsiveDialogWindow`、纸墨按钮配色（主操作 `#1F1F23`、危险操作 `#DC2626`、取消 `#666B75`），应用至：
     - `NoteEditor.showTagDialog`（同步替换 `#64748B` 为 `#666B75`）
     - `NoteEditor.confirmAndDeleteNote`
     - `NotesList.handleBatchDeleteOrTrash` / `emptyTrash` / `confirmAndDeleteNote` / `showBackupRestoreDialog`
     - `NoteShareHelper.showShareDialog`
     - `NotebookHubDialog.showDeleteCategoryDialog`
4. **统一 `NoteCardRenderer` 导出长图配色**：将冷灰 `#F4F6F9`/`#1D2129`/`#86909C`/`#334155` 统一为纸墨暖色调（`#F7F7F8`、`#1A1A1A`、`#999EA8`、`#555B66`）。

### R5. 代码层高收益性能优化 C1–C5（Issue #5）
1. **C1 编辑器逐字热路径瘦身**：
   - 改造 `EditorUndoManager.scheduleTypingCommit`：改为接收懒加载回调（`Supplier`/`Runnable` 或回调接口），仅在 600ms 防抖真正到期时才调用 `captureEditorSnapshot()` 与 `RichTextSpanHelper.serializeSpans()`，彻底消除每次按键时的全量字符串复制与 11 种 Span JSON 序列化！
   - `updateMetaBar()`：缓存上次字数/日期文本，仅内容变化时更新；在布局中避免字数变化触发父栏反复 `requestLayout()`（例如固定/约束 `note_meta` 区域）。
   - `TodoHelper.applyTodoCompletedSpans()`：新增按编辑区间/受影响行局部更新的方法，在常规打字（单行编辑）时只重算受影响行而非每次全篇 `toString()` 删建所有 Span。
   - `syncFormatButtonStates()`：避免在折叠光标下对全篇 `[0, len]` 调用 11+ 次 `getSpans(0, len)`，按光标所在行 `[lineStart, lineEnd]` 或局部范围查询，并当格式面板不可见时跳过按钮 UI 更新（打开面板瞬间再同步一次即可！）。
2. **C2 IME Insets 判重与去重**：
   - `UiInsetsHelper.applyEditorRootInsets()` 对 `mRootView`/`mEditorTopBar`/`mBottomContainer` 调用 `setPadding` 前严格比对 4 个边值，未变化时不调 `setPadding`；消除 `UiInsetsHelper` 与 `NoteEditor.updateBottomContainerPadding()` 对 `mBottomContainer` 的重复 `setPadding` 与冗余 `setVisibility` 调用。
3. **C3 `NotesList` 列表适配器 ViewHolder 与资源复用**：
   - 为列表 Adapter 引入 `ViewHolder` 消除每行 11+ 次 `findViewById`。
   - 预编译换行清理正则 `static final Pattern` 替代 `String.replaceAll`。
   - `CardColorHelper.applyCardColor` / `applyChipBadgeStyle` 缓存或原地更新已有 `GradientDrawable`/`RippleDrawable` 状态，仅在卡片背景色或选中态实际变化时重设 `Background`/`OutlineProvider`。
4. **C4 顶部筛选栏轻量更新 & 搜索防抖**：
   - 切换分类或标签选中态时原地更新胶囊选中样式，避免无谓的 `removeAllViews()` + 重复查询；`SearchView.onQueryTextChange` 增加 ~200ms 防抖（提交搜索/清空时立即生效，并兼容现有搜索测试同步断言路径）。
5. **C5 点阵底纹绘制优化**：
   - `LinedEditText.drawDottedPaper()` 采用 `BitmapShader` 平铺单格点阵瓦片（或 `drawPoints` 批量绘制），替代每帧 400–600 次抗锯齿 `canvas.drawCircle()`。

## Acceptance Criteria
1. 全局检索 `app/src/main/res/values/strings.xml`、`CategoryPickerDialog.java`、`NoteCardRenderer.java` 无任何装饰性 Emoji 残留；待办功能字符 `☐`/`☑` 功能完好。
2. 首页顶部横向栏仅包含分类胶囊 + 右侧 `#` 标签筛选入口，不再出现动态插拔的 `全部标签` 跳动；点击 `#` 弹出纸墨标签浮层展示当前分类下的可用标签；选中后右侧按钮显示 `#标签 ×` 且可一键清除，顶部标题同步显示 `分类 · #标签`。
3. 编辑页打开「格式」面板后，点击正文不同格式段落或拖动选区时，格式面板保持展开、不自动弹起软键盘，标题层级/加粗/斜体/删除线/高亮/下划线/列表/对齐按钮状态随光标实时切换；关闭格式面板后再点正文可正常弹起软键盘；未选中高亮时 `"A"` 按钮不再常驻黄底；焦点在标题框时格式按钮统一复位。
4. 「选择分类」弹窗无任何蓝色元素与 Emoji，`+ 添加分类` 按钮左右内边距正常无裁切；搜索高亮、置顶按压态、标签弹窗、删除确认、备份恢复、分享弹窗、删除分类弹窗、导出长图均符合纸墨极简风格规范。
5. 编辑器连续打字时不再每次按键触发 `serializeSpans()`；IME Insets 无重复 `setPadding`；`NotesList` 列表使用 `ViewHolder` 且无逐行正则编译；点阵底纹不再循环调用数百次 `drawCircle`。
6. 离线全量门禁 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 0 错误通过；在线模拟器运行 `.\gradlew.bat connectedDebugAndroidTest` 全部 JUnit 3 测试通过（含同步更新与新增的 UI/行为回归测试）。

## Out of Scope
- App 桌面图标 `ic_launcher_*` 改色与 10 个未引用历史蓝 drawable 文件删除（按用户确认保留现状）。
- SQLite WAL / 后台线程异步存盘与异步导出重构（C6 暂缓，优先交付低风险高收益的 C1–C5 优化）。
- 宿主机 Android Studio 内嵌模拟器设置变更（已向用户提供零代码调优指引）。

## Open Questions
- 无（全部产品与范围决策已收敛）。
