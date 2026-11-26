# Implementation Plan: 侧边栏、卡片视觉与编辑器二级菜单重构

## 执行模式与分工

采用 **Swarm 并行编排**（仅使用用户允许的 `gemini-4-neon-high` 与 `gemini-4-hydrogen-high`）：

### Phase A：并行实施（`workspace: "share"`，零重叠文件）

1. **`sidebar-cards` (`gemini-4-neon-high`, `workspace: "share"`)**
   - 升级 `NotePad.java`（新增 `COLOR_MIST_LAVENDER`）与 `CardColorHelper.java`（6 色 `CardTheme`、`RippleDrawable` + `elevation` 卡片背景、协调徽章着色、可视化 3×2 色卡选择对话框）。
   - 修复 `NotebookHubDialog.java`（新增 `getDrawerNotebooks` 默认展示全部 5 个内置分类 + 自定义分类、长按删除防复活持久化、侧边栏新建分类入口；保持 `getMergedNotebooks` 兼容顶部精简胶囊栏）。
   - 升级 `NotesList.java`、`list_options_menu.xml`、`noteslist_item.xml`（单选勾选排序菜单、按卡片配色分组头、新版现代卡片布局与协调徽章、批量改色改用可视化色卡弹窗）。
   - 同步 `NoteCardRenderer.java` 与 `RandomWalkDialog.java` 使用新版 `CardColorHelper` 主题。
   - 更新并扩充 `NotePadActivityTest.java`（保留既有全部测试通过，新增侧边栏内置分类显示/删除不复活及按配色分组头断言）。
   - 在本分支运行 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 通过并汇报。

2. **`editor-menus` (`gemini-4-neon-high`, `workspace: "share"`)**
   - 扩展 `UiInsetsHelper.java`（浅色状态栏配置 `configureLightSystemBars` + `ImeInsetsListener` 精确感知软键盘显隐与净高度）。
   - 扩展 `RichTextSpanHelper.java`（新增 `H2` 副标题、`S` 手控删除线、`clearFormattingInSelectionOrLine`）。
   - 新增 `EditorUndoManager.java`（50 步撤销/重做历史栈、输入防抖、IME `SPAN_COMPOSING` 防护）与 `PaperPatternHelper.java`（无纹/横线/点阵底纹持久化）。
   - 切换 `NoteEditor` 为 `@style/AppTheme.EditorNoActionBar`，重构 `note_editor.xml` 与 `NoteEditor.java`：
     - 浅色一体化自定义顶栏（返回、上一步/下一步撤销重做、分享/完成、更多 `⋮`）；
     - 紧凑元数据行 + 置顶图钉 + 紧凑标签栏；
     - 底部双形态一级栏（未弹键盘悬浮圆角胶囊 / 弹键盘贴键盘通栏）+ 向上段落气泡菜单；
     - 底部二级面板（「格式」「外观」「+ 添加」），锁定实测 IME 高度防跳动；
     - 编辑区同步支持 6 色纸感背景与 3 种信纸底纹。
   - 同步更新与扩充 `NoteEditorTest.java`（保留所有核心富文本/IME/回收站/回滚测试通过，适配新 UI 并新增 Undo/Redo、H2/删除线/清除格式、二级面板切换与信纸底纹测试）。
   - 在本分支运行 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 通过并汇报。

### Phase B：主工作区合入、跨模块统一与审查验证

3. **主会话合入两分支**：合并 `sidebar-cards` 与 `editor-menus` 的变更到主工作区，并将 `NoteEditor` 的外观色卡面板统一对接 `CardColorHelper.getAllThemes()`，保证单一数据源。
4. **`verifier` (`gemini-4-hydrogen-high`, `workspace: "inherit"`)**：
   - 执行全量规格审查（对照 `prd.md`、`design.md`、`.trellis/spec/**` 检查零外部依赖、无硬编码文案、简体中文注释、`focusable=false`、`SPAN_COMPOSING` 隔离、无重复常量、资源引用完整）。
   - 运行 `.\gradlew.bat clean assembleDebug compileDebugAndroidTestSources lintDebug`（若 `adb devices` 有在线设备则加跑 `.\gradlew.bat connectedDebugAndroidTest`）。
   - 发现问题直接反馈修复直至全绿。

### Phase C：规范沉淀与收尾
- 根据本次新增的侧边栏预设分类策略、卡片主题体系与编辑器双形态二级菜单规范，同步更新 `.trellis/spec/`（如 `quality-guidelines.md`）。
- 向用户汇报结果并确认提交与归档。
