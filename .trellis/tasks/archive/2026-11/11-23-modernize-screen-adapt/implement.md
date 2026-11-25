# 实施计划（implement.md）

## 1. 推荐 Phase 2 执行编排
- **推荐编排方式**：**原生 `Swarm`**（多角色并行协同，精准锁定用户指定的 **`gemini-4-hydrogen-high`** 模型）。
- **为什么选择 Swarm**：
  1. 任务天然可拆分为**严格文件互斥**的并行工作流：SDK/屏幕适配 UI 改造 vs 11 个稳定核心数据/工具类的全量中文 Javadoc 规范化，并行推进可显著提速且零合并冲突；
  2. `Swarm` 可直接指定精确模型 `gemini-4-hydrogen-high`（`invoke_subagent` 的枚举不支持直接选择 Hydrogen High）；
  3. 需要独立 Verifier 在代码合入后执行离线全量门禁 + 在线 `emulator-5554`（Android 16, 1080×2400）实机仪器测试与竖屏/横屏/弹窗/软键盘截图核验。

### Swarm 角色分工（全部使用 `gemini-4-hydrogen-high`）
1. **`sdk-ui-worker`**（`workspace: "share"`）：
   - 负责 Step 1–Step 4：Gradle/SDK/Manifest 升级、自适应图标、主题/尺寸/布局资源改造、新增 `util/UiInsetsHelper.java`，以及 10 个 UI/交互相关 Java 类（`NotesList`、`NoteEditor`、`TitleEditor`、`BatchActionBarView`、`NotebookHubDialog`、`InsightsHeatmapDialog`、`RandomWalkDialog`、`HeatmapView`、`CardColorHelper`、`UiInsetsHelper`）的屏幕适配、过时 API 清理与完整中文注释。
2. **`docs-comment-worker`**（`workspace: "share"`）：
   - 负责 Step 5：对其余 11 个稳定核心类（`NotePad`、`NotePadProvider`、`NotesLiveFolder`、`BackupRestoreHelper`、`NoteStatsHelper`、`NoteCardRenderer`、`NoteShareHelper`、`RichTextSpanHelper`、`SearchHighlightHelper`、`TagHelper`、`TodoHelper`）执行纯中文 Javadoc 与关键逻辑中文注释规范化（严格零业务逻辑变更，仅按需清理无副作用命名/魔法值注释），确保每个类、方法、参数与返回值一目了然。
3. **`verifier`**（`workspace: "inherit"`，待前两路合入主工作区后启动）：
   - 负责 Step 6：执行全量离线门禁、在线模拟器 `connectedDebugAndroidTest` 回归、竖屏/横屏/IME/弹窗实机截图验收与 spec/diff 质量审查。

## 2. 有序实施清单

### Step 1：SDK 基线、测试库兼容与 Manifest 升级（`sdk-ui-worker`）
- [ ] 更新 `app/build.gradle`：`compileSdk 37`（实测 `android-37.0` 语法）、`minSdk 23`、`targetSdk 36`、声明 `useLibrary 'android.test.runner'/'base'/'mock'`、配置 UTF-8 编译选项、清理 `--bypass-low-target-sdk-block` 与过时 `buildToolsVersion "23.0.1"`，保持零外部依赖。
- [ ] 更新 `app/src/main/AndroidManifest.xml`：四大 Activity 补齐 `android:exported="true"`；`NoteEditor` 补齐 `windowSoftInputMode="adjustResize|stateHidden"` 与 `configChanges="keyboardHidden|orientation|screenSize|smallestScreenSize|screenLayout"`；`TitleEditor` 切换 `@style/AppDialogTheme`；`<application>` 补齐 `supportsRtl`、`resizeableActivity` 与自适应图标。
- [ ] 立即执行 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources` 验证 SDK 37 + JUnit 3 编译畅通（Fail-Fast 基线验证）。

### Step 2：自适应图标、现代主题、尺寸与布局资源现代化（`sdk-ui-worker`）
- [ ] 新增自适应桌面图标资源（`mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml` 及矢量前景/背景/单色 drawable，并保留低版本兼容图标避免缺省资源问题）。
- [ ] 更新 `res/values/styles.xml`（新增 `AppDialogTheme`）、新增 `res/values-v28/styles.xml`（`shortEdges` 刘海屏模式）、新增 `res/values/dimens.xml` 与 `res/values-sw600dp/dimens.xml`、按需补充 `colors.xml` / `strings.xml`。
- [ ] 改造 4 个主布局 XML：
  - `notes_list.xml`：提升 `btn_notebook_hub` 至 `48dp` 热区、顶部栏高度适配、`ListView` `clipToPadding="false"`、宽屏水平留白。
  - `noteslist_item.xml`：提升 `btn_item_pin` 至 `48dp` 触控热区。
  - `note_editor.xml`：提升 `btn_add_tag` 与 10 个格式按钮高度/热区与字号，优化横向工具栏与编辑区间距。
  - `title_editor.xml`：移除过时 `dip`/`ems="25"`/`autoText`/`capitalize`，改用现代 Material 对话框排版与 `48dp` 确认按钮。

### Step 3：`UiInsetsHelper` 与 UI 页面/弹窗适配 + 过时 API 清理（`sdk-ui-worker`）
- [ ] 新增 `util/UiInsetsHelper.java`：统一封装 `dpToPx`、`configureModernSystemBars`、`applyRootInsets`（支持 `systemBars | displayCutout | ime`）、`applyBottomMarginInset`、`applyBottomPaddingInset`、`applyResponsiveDialogWindow`。
- [ ] 接入 `NotesList.java`、`NoteEditor.java`、`TitleEditor.java`：
  - 接入 Edge-to-Edge 系统栏、挖孔屏、底部安全区与 IME 软键盘避让；
  - 替换 `setBackgroundDrawable` -> `setBackground`；
  - 将 `managedQuery` 与 `Cursor.requery` 替换为安全 `ContentResolver.query` 生命周期管理（保持字段名与行为完全兼容）。
- [ ] 改造 `BatchActionBarView.java`、`NotebookHubDialog.java`、`InsightsHeatmapDialog.java`、`RandomWalkDialog.java`、`HeatmapView.java`、`CardColorHelper.java`：
  - 统一通过 `UiInsetsHelper` 计算响应式弹窗宽高（防横屏/平板拉伸与裁切）、提升按钮热区与横屏滚动支持；
  - 修复 `HeatmapView` 高字体缩放截断并将硬编码星期文本迁入 `strings.xml`；
  - 全部 10 个文件（含新增 `UiInsetsHelper`）完成清晰中文类/方法/参数/返回值注释。

### Step 4：其余 11 个稳定核心类的全仓中文注释规范化（`docs-comment-worker`）
- [ ] 逐一检查并完善 `NotePad.java`、`NotePadProvider.java`、`NotesLiveFolder.java`、`BackupRestoreHelper.java`、`NoteStatsHelper.java`、`NoteCardRenderer.java`、`NoteShareHelper.java`、`RichTextSpanHelper.java`、`SearchHighlightHelper.java`、`TagHelper.java`、`TodoHelper.java` 的中文类说明、方法 Javadoc（含 `@param` / `@return`）与关键行内注释。
- [ ] 严格验证零逻辑变更，所有文件 UTF-8 无乱码，命名清晰。

### Step 5：合入主工作区与全量验证（主协调者 + `verifier`）
- [ ] 将 `sdk-ui-worker` 与 `docs-comment-worker` 的 `share` 分支改动无冲突合入主工作区。
- [ ] 执行全量离线门禁与在线仪器测试：
  ```powershell
  .\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug
  .\gradlew.bat connectedDebugAndroidTest
  ```
- [ ] 在 `emulator-5554`（Android 16, 1080×2400）实际拉起应用并验证竖屏、横屏、软键盘弹出、多选批量栏及各弹窗截图，若发现任何 Edge-to-Edge 遮挡或排版问题立即修复闭环。
- [ ] 检查全仓 22 个主 Java 文件的中文注释完整度、规范合规性与 `git diff` 干净度。

### Step 6：Phase 3 文档沉淀与收尾（主协调者）
- [ ] 使用 `trellis-update-spec` 将新的纯 Platform SDK 基线（`minSdk 23`/`targetSdk 36`/`compileSdk 37`）、Edge-to-Edge/WindowInsets 适配模式与中文注释规范沉淀至 `.trellis/spec/backend/`。
- [ ] 向用户汇报完整验证结果，等待用户确认后执行 `git commit` 与 `/trellis-finish-work`。

## 3. 风险文件与回滚点
- 高关注文件：`app/build.gradle`、`AndroidManifest.xml`、`NotesList.java`、`NoteEditor.java`、`TitleEditor.java`、`util/UiInsetsHelper.java`。
- 禁止修改与本次无关的脏工作区文件（如 `.agent/**`、`.trellis/workflow.md`、`docs/`）。
- 两个并行 Worker 严格文件互斥，合入前各在其 `share` 工作区完成编译自检。
