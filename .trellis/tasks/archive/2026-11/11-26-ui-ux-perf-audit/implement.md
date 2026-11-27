# Implementation Plan — UI Polish, Tag Filter (A1), Cursor Format Sync & Perf

## Execution Strategy
所有改动位于 4 个低耦合工作域，但在 `NoteEditor.java`、`NotesList.java`、`strings.xml` 上有明确边界。执行时可按以下顺序（或借助 Swarm 对文件完全无冲突的独立工作域并行）推进，最后统一跑全量构建、Lint 与真机/模拟器 JUnit 3 测试并由独立 checker 审校。

## Ordered Implementation Checklist

### Track 1 — Emoji 清理与全局纸墨视觉统一 (Issue #1 & #4)
- [ ] **1.1** 新增 `app/src/main/java/com/example/android/notepad/util/PaperDialogHelper.java`，提供统一纸墨圆角 `AlertDialog` 样式应用与输入框构建方法。
- [ ] **1.2** 清理 `app/src/main/res/values/strings.xml` 全部 17 处装饰性 Emoji（保留 `☐`/`☑` 功能标记）；新增方案 A1 所需字符串（如标签筛选按钮无障碍描述、浮层空状态文案等）。
- [ ] **1.3** 重构 `app/src/main/java/com/example/android/notepad/widget/CategoryPickerDialog.java`：
  - 移除 8 处 Emoji，改为 `18dp` 单色矢量图标（复用 `sidebar_ic_uncategorized` / `sidebar_ic_folder`）；
  - 全量替换 `#2563EB`/`#EFF6FF`/`#BFDBFE` 蓝与冷灰为纸墨暖黄体系；
  - 修复 `+ 添加分类` 按钮 `InsetDrawable` 覆写左右 padding 导致的文字裁切 Bug；
  - 嵌套新增分类弹窗接入 `PaperDialogHelper`。
- [ ] **1.4** 修复运行时蓝残留与长图纸墨化：
  - `app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java` 改为纸墨暖黄高亮；
  - `app/src/main/res/drawable/bg_icon_button.xml` 按下态由 `#E0E7FF` 改为中性灰 `#EAECEF`；
  - `app/src/main/java/com/example/android/notepad/util/NoteCardRenderer.java` 去 `🏷️`/`📅` Emoji 并改为纸墨色板；
  - 清理 `InsightsHeatmapDialog.java` 与 `RandomWalkDialog.java` 冗余的 `stripLeadingEmoji()`；
  - `NoteShareHelper.java`、`NotebookHubDialog.java`（删除分类弹窗）接入 `PaperDialogHelper`。

### Track 2 — 顶部筛选栏方案 A1 & 列表性能 C3/C4 (Issue #2 & #5)
- [ ] **2.1** 更新 `app/src/main/java/com/example/android/notepad/util/TagHelper.java`：`queryDistinctTags` 增加按分类过滤重载并修复 `status IS NULL OR status = 0` 兼容。
- [ ] **2.2** 更新 `NotesList` 顶部筛选栏布局 XML 与 `NotesList.java`：
  - `category_chips_container` 仅展示笔记本分类胶囊，移除混排的分隔线与动态 `全部标签`/`#标签`；
  - 右侧新增固定 `#` 标签筛选入口（选中态显示 `#标签 ×` 及清除按钮）与纸墨 `PopupWindow` 标签浮层；
  - 切换分类联动校验/重置不兼容标签、更新标题为 `分类 · #标签`、`onSaveInstanceState` 保存 `mCurrentCategory`；
  - `NotesList` 原生弹窗（删除/清空回收站/批量删除/备份恢复）接入 `PaperDialogHelper`。
- [ ] **2.3** `NotesList` 性能 C3/C4 优化：
  - 列表 Adapter 引入静态 `ViewHolder`；
  - 预编译换行清理正则 `Pattern`；
  - 优化 `CardColorHelper.applyCardColor` / `applyChipBadgeStyle` 减少每行 `bindView` 重建 Drawable/Outline；
  - 顶部筛选栏支持选中态原地更新，搜索输入增加 200ms 防抖（提交/清空立即执行）。

### Track 3 — 编辑器格式随光标同步 & 性能 C1/C2/C5 (Issue #3 & #5)
- [ ] **3.1** `app/src/main/java/com/example/android/notepad/util/EditorUndoManager.java`：引入 `SnapshotProvider` 懒快照防抖接口，消除逐字 `captureEditorSnapshot()` / `serializeSpans()` 调用。
- [ ] **3.2** `app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java` & `TodoHelper.java`：
  - 修复 `isBlockStyleOnLine` 跨多行因 `\n` 误判问题；
  - 折叠光标/选区 `isStyleActive` 支持局部行范围扫描；
  - `TodoHelper` 新增区间/单行局部 `applyTodoCompletedSpans(Editable, int, int)`。
- [ ] **3.3** `app/src/main/java/com/example/android/notepad/util/UiInsetsHelper.java`：为 `applyEditorRootInsets` 增加四边值判重，避免每帧无意义 `setPadding` 与 `NoteEditor` 双重写入。
- [ ] **3.4** `app/src/main/java/com/example/android/notepad/NoteEditor.java` & `colors_editor.xml` / `note_editor.xml`：
  - 格式面板展开时 `setShowSoftInputOnFocus(false)` + 点击正文不关闭格式面板，所有退出路径严格恢复 `true`；
  - 移除高亮 `"A"` 静态黄底 Span，增强选中态区分度；
  - `syncFormatButtonStates()`：面板隐藏时跳过扫描、标题框聚焦时复位、跨行列表检查全部非空行；
  - 接入 `EditorUndoManager` 懒快照、`TodoHelper` 局部待办更新、`updateMetaBar` 变化判重；
  - `LinedEditText.drawDottedPaper()` 改为 `BitmapShader` 瓦片平铺绘制；
  - `NoteEditor.showTagDialog` 与 `confirmAndDeleteNote` 接入 `PaperDialogHelper`。

### Track 4 — 测试适配、新增回归用例与全量门禁验证
- [ ] **4.1** 同步更新受方案 A1 / 纸墨高亮 / 格式面板交互影响的既有 JUnit 3 测试（`NotePadActivityTest.java`、`NoteEditorTest.java`、`NotePadProviderTest.java`）。
- [ ] **4.2** 新增针对性回归测试：
  - `NotePadProviderTest`：`TagHelper.queryDistinctTags` 按分类过滤与 `status IS NULL` 兼容；
  - `NotePadActivityTest`：方案 A1 右侧 `#` 按钮浮层筛选、选中态清除、标题联动与分类切换联动；
  - `NoteEditorTest`：格式面板展开时点正文移动光标面板不关闭且按钮实时同步、关闭后恢复 `showSoftInputOnFocus`、标题聚焦隔离、高亮 A 默认无静态黄底、懒快照撤销/重做一致性；
  - `CategoryPickerDialog` 去 Emoji 与 `+ 添加分类` 水平 padding 非零断言。
- [ ] **4.3** 执行全量质量门禁并由 checker 审查 diff：
  ```powershell
  .\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug
  .\gradlew.bat connectedDebugAndroidTest
  ```

## Risky Files & Rollback Points
- `NoteEditor.java`（~3500 行，富文本/撤销/IME/面板核心）：修改集中在 `bindViews`、焦点/点击监听、`openSecondaryPanel`/`closeSecondaryPanel`、`editorWatcher`、`syncFormatButtonStates`、`drawDottedPaper`，改动前后保持单职责方法清晰。
- `NotesList.java`（~2200 行，列表绑定/筛选/弹窗核心）：`ViewHolder` 与方案 A1 筛选栏逻辑独立拆分辅助方法，避免污染游标查询主逻辑。

## Pre-Start Checklist (before `task.py start`)
- [x] `prd.md` 已收敛且无阻塞问题
- [x] `design.md` 已落盘
- [x] `implement.md` 已落盘
- [ ] `implement.jsonl` 与 `check.jsonl` 已填充真实 spec/research 条目并通过 `task.py validate`
- [ ] 用户已显式审批本规划摘要
