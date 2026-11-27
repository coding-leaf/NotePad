# Technical Design — UI Polish, Tag Filter (A1), Cursor Format Sync & Perf (C1–C5)

## 1. Architecture & Module Boundaries

本项目为纯 Android Platform SDK（API 23+，零外部库）架构。本次改动严格遵循现有分层边界，按 4 个低耦合工作域组织：

| 模块域 | 负责文件 | 职责边界 |
|---|---|---|
| **Domain A：视觉纸墨化 & 去 Emoji** | `strings.xml`, `bg_icon_button.xml`, `CategoryPickerDialog.java`, `SearchHighlightHelper.java`, `NoteCardRenderer.java`, `NoteShareHelper.java`, `InsightsHeatmapDialog.java`, `RandomWalkDialog.java`, `NotebookHubDialog.java`（删除分类弹窗）, 新增 `util/PaperDialogHelper.java` | 统一纸墨视觉 Token、清理 27 处装饰 Emoji、重构分类选择弹窗、抽取复用纸墨 `AlertDialog` 样式辅助类 |
| **Domain B：首页筛选栏方案 A1 & 列表性能 (C3/C4)** | `activity_notes_list.xml`（或 `noteslist_header` 等实际布局）, `NotesList.java`, `TagHelper.java`, `CardColorHelper.java` | 分类栏与 `#` 标签筛选浮层解耦、按分类过滤标签、标题联动、`ViewHolder` 与 Drawable 复用、搜索防抖、增量刷新胶囊 |
| **Domain C：编辑器光标随动 & 打字/IME/底纹性能 (C1/C2/C5)** | `NoteEditor.java`, `note_editor.xml`, `colors_editor.xml`, `RichTextSpanHelper.java`, `TodoHelper.java`, `EditorUndoManager.java`, `UiInsetsHelper.java` | 格式面板展开态保持光标跟随、高亮 A 视觉修复、标题聚焦隔离、跨行 Span 检测、懒快照序列化、局部待办/格式检测、Insets 判重、点阵 Shader 缓存 |
| **Domain D：测试同步与回归覆盖** | `NotePadActivityTest.java`, `NoteEditorTest.java`, `NotePadProviderTest.java` | 适配方案 A1 与纸墨高亮的既有测试，新增光标随动、分类弹窗 padding/去 Emoji、按分类筛选标签、懒快照防抖等回归测试 |

---

## 2. Detailed Contracts & Data Flow

### 2.1 公共纸墨弹窗助手：`util/PaperDialogHelper.java`
避免在 `NotesList`、`NoteEditor`、`NotebookHubDialog`、`CategoryPickerDialog`、`NoteShareHelper` 5 处重复拼装圆角弹窗样式（遵循 `.trellis/spec/guides/code-reuse-thinking-guide.md`）：
- `applyPaperStyle(AlertDialog dialog, boolean destructivePositive)`：
  1. 在 `dialog.show()` 之后执行；
  2. 为 `dialog.getWindow()` 设置 `12dp` 圆角 `#FFFFFF`（含 `1dp #ECEEF2` 描边）`GradientDrawable` 背景；
  3. 调用 `UiInsetsHelper.applyResponsiveDialogWindow(dialog, context)`；
  4. 统一按钮文字颜色：Positive 按钮为 `#DC2626`（危险删除）或 `#1F1F23`（常规确认，加粗），Negative/Neutral 按钮为 `#666B75`。
- `createPaperEditText(Context context, String hint, String initialText)`：统一 `10dp` 圆角 `#F7F7F8` 底色 + `#E5E7EB` 描边输入框，替代裸系统下划线 `EditText`。

### 2.2 顶部分类/标签筛选栏（方案 A1）
1. **布局结构**（`NotesList` 顶部筛选栏容器）：
   ```
   [ ☰ 抽屉按钮 ] [ HorizontalScrollView: 全部笔记 | 分类1 | 分类2 | 未分类 ] [ # 标签筛选按钮 / #阅读 × ]
   ```
   - 右侧标签按钮独立于 `HorizontalScrollView` 之外固定停靠行尾（不随分类列表滚出屏幕，随时可点），用 `1dp` 垂直间距/轻分隔与滚动区自然衔接。
   - **状态表现**：
     - 未选标签时：固定显示纸墨浅灰 `#ECEEF2` 圆角小按钮（带 `#` 文字或单色标签图标）；当当前分类下没有任何标签时隐藏（`GONE`）以保持界面极简。
     - 已选标签时：呈现黑底白字胶囊 `#阅读 ×`（点击直接进入弹出浮层或在胶囊右侧 `×` 热区/整键再点可便捷清除，为兼顾误触与测试可操作性：点击胶囊弹出标签浮层，浮层顶部提供「全部标签（清除筛选）」选项，同时选中态胶囊右侧提供独立可点击的清除 `×` 图标视图 `btn_clear_tag_filter` 一键取消）。
2. **标签筛选浮层**：
   - 使用 `PopupWindow`（锚定于右侧 `#` 按钮下方，自适应边缘不裁切，`12dp` 圆角 `#FFFFFF` + `1dp #ECEEF2` 描边 + 轻阴影 `elevation`），内部列出：
     - 「全部标签」（当 `mSelectedTag == null` 时带 `#FFF4D9` 暖黄选中态与对勾）
     - 当前分类下所有标签（`#tagName`，选中态为 `#FFF4D9` 底 + `#1A1A1A` 粗体 + 对勾）
   - 再次点击当前已选 `#tagName` 等效于取消标签筛选（回到 `null`）。
3. **查询与状态联动契约**：
   - `TagHelper.queryDistinctTags(ContentResolver resolver, String categoryFilter)`（保留无参/旧签名重载委托给 `queryDistinctTags(resolver, null)` 以保持向后兼容）：
     - `WHERE (status IS NULL OR status = 0) AND tags IS NOT NULL AND tags != ''`
     - 若 `categoryFilter != null`：
       - `""`（未分类）：追加 `AND (category IS NULL OR category = '')`
       - 非空分类名：追加 `AND category = ?`
   - 在 `NotesList` 中：
     - `onSaveInstanceState` 同步保存 `STATE_CURRENT_CATEGORY` 与 `STATE_SELECTED_TAG`。
     - 切换分类时，先检查 `mSelectedTag` 是否存在于新分类的标签集合中；若不存在则将 `mSelectedTag = null`。
     - `updateNavigationAndTitle()`：在 `ACTIVE` 工作区下，若同时存在分类名与 `mSelectedTag`，标题展示 `<分类名> · #<tag>`；仅选标签展示 `#<tag>`；仅选分类展示 `<分类名>`。
   - **筛选栏增量更新（C4）**：缓存上一次渲染的分类列表快照；当分类列表未变、仅切换当前选中分类时，原地遍历已有芯片更新背景/文字色而不 `removeAllViews()`，减少视图重建和 SQLite 重复查询。

### 2.3 编辑器格式随光标同步 & 性能热路径（Issue #3 + C1/C2/C5）
1. **格式面板与光标/键盘协同状态机**：
   - 新增辅助方法 `updateEditorSoftInputPolicy()`：
     - 当 `mActivePanel == BottomPanelMode.FORMAT` 时，对 `mText` 调用 `mText.setShowSoftInputOnFocus(false)`；
     - 其他任何状态（`NONE`、`APPEARANCE`、`INSERT`、Activity `onPause`/销毁、点击面板关闭 `×`、返回键收起面板）均严格恢复 `mText.setShowSoftInputOnFocus(true)`。
   - 修改 `mText.setOnClickListener`：
     - 若 `mActivePanel == BottomPanelMode.FORMAT`：**不关闭格式面板**，直接放行原生光标定位并由 `onSelectionChanged` 触发 `syncFormatButtonStates()`。
     - 若 `mActivePanel == BottomPanelMode.APPEARANCE` 或 `INSERT`：保持原行为，点击正文关闭面板并恢复键盘输入。
   - 在格式面板顶部关闭按钮 `×` 点击时，先恢复 `setShowSoftInputOnFocus(true)` 再执行 `closeSecondaryPanel(...)`，确保后续点击正文立即正常弹起键盘。
2. **「高亮 A」视觉与标题聚焦隔离**：
   - `NoteEditor.bindViews()`：移除给 `mBtnFormatHighlight` 静态写入的 `BackgroundColorSpan(0x99FFE082)`。为高亮按钮设计清晰的中性/选中视觉：未选中时普通灰底 `#F5F5F7` + 深灰字 `"A"`（可带极细暖色下划线指示用途，或保持与 `B`/`I`/`S`/`U` 同级中性）；`isSelected() == true` 时套用统一暖黄激活态（并微调 `editor_cell_selected_bg` 增加 `1dp #F2D08B` 暖描边提升辨识度）。
   - `syncFormatButtonStates()`：
     - 若格式面板未展开（`mActivePanel != BottomPanelMode.FORMAT`），跳过所有 14 个格式按钮的 Span 扫描与 UI 刷新（直接返回），在 `openSecondaryPanel(BottomPanelMode.FORMAT)` 展开瞬间主动调用一次 `syncFormatButtonStates()`！——**这一项同时解决了普通打字时的 C1 11+ 次 `getSpans` 性能热点！**
     - 若 `mTitleText != null && mTitleText.hasFocus()`：直接将 14 个格式/列表/对齐按钮全部置为 `setSelected(false)` 并返回。
     - 选区检测范围从 `[0, editable.length()]` 收窄到当前受影响行 `[lineStart, lineEnd]`（折叠光标或选区外扩至行边界），大幅降低长文档 `getSpans` 开销。
3. **跨行选区块级样式与列表修复**：
   - `RichTextSpanHelper.isBlockStyleOnLine(Editable, int start, int end, Class<?> spanClass, ...)`：按行遍历 `[start, end]` 覆盖的每一个非空行，跳过 `\n`，要求所有非空行均被匹配 Span 覆盖才返回 `true`（全空行选区按起始行判断）。
   - 列表检测：折叠光标检当前行；跨行选区检查覆盖的全部非空行是否均为同一列表类型。
4. **C1 撤销快照懒序列化**：
   - 在 `EditorUndoManager` 中定义轻量函数式接口 `public interface SnapshotProvider { EditorSnapshot capture(); }`（纯 Java，兼容 API 23）。
   - 新增 `scheduleTypingCommit(SnapshotProvider provider)`（保留原重载或统一替换调用点）：防抖定时器到期后在 `Runnable` 内才调用 `provider.capture()`（进而触发 `RichTextSpanHelper.serializeSpans()`），在防抖窗口内连续敲 20 个字只需执行 **0 次中间序列化 + 1 次到期快照**！
   - 同步提供 `flushPendingTypingCommit()` 在显式操作（Undo/Redo、格式按钮、离开页面）前按需立即采样，保证撤销粒度与既有 `testTopBarUndoRedoTextAndRichStyles` 100% 兼容。
5. **C1 待办 Span 局部更新 & MetaBar 减重**：
   - `TodoHelper.applyTodoCompletedSpans(Editable editable, int rangeStart, int rangeEnd)`：将区间扩展到整行边界 `[lineStart, lineEnd]`，仅移除和重建该区间内的 `TodoStrikethroughSpan` / `TodoForegroundColorSpan`（保留全量重载用于加载笔记/粘贴多行）。
   - `updateMetaBar()`：缓存 `mLastMetaCharCount` 和 `mLastMetaTimestampBucket`（分钟级），仅当字数或分钟文本变化时调用 `mMetaText.setText(...)`。
6. **C2 IME Insets 判重**：
   - `UiInsetsHelper.applyEditorRootInsets()` 抽离私有 helper `setPaddingIfChanged(View v, int l, int t, int r, int b)`，四边相等时跳过 `setPadding`；`mBottomContainer` 底部 padding 由单一责任方统一计算设置，消除同一帧内先后写入两个不同值导致的两次 `requestLayout()`。
7. **C5 点阵底纹优化**：
   - `LinedEditText` 懒创建单周期（`dotSpacing x dotSpacing`）小 `Bitmap` + `BitmapShader(TileMode.REPEAT)`，颜色/间距变化时重建，在 `drawDottedPaper()` 中直接用单个 `canvas.drawRect(...)` 绘制可视区域，将每帧 400–600 次抗锯齿 `drawCircle` 降为 1 次 Shader 矩形填充。

---

## 3. Compatibility, Risks & Test Impact

1. **既有测试影响与适配点**：
   - `NotePadActivityTest.testTagBadgesExactFilterAndSearch`：此前直接在 `category_chips_container` 中寻找 `#标签` 胶囊点击；需适配方案 A1（检查右侧标签筛选入口、弹出浮层点击 `#tag`、验证选中胶囊 `#tag ×` 与标题联动及清除筛选）。
   - `NotePadActivityTest.testSearchKeywordHighlightingAndTodoCounting`：检查是否断言高亮 Span 颜色值，若断言旧蓝色需同步更新为纸墨暖黄。
   - `NoteEditorTest.testQuickBarButtonsDefaultNeutralAndLineModeSelectedState`：核对高亮按钮 `"A"` 的默认态与选中态断言，同步补充「打开格式面板点正文移动光标不关面板且按钮随动」以及「关闭面板后恢复软键盘」测试。
   - `NoteEditorTest.testBottomDualBarAndSecondaryPanelsSwitching`：核对点击 `mText` 时的面板行为断言（格式面板保持展开 vs 外观/插入面板收起）。
2. **关键风险与防呆**：
   - `setShowSoftInputOnFocus(false)` 泄漏风险：通过唯一入口 `updateEditorSoftInputPolicy()` 集中管控，并在 `openSecondaryPanel`、`closeSecondaryPanel`、`onPause`、返回键回调中统一调用，杜绝面板关闭后无法拉起软键盘。
   - 搜索防抖与测试同步性：`SearchView.onQueryTextSubmit` 立即取消待执行防抖并同步查询；测试若通过 `setQuery(text, true)` 触发会立刻生效，若 `setQuery(text, false)` 需确认等待/同步机制。
   - `CategoryPickerDialog` 布局宽度与滚动：改纸墨圆角卡片后需确保大量自定义分类时列表区仍可滚动且底部「取消」栏固定可见。
3. **回滚边界**：
   - 4 个 Domain 互相独立，每个 Domain 均有清晰文件归属，出现回归可按文件独立回滚而不影响其他修复项。
