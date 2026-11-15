# 修复多格式叠加在换行与输入替换时失效问题 (PRD)

## Goal

彻底修复编辑器在已有文字末尾开启或同时切换两种及以上富文本格式后，按回车换行或触发软键盘组词替换时格式丢失的问题；同时移除遗留的强制句首首字母自动大写属性，使中英文混合输入保持用户原始大小写。

## Background & Root Cause Evidence

详见根因报告：`.trellis/tasks/11-16-fix-multi-format-newline-loss/research/multi-format-newline-root-cause.md`

1. **软键盘批处理 `onSelectionChanged()` 时序误清空（`NoteEditor.java:384-389, 419-441`）**：
   - `InputConnection.endBatchEdit()` -> `TextView.finishBatchEdit()` 会在 `afterTextChanged()` 将 `mIsTextChanging` 复位为 `false` 之后才触发 `onSelectionChanged()`。
   - 按回车输入 `\n` 时，`afterTextChanged()` 走 `isNewline` 分支跳过了 `applyPendingTypingStyles()`，紧随其后的 `onSelectionChanged()` 执行 `mPendingTypingStyles.clear()`，导致刚开启的多项待输入格式全部被清空。
2. **输入法 `Editable.replace()` 导致新建 `SPAN_EXCLUSIVE_INCLUSIVE` 区间坍缩为零长（`RichTextSpanHelper.java:280, 490-536`）**：
   - 当输入法组词（如 `setComposingText("Ab")`）或句首大写替换对刚建立的单字符区间 `[pos, pos+1)` 执行 `Editable.replace(pos, pos+1, ...)` 时，`SpannableStringBuilder` 会将 `SPAN_EXCLUSIVE_INCLUSIVE`（`SPAN_POINT_POINT`）起止点双双推至替换末尾变成 `[end, end)` 零长度；若 `mPendingTypingStyles` 已清空且未快照恢复被替换区间的活跃样式，后续输入即退化为普通无格式文字。
3. **遗留强制句首自动大写与空行标题挂起缺失（`note_editor.xml:312`, `NoteEditor.java:538-553`）**：
   - `note_editor.xml:312` 使用了过时的 `android:capitalize="sentences"`，导致每次换行输入英文都被强制转为大写首字母；
   - 在换行后的空行点击 `H 标题`（尤其是 `H 标题 + 行内格式` 组合）时，因空行区间长度为 0 未挂起标题状态，随后输入无法自动带上标题样式。

## Requirements

### R1 — 保持待输入格式跨越软键盘批处理、换行与列表续行
- 在 `NoteEditor` 中记录每次文本编辑（含普通输入、`\n` 换行及待办/无序/有序列表自动续行前缀插入）结束后的预期光标位置 `mExpectedCursorAfterEdit`（以及用户显式关闭的继续样式集合 `mDisabledTypingStyles`）。
- 当 `onSelectionChanged(selStart, selEnd)` 仅反映本次编辑推进后的折叠光标位置（`selStart == selEnd && selStart == mExpectedCursorAfterEdit`）时，**严禁清空** `mPendingTypingStyles` 与 `mDisabledTypingStyles`；仅在用户真正移动光标至其他位置或产生非空选区时才清空并重新按光标处现有 Span 同步。
- 在 `toggleCurrentLineTodo()`、`toggleCurrentLineBullet()`、`toggleCurrentLineNumbered()` 调整行首前缀后同样保护 `mPendingTypingStyles` 不被冲掉，并同步刷新格式栏按钮高亮态。

### R2 — 防护软键盘组词/替换导致 `SPAN_EXCLUSIVE_INCLUSIVE` 坍缩与格式切换错乱
- 在 `editorWatcher.beforeTextChanged(s, start, count, after)` 中，当发生文本替换（`count > 0 && after > 0`）时，预先快照被替换区间 `[start, start + count)` 内活跃的行内 `Rich*Span` 类型（排除用户在 `mDisabledTypingStyles` 中已显式关闭的样式）。
- 在 `afterTextChanged(s)` 中，对新插入的非换行文本合并应用 `mPendingTypingStyles` 与被替换区间快照样式，并对 `mDisabledTypingStyles` 中显式关闭的样式截断继承，确保无论同时开启 2 种、3 种或全部格式，抑或从旧格式同时切换为多种新格式，跨换行与输入法 `setComposingText` 组词替换后均稳定生效。
- 支持在空行（或刚按回车后的新行）点击 `H 标题` 时挂起 `TYPE_HEADING`，并在该行输入首个字符时自动挂载 `RichHeadingSpan`（换行后新行默认回到正文，除非在新空行再次开启标题）。

### R3 — 移除换行强制英文首字母自动大写
- 移除 `app/src/main/res/layout/note_editor.xml` 中 `@+id/note` 的过时属性 `android:capitalize="sentences"`，配置标准多行纯文本输入 `android:inputType="textMultiLine"`（保留多行换行与正常输入法拼写能力，不再强制将每行首字母改为大写）。

### R4 — 补充仪器回归测试（Fail-Repro Coverage）
- 在 `NoteEditorTest` 中新增专门的仪器测试方法，精确模拟真实输入法批处理序列（`beginBatchEdit()` -> 插入 `\n` -> `endBatchEdit()` 触发 `onSelectionChanged` -> `setComposingText` / `Editable.replace` 多字符输入）：
  1. 在已有文字后同时开启两种及以上格式（如加粗 + 斜体、加粗 + 下划线 + 高亮、空行标题 + 加粗、列表 + 双格式），换行输入多字符后断言所有叠加 `Rich*Span` 完整覆盖新行文本且正文无大写强制篡改；
  2. 在已有带格式文字末尾同时“关掉旧格式 + 开启两个新格式”并换行输入，断言新行精确应用新格式组合且不残留已关闭的旧格式。

## Out of Scope

- 数据库 Schema、列表页筛选或背景配色逻辑（本任务仅触及编辑器输入态样式状态机、布局输入属性与回归测试）。

## Acceptance Criteria

- [x] **AC1 (R1/R2 - 多格式叠加换行保持)**：在已有文字末尾同时开启任意 2–4 种行内格式（如 `B` + `I`、`B` + `U` + `HL`），无论先打字再换行还是直接按回车换行再输入，新行全部字符均完整保持所选叠加格式。
- [x] **AC2 (R1/R2 - 同时切换新旧格式)**：在已有带格式文字末尾同时关闭原格式并开启两种新格式，换行输入后仅新格式组合生效，不退化为普通字体且不残留旧格式。
- [x] **AC3 (R2 - 组词替换与空行标题组合)**：模拟输入法 `beginBatchEdit`/`endBatchEdit` 与 `Editable.replace(pos, pos+1, "ab")` 组词替换不会导致新建样式区间坍缩；在换行后的空行同时开启 `H 标题 + 行内格式` 输入后，标题与行内样式同时生效。
- [x] **AC4 (R3 - 关闭强制句首大写)**：`note_editor.xml` 已移除 `android:capitalize="sentences"`，换行输入小写英文字母保持小写原样。
- [x] **AC5 (R4 - 质量门禁)**：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 零错误通过，且在线模拟器 `connectedDebugAndroidTest`（57/57）含新增 4 项多格式换行回归测试全部通过。
