# 修复编辑器快捷栏待办、分割线、长图按钮常亮问题 (PRD)

## Goal

消除编辑器快捷工具栏右侧 `☐ 待办`、`── 分割`、`🖼 长图` 三个按钮视觉上“永久常亮（蓝底蓝字）”的不一致问题，使整个 `editor_quick_bar` 的视觉语义完全统一：仅当前光标/选区实际激活的格式或列表/待办模式高亮为蓝色，未激活开关与一次性动作按钮保持清爽中性白底灰框。

## Root Cause Evidence

- 在 `app/src/main/res/layout/note_editor.xml:249-294` 中：
  - 新增的 7 个富文本/列表按钮（`btn_format_heading` ~ `btn_format_number`）均使用了 `@drawable/bg_format_toggle`（默认未选中为白底 `#FFFFFF` + 浅灰框 `#E2E8F0` + 深灰字 `#334155`；仅在 `android:state_selected="true"` 时才变为浅蓝底 `#DBEAFE` + 蓝框 `#2563EB`）。
  - 而原有的 3 个按钮（`btn_todo_toggle`、`btn_quick_divider`、`btn_quick_image`）仍遗留使用了旧版胶囊背景 `@drawable/bg_category_chip`（固定浅蓝填充 + 蓝色描边），且 `btn_todo_toggle` 与 `btn_quick_image` 硬编码了蓝色粗体字 `android:textColor="#2563EB"` + `textStyle="bold"`，与左侧按钮的“选中激活态”撞色，导致视觉上看起来一直处于开启常亮状态。
- 同时 `NoteEditor.syncFormatButtonStates()` 目前仅同步了 `H`/`B`/`I`/`U`/`高亮` 5 个按钮的 `selected` 状态，尚未同步 `• 列表`、`1. 编号`、`☐ 待办` 三个行首模式按钮在当前光标行处于对应列表/待办模式时的选中态。

## Requirements

### R1 — 统一快捷栏全部按钮的未选中/选中/按下视觉样式
- 新增文字颜色状态选择器 `app/src/main/res/color/text_format_toggle.xml`：`state_selected="true"` 时使用 `#2563EB`（品牌激活蓝），默认状态使用 `#334155`（中性深灰）。
- 将 `note_editor.xml` 中 `editor_quick_bar` 内全部 10 个按钮统一使用 `android:background="@drawable/bg_format_toggle"` 与 `android:textColor="@color/text_format_toggle"`，移除 `btn_todo_toggle`、`btn_quick_divider`、`btn_quick_image` 上遗留的 `@drawable/bg_category_chip` 与硬编码 `#2563EB` 蓝字，使其默认均呈现未常亮的清爽白底灰框外观。

### R2 — 同步列表与待办行模式的真实选中高亮态
- 在 `TodoHelper`（或 `NoteEditor`）中提供轻量行前缀检测辅助方法（判断光标所在行是否以 `• `、`^\d+\. ` 或 `☐ `/`☑ ` 开头）。
- 在 `NoteEditor.syncFormatButtonStates()` 中同步更新 `btn_format_bullet`、`btn_format_number`、`btn_todo_toggle` 的 `setSelected(...)` 状态：仅当光标位于对应列表行或待办行时高亮对应按钮，普通文本行保持未选中；`btn_quick_divider` 与 `btn_quick_image` 作为纯触发动作按钮始终保持 `selected=false`（点击时仅呈现 `state_pressed` 按压反馈）。

### R3 — 仪器测试覆盖
- 在 `NoteEditorTest` 中补充断言：默认普通文本行下 `btn_todo_toggle`、`btn_format_bullet`、`btn_format_number`、`btn_quick_divider`、`btn_quick_image` 均处于 `!isSelected()` 未常亮状态；切换为待办行/无序列表行/有序列表行时对应单个按钮变为 `isSelected() == true`，退出或切到其他模式时自动取消选中。

## Acceptance Criteria

- [x] **AC1 (R1 - 消除假常亮)**：进入编辑器或光标位于普通段落时，快捷栏全部 10 个按钮（含 `☐ 待办`、`── 分割`、`🖼 长图`）均呈未激活白底灰框深灰字样式，不再出现常亮蓝底蓝字。
- [x] **AC2 (R2 - 行模式真实高亮同步)**：光标位于 `☐ `/`☑ ` 待办行、`• ` 无序列表行、`1. ` 有序列表行时，对应的 `☐ 待办` / `• 列表` / `1. 编号` 按钮准确亮起蓝色选中态，切回普通行或互切模式时准确更新；`── 分割` 与 `🖼 长图` 永不常亮。
- [x] **AC3 (R3 - 质量门禁)**：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 零错误通过，且在线模拟器 `connectedDebugAndroidTest`（58/58）全量通过。
