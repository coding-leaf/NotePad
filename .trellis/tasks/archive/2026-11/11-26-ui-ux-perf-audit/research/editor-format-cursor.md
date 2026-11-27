# Issue #3 只读调研报告：编辑器格式面板状态与光标/选区同步排查

## 1. 核心结论（直接回答用户疑问）

**并不是实现太难，相反：代码中大约 80% 的“光标跟随 + Span 查询 + 待输入样式状态机”基础设施已经完整实现并配有单元测试。**

用户之所以产生「格式好像不是跟着光标走的」「截图 4 中高亮 A / 标题层级 / 左对齐状态疑是不更新」的体感，根因并不在于没有监听 `onSelectionChanged`，而在于以下 **5 个具体的交互互斥与视觉/边界缺陷**：

1. **交互硬互斥导致“点击正文移动光标 = 立即关掉格式面板”（最主要原因）**：格式面板（`mPanelFormat`）是与软键盘/一级快捷条互斥的“态 3 独占底部面板”。在格式面板展开期间，只要用户点击正文（`mText`）试图把光标移到别的字或行上，`mText.setOnClickListener` 会**立刻关闭格式面板并重新弹出软键盘**（`NoteEditor.java:1081-1089`），用户根本无法在保留格式面板打开的状态下点选正文观察按钮状态随光标跳变；而在软键盘打开（态 2）时，16 个格式按钮全部隐藏在 `GONE` 的 `mPanelFormat` 中，一级条上的「格式」按钮本身固定为未选中态（`NoteEditor.java:1601-1603`）。
2. **「高亮 A」按钮自带永久黄色底块导致视觉误导**：`bindViews()` 中为 `mBtnFormatHighlight` 文本 `"A"` 静态写入了 `new BackgroundColorSpan(0x99FFE082)`（`NoteEditor.java:647-652`），无论按钮 `isSelected()` 为 `true` 还是 `false`，`"A"` 字样背后永远是一块亮黄色高亮；而选中态外框 `#FFF4D9` 与未选中态 `#F5F5F7` 对比度较弱，导致用户误以为「高亮 A」一直卡在激活状态。
3. **标题栏聚焦时未隔离正文选区状态**：打开笔记时默认 `mTitleText.setSelection(...)`（`NoteEditor.java:3018`），且用户在标题栏 `mTitleText` 聚焦时打开「格式」面板，`syncFormatButtonStates()` 仍然无条件读取 `mText.getSelectionStart()/getSelectionEnd()`（`NoteEditor.java:2493-2501`），导致正文旧光标位置的格式状态（例如第一行是小标题）直接亮在面板上。
4. **行内样式右边界粘连与待输入态易被微移清空**：行内 Span 统一使用 `SPAN_EXCLUSIVE_INCLUSIVE`（`RichTextSpanHelper.java:492-494, 721-722`），当折叠光标停在已格式化文本的**右端点**（`start == e`）时 `isStyleActive` 返回 `true`（`RichTextSpanHelper.java:642-644`），停在左端点（`start == s`）返回 `false`；同时在折叠光标预开启 `mPendingTypingStyles` 后，若点击正文偏差哪怕 1 个字符触发 `onSelectionChanged`，就会被 `mPendingTypingStyles.clear()` 清空（`NoteEditor.java:1059-1065`）。
5. **跨行选区与列表状态检测盲区**：跨多行选中均为标题/居中的文本时，`isBlockStyleOnLine` 要求整段 `[lineStart_first, lineEnd_last]` 连续覆盖，但块级 Span 在 `\n` 处被拆断，跨 `\n` 出现间隙导致误判为 `false`（回退显示“正文/左对齐”）；列表/待办状态则只读取 `start` 所在行而忽略跨行 `end`。

---

## 2. 编辑器与格式面板完整架构映射

### 2.1 相关文件清单
- 布局与样式资源：
  - [note_editor.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/note_editor.xml)（正文 `LinedEditText` L283-302；贴键盘一级条 `editor_quick_bar` L321-385；独占二级面板容器 `editor_secondary_panel_container` L388-431；格式面板三行布局 `editor_panel_format` L434-715）
  - [editor_bg_format_tab.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/drawable/editor_bg_format_tab.xml)（第 1 行段落 Tab `state_selected` 背景：`#FFF4D9` vs 透明）
  - [editor_bg_format_cell.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/drawable/editor_bg_format_cell.xml)（第 2/3 行方格按钮 `state_selected` 背景：`#FFF4D9` vs `#F5F5F7`）
  - [text_format_toggle.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/color/text_format_toggle.xml)（文字颜色：`state_selected` `#1A1A1A` vs 默认 `#555B66`）
  - [colors_editor.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/colors_editor.xml)（`editor_cell_bg = #F5F5F7`，`editor_cell_selected_bg = #FFF4D9`）
- 核心业务逻辑：
  - [NoteEditor.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java)（`BottomPanelMode` L131-140；`LinedEditText` L326-425；`wireBottomBarAndPanelActions` L848-1043；`wireEditorWatchersAndSelection` L1048-1243；`openSecondaryPanel`/`closeSecondaryPanel` L1429-1493；`toggleRichStyle`/`syncFormatButtonStates` L2312-2569）
  - [RichTextSpanHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java)（11 种 `Rich*Span` 定义 L145-321；JSON 序列化/反序列化 L398-500；`isBlockStyleOnLine`/`isStyleActive` L570-650；`toggleInlineStyle`/`toggleBlockStyle`/`toggleAlignStyle` L664-870；`stopContinuingSpanAtCursor`/`applyPendingTypingStyles` L1300-1388）
  - [TodoHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/TodoHelper.java)（`☐`/`☑`/`•`/`1. ` 行前缀切换与检测 L43-308，完成态隔离 Span L448-479）
- 现有测试覆盖：
  - [NoteEditorTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java)（L408-483、L713-1100 已有大量多格式切换、回车续行与 IME 组合态输入回归测试）

---

## 3. 关键问题逐项代码实证分析

### 3.1 格式面板并非 `BottomSheetDialog`，而是内联独占式底部容器
- [note_editor.xml#L388-L438](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/note_editor.xml#L388-L438)：格式面板 `editor_panel_format` 位于页面底部的 `editor_secondary_panel_container` 内，并非独立的模态 `BottomSheetDialog` 窗口。
- 但 [NoteEditor.java#L1429-L1474](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L1429-L1474) 的 `openSecondaryPanel(BottomPanelMode.FORMAT)` 将其定义为**“态 3 独占模式”**：
  - 展开面板时立即调用 `hideSoftInput()`（L1473）收起软键盘；
  - `updateBottomChromeVisibility()`（L1559-1612）在 `panelOpen` 为真时隐藏 `editor_quick_bar`（L1582, L1589）；
  - 而在键盘弹起时，`onImeInsetsChanged()`（L732-734）会自动将 `mActivePanel` 重置为 `BottomPanelMode.NONE`。

### 3.2 当前如何计算并显示激活态（`syncFormatButtonStates`）
- 选区监听已在 `LinedEditText` 挂载：
  - [NoteEditor.java#L420-L425](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L420-L425)：`LinedEditText.onSelectionChanged(selStart, selEnd)` 转发给 `mSelectionChangedListener`。
  - [NoteEditor.java#L1049-L1069](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L1049-L1069)：在非文本批处理/非撤销重放期，当 `selStart == selEnd && selStart == mExpectedCursorAfterEdit` 时保留待输入/禁用样式集合并调用 `syncFormatButtonStates()`；否则清空 `mPendingTypingStyles` 与 `mDisabledTypingStyles` 并调用 `syncFormatButtonStates()`。
- 状态计算逻辑位于 [NoteEditor.java#L2493-L2569](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2493-L2569)：
  - **块级段落（H1/H2/H3/QT）与行内样式（B/I/U/S/HL）与居中/右对齐（AC/AR）**：通过 `syncSingleFormatButton()`（L2556-2569）计算：
    - 若折叠光标（`start == end`）且在 `mDisabledTypingStyles` 中，则为 `false`；
    - 否则为 `mPendingTypingStyles.contains(type) || RichTextSpanHelper.isStyleActive(editable, start, end, type)`；
    - 最终调用 `btn.setSelected(active)`，由 `StateListDrawable`（`editor_bg_format_tab` / `editor_bg_format_cell`）切换 `#FFF4D9` 暖黄底与 `#1A1A1A` 字体色。
  - **「正文」与「左对齐」作为反选兜底态**：
    - `mBtnFormatBody.setSelected(!h1Active && !h2Active && !h3Active && !qtActive)`（L2519-2521）
    - `mBtnAlignLeft.setSelected(!alignCenter && !alignRight)`（L2528-2530）
  - **列表与待办**：
    - 直接检查 `TodoHelper.isLineBullet(editable, start)`、`isLineNumbered(editable, start)`、`isLineTodo(editable, start)`（L2532-2550），同步更新面板按钮与一级条 `mBtnBarTodo` / 悬浮胶囊 `mBtnDockTodo`。

### 3.3 为什么实际使用中“不跟着光标走”？五大具体根因

1. **点击正文移动光标会瞬间关掉格式面板（阻塞了所有“点选查看/跟随”操作）**
   - 代码证据：[NoteEditor.java#L1081-L1090](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L1081-L1090)：
     ```java
     mText.setOnClickListener(new View.OnClickListener() {
         @Override
         public void onClick(View v) {
             dismissParagraphPopup();
             if (mActivePanel != BottomPanelMode.NONE) {
                 closeSecondaryPanel(true);
             }
             handleEditorBodyTapForTodo();
         }
     });
     ```
   - 影响：用户打开「格式」面板后，一旦点击正文想把光标移到另一行或另一个词，面板会立即被 `closeSecondaryPanel(true)` 收起并切回软键盘。只有在面板打开前移动光标、或者仅拖拽选区手柄而不触发 `OnClickListener` 时，才能看到同步后的面板状态；而且软键盘打开时，`editor_quick_bar` 中的 `mBtnBarFormat` 被显式置为 `setSelected(false)`（L1601-1603），无法传达当前光标的格式激活信息。

2. **「高亮 A」按钮永远带着黄色底块，无法直观分辨未选中 vs 选中**
   - 代码证据：[NoteEditor.java#L647-L652](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L647-L652)：
     ```java
     if (mBtnFormatHighlight != null) {
         SpannableString hlLabel = new SpannableString(getString(R.string.format_highlight));
         hlLabel.setSpan(new BackgroundColorSpan(0x99FFE082), 0, hlLabel.length(),
                 Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
         mBtnFormatHighlight.setText(hlLabel);
     }
     ```
   - 影响：无论光标所在文字是否高亮，`"A"` 文字本身永远带着 `0x99FFE082` 黄色背景块，加之 `editor_cell_selected_bg`（`#FFF4D9`）与默认 `editor_cell_bg`（`#F5F5F7`）反差偏小，用户在截图 4 中极易认为「高亮 A」一直亮着、不随光标变化。

3. **`mTitleText`（标题框）聚焦时面板仍读取 `mText` 的旧光标**
   - 代码证据：[NoteEditor.java#L3018](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L3018) 与 [NoteEditor.java#L2493-L2501](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2493-L2501)。
   - 影响：当焦点在标题 `mTitleText`（或刚打开笔记 `mText` 尚未聚焦、光标停在索引 `0`）时打开「格式」面板，`syncFormatButtonStates()` 未检查 `mTitleText.hasFocus()`，依然拿 `mText` 的选区（如首行如果是“小标题”）去高亮面板按钮。

4. **Span 边界标志位与 `mPendingTypingStyles` 的微移清除问题**
   - **右边界粘连**：[RichTextSpanHelper.java#L642-L644](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java#L642-L644) 对折叠光标判断 `s < start && start == e && isEndInclusive(flags)` 返回 `true`。由于所有行内 Span 均使用 `SPAN_EXCLUSIVE_INCLUSIVE`，光标落在加粗/高亮词末尾（例如段落末尾）时会显示为激活，而落在词首（`start == s`）时显示为未激活。
   - **预选样式易丢失**：在折叠光标下打开格式面板点亮样式（存入 `mPendingTypingStyles`，[NoteEditor.java#L2361-L2372](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2361-L2372)），如果随后点击正文准备输入且落点偏离原光标至少 1 字符，`onSelectionChanged` 会立即触发 `mPendingTypingStyles.clear()`（L1061），把刚选好的格式清空。

5. **跨行选区的块级/列表状态误判**
   - **块级样式跨 `\n` 间隙误判为未覆盖**：[RichTextSpanHelper.java#L570-L586](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java#L570-L586) 的 `isBlockStyleOnLine` 将选区扩展为整块 `[bounds[0], bounds[1]]` 后直接调用 `isRangeCovered(...)`。然而 `stopHeadingAtNewline`（L1078-1117）和 `applyOrExtendBlockStyleOnEditedLine`（L1159-1202）要求每个段落 Span 在 `\n` 处严格截断（`SPAN_EXCLUSIVE_EXCLUSIVE`）。若用户跨两行同为 `H1` 或 `居中` 的段落进行框选，中间的 `\n` 未被 Span 覆盖，`mergeRanges` 返回 2 段，导致 `isRangeCovered` 返回 `false`，按钮误显示为「正文 / 左对齐」。
   - **列表/待办单点检测**：[NoteEditor.java#L2532-L2534](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2532-L2534) 仅传 `start` 给 `TodoHelper.isLineBullet/Numbered/Todo`，跨行选区不检查 `end` 所在行。

### 3.4 样式存储与“先点格式再打字”工作机制
- **编辑器内表示**：无任何 Markdown 标记字符，全部为继承 Android 原生 Span 的专属标记子类（[RichTextSpanHelper.java#L145-L321](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java#L145-L321)）：
  - 行内（`SPAN_EXCLUSIVE_INCLUSIVE`）：`RichBoldSpan`、`RichItalicSpan`、`RichUnderlineSpan`、`RichStrikethroughSpan`、`RichHighlightSpan`；
  - 段落块级（`SPAN_EXCLUSIVE_EXCLUSIVE`，互斥）：`RichHeadingSpan`（1.28x + 伪粗体）、`RichSubheadingSpan`（1.14x + 伪粗体）、`RichSmallHeadingSpan`（1.06x + 伪粗体）、`RichQuoteSpan`（3dp 竖线 + 12dp 缩进 + 灰字）；
  - 段落对齐（`SPAN_EXCLUSIVE_EXCLUSIVE`，互斥）：`RichAlignCenterSpan`、`RichAlignRightSpan`（左对齐 = 无 Span）；
  - 列表/待办（[TodoHelper.java#L43-L75](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/TodoHelper.java#L43-L75)）：行首文本前缀 `"☐ "` / `"☑ "` / `"• "` / `"N. "`，已完成待办叠加 `TodoStrikethroughSpan` 与 `TodoForegroundColorSpan`。
- **持久化**：[RichTextSpanHelper.java#L398-L500](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java#L398-L500) 通过 `serializeSpans()` / `applySpans()` 将非组合态（过滤 `SPAN_COMPOSING`）Span 合并区间后序列化为紧凑 JSON（`[{"s":0,"e":5,"t":"B"}]`）存入数据库 `style_spans` 列。
- **先切换格式再输入新字符**：
  - 折叠光标下开启格式 -> 记录至 `mPendingTypingStyles`；关闭延续格式 -> 记录至 `mDisabledTypingStyles` 并调用 `stopContinuingSpanAtCursor()` 截断/拆分已有 Span（[NoteEditor.java#L2361-L2372](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2361-L2372)）；
  - 后续输入时在 `editorWatcher.afterTextChanged()`（[NoteEditor.java#L1155-L1240](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L1155-L1240)）中：先结合 `mPreservedReplaceStyles`（解决输入法 `Editable.replace` 导致零长度 Span 坍缩的问题）调用 `applyPendingTypingStyles()` 绑定样式，再剥离 `mDisabledTypingStyles`，换行时截断标题/对齐、非换行时延伸块级样式，最后记录 `mExpectedCursorAfterEdit` 并刷新按钮态。

---

## 4. 改造成本与技术难度评估

### 4.1 客观难度评估：**低到中等（约 0.5 ~ 1 人日），风险可控**
不需要重写富文本内核或替换 `EditText`。底层 `RichTextSpanHelper`、`LinedEditText.onSelectionChanged` 与 `NoteEditorTest` 回归体系都已完备，真正需要改造的是**面板与正文点击的交互冲突**以及**几处视觉/边界判断修复**。

### 4.2 建议改进路径与关键技术细节

| 改造项 | 改动位置 | 关键技术细节 / 注意事项 | 预估工作量 |
| :--- | :--- | :--- | :--- |
| **1. 允许在格式面板展开时点选/移动正文光标而不关面板** | [NoteEditor.java#L1081-L1089](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L1081-L1089)、`openSecondaryPanel` / `closeSecondaryPanel` | **核心陷阱提示**：仅移除 `mText.setOnClickListener` 中的 `closeSecondaryPanel(true)` 是不够的！因为原生 `EditText.onTouchEvent()` 在点击正文时会自动调起软键盘，从而触发 `onImeInsetsChanged(imeVisible=true)`（L732-734）并把二级面板顶掉。<br>**正确做法**（本项目 `minSdk = 23` 支持）：在 `mActivePanel == BottomPanelMode.FORMAT`（或任意二级面板展开）时调用 `mText.setShowSoftInputOnFocus(false)`，允许用户自由点击正文移动光标/拖选文字，格式面板实时同步按钮高亮而不弹出键盘；当用户点击面板关闭按钮 `X`、点击返回键、或需要打字（例如点击“收起面板并呼出键盘”入口或双击正文）时恢复 `setShowSoftInputOnFocus(true)` 并弹出 IME。 | 0.3 ~ 0.5 天 |
| **2. 修复「高亮 A」默认显黄视觉误导** | [NoteEditor.java#L647-L652](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L647-L652)、[colors_editor.xml#L22-L24](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/colors_editor.xml#L22-L24) | 移除静态写死的 `0x99FFE082` 全黄底块（或仅在 `isSelected()` 为 `true` 时显示高亮色块/底线），并适当增强 `editor_cell_selected_bg`（如深一档暖黄/描边）与 `#F5F5F7` 的区分度，使选中/未选中一目了然。 | 0.1 天 |
| **3. 隔离标题框聚焦时的格式状态** | [NoteEditor.java#L2493-L2569](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2493-L2569) | 在 `syncFormatButtonStates()` 开头判断若 `mTitleText != null && mTitleText.hasFocus()`，将正文格式/列表/对齐按钮统一复位为未激活（或禁用点击），避免拿 `mText` 残留光标的状态误标到当前处于标题的编辑会话上。 | 0.1 天 |
| **4. 修复跨行选区块级样式与列表判断** | [RichTextSpanHelper.java#L570-L586](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java#L570-L586)、[NoteEditor.java#L2532-L2534](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java#L2532-L2534) | `isBlockStyleOnLine()` 改为逐行检查（跳过 `\n` 字符与空行，或要求非空行均被覆盖），避免跨两行同为 `H1` / `居中` 时因 `\n` 间隙误判为 `false`；待办/列表同理检查选区覆盖的所有非空行。 | 0.2 天 |
| **5. 测试验证** | [NoteEditorTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java) | 补充测试用例：打开格式面板后点击正文不同格式行时，面板保持展开、软键盘不弹出、格式按钮随光标位置实时切换高亮。 | 0.2 天 |

### 4.3 风险点提示
- **选区与键盘协同**：使用 `setShowSoftInputOnFocus(false)` 后，必须确保在所有退出格式面板的路径（点击关闭 `X`、系统返回键、切换到“外观/添加”再关闭、切回输入态）都恢复 `mText.setShowSoftInputOnFocus(true)`，否则用户关闭格式面板后再点正文会拉不起键盘。
- **AndroidTextView 选中态一致性**：需核对现有 [NoteEditorTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java) 中对 `btn_*` 的 `isSelected()` 及文字色/背景色断言（如 L1071-1097 校验 `#555B66` / `#1A1A1A` 与 `StateListDrawable`），改动视觉态时需保持断言契约同步更新。

---

## 5. 已检索的 `.trellis/spec/` 文档路径清单
- `.trellis/spec/guides/index.md`
- `.trellis/spec/backend/index.md`
