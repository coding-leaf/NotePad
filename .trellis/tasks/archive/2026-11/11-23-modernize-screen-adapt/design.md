# 技术设计文档（design.md）：非破坏性现代化改造与新手机屏幕适配

## 1. 架构原则与边界
- **严守非破坏性边界**：保持纯 Android Platform SDK（Java + XML，零 AndroidX/第三方依赖），保留 `NotePad`、`NotePadProvider`、`NotesList`、`NoteEditor`、`TitleEditor`、`NotesLiveFolder` 以及 `data/`、`util/`、`widget/` 既有包与职责划分。
- **KISS 原则**：不引入过度封装框架或抽象基类体系；仅新增 1 个极简无状态工具类 `util/UiInsetsHelper.java`，收口重复的 `dp` 换算、Edge-to-Edge `WindowInsets`/`DisplayCutout`/IME 适配与响应式弹窗尺寸计算。
- **版本安全（`minSdk 23`, `targetSdk 36`, `compileSdk 37`）**：所有 API 28/30/35+ 新 API（`DisplayCutout`、`WindowInsets.Type`、`WindowInsetsController`、`WindowMetrics`）均在 `UiInsetsHelper` 内部做 `Build.VERSION.SDK_INT` 安全分层，避免在业务 Activity 散落版本判断。

## 2. SDK、Gradle 与 Manifest 升级设计

### 2.1 `app/build.gradle`
- **Compile / Min / Target SDK**：
  - 本地 SDK 仅安装了 `platforms/android-37.0`（`AndroidVersion.ApiLevel=37.0`, `IsBaseSdk=true`）与 `build-tools/35.0.0`、`36.0.0`。
  - 升级配置为：`compileSdk 37`（若 AGP 8.13.2 对 `android-37.0` 目录要求显式 minor 版本，回退使用 `compileSdk { version = release(37) { minorApiLevel = 0 } }` 并实测验证）、`minSdk 23`、`targetSdk 36`；移除过时的 `buildToolsVersion "23.0.1"`（交由 AGP 自动匹配本机 `35.0.0`/`36.0.0`）。
  - 显式声明 JUnit 3 可选库，确保 `app/src/androidTest/` 4 套仪器测试无缝编译与运行：
    ```groovy
    useLibrary 'android.test.runner'
    useLibrary 'android.test.base'
    useLibrary 'android.test.mock'
    ```
  - 移除 `--bypass-low-target-sdk-block`（保留 `installOptions '-r'` 即可），因为 `targetSdk 36` 已满足 Android 16 原生安装要求。
  - 保持零 `dependencies {}` 外部依赖。

### 2.2 `AndroidManifest.xml`
- `<application>`：
  - 更新 `android:icon="@mipmap/ic_launcher"`、`android:roundIcon="@mipmap/ic_launcher_round"`。
  - 增加 `android:supportsRtl="true"`、`android:resizeableActivity="true"`。
  - 如运行期 `targetSdk 36` 需要 `android.test.runner` 声明，在测试或 manifest 按实测最小需要配置。
- 四大 Activity 显式声明 `android:exported="true"`（均含外部可调用 `<intent-filter>`，且 `androidTest` 会通过 Intent 直接启动）：
  - `NotesList`：`android:exported="true"`
  - `NoteEditor`：`android:exported="true"`，`android:windowSoftInputMode="adjustResize|stateHidden"`，`android:configChanges="keyboardHidden|orientation|screenSize|smallestScreenSize|screenLayout"`
  - `TitleEditor`：`android:exported="true"`，`android:theme="@style/AppDialogTheme"`
  - `NotesLiveFolder`：`android:exported="true"`
- 清理 `<manifest package="...">` 与 `app/build.gradle` `namespace` 重复声明导致的 AGP 警告（若 Lint 提示则移除 manifest `package` 属性，或保留兼容校验）。

## 3. 核心屏幕适配设计（`util/UiInsetsHelper.java`）

### 3.1 工具类职责与公开 API（KISS 单一入口）
新增 `app/src/main/java/com/example/android/notepad/util/UiInsetsHelper.java`（全部静态方法，完整中文 Javadoc）：
1. `int dpToPx(Context context, float dp)`：替代散落 15+ 处的 `density` 换算。
2. `void configureModernSystemBars(Activity activity)`：
   - 配置浅色底部导航栏图标（API 30+ 通过 `WindowInsetsController.setSystemBarsAppearance(APPEARANCE_LIGHT_NAVIGATION_BARS, ...)`；API 26–29 通过 `SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR`）；
   - 配置深蓝顶部状态栏区域的浅色（白色）状态栏图标（清除 `APPEARANCE_LIGHT_STATUS_BARS`）；
   - API 28+ 兜底确认 `layoutInDisplayCutoutMode`；
   - Android 15/16（API 35+）强制 Edge-to-Edge 下，确保 `DecorView` / `ActionBar` 顶部安全区呈现 `#1D4ED8`（`@color/primary_dark`）与蓝色 ActionBar 无缝衔接，避免状态栏文字与 ActionBar 重叠或出现白条。
3. `void applyRootInsets(View rootView, boolean applyTop, boolean applyBottom, boolean applyHorizontal, boolean includeIme)`：
   - 记录视图初始 padding（通过 `View.getTag` 或局部基准值避免重复叠加！这是经典坑点：多次 `onApplyWindowInsets` 回调绝不能累加 padding）；
   - API 30+ 使用 `insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())`，若 `includeIme=true` 则底部取 `Math.max(systemBars.bottom, ime.bottom)`；
   - API 28–29 使用 `getSystemWindowInset*()` 与 `DisplayCutout.getSafeInset*()` 取最大值；
   - API 23–27 使用 `getSystemWindowInset*()`；
   - 回调后调用 `requestApplyInsets()` 触发首次分发。
4. `void applyBottomMarginInset(View view)`：
   - 专用于 `fab_add`、底部悬浮胶囊 `BatchActionBarView` 等位于屏幕底部的浮动控件——在初始 `bottomMargin` 基础上动态加上系统底部导航栏高度（以及横屏侧边系统栏/挖孔 horizontal margin），确保绝不被手势条遮挡。
5. `void applyBottomPaddingInset(View view)`：
   - 专用于 `ListView` 等滚动容器（配合 `clipToPadding="false"`），使列表可以流畅滚动至手势导航条后方同时最后一项卡片仍能完整露在安全区内。
6. `void applyResponsiveDialogWindow(Dialog dialog, float widthFraction, int maxWidthDp, float maxHeightFraction)`：
   - API 30+ 通过 `WindowManager.getCurrentWindowMetrics()` 获取扣除系统栏后的可用宽高；API 23–29 通过 `DisplayMetrics`；
   - 宽度取 `min(availableWidth * widthFraction, dpToPx(maxWidthDp))`；高度按内容自适应且不超过 `availableHeight * maxHeightFraction`（或由布局 `ScrollView` / `ListView` 内部滚动），解决横屏/平板弹窗过宽或裁切问题。
7. `int getSafeViewportHeightPx(Context context)` / `int getSafeViewportWidthPx(Context context)`：供需要计算内容最大高度的对话框使用。

### 3.2 各页面 Edge-to-Edge 与布局适配策略
- **Android 15/16（API 35+）Platform ActionBar + Edge-to-Edge 处理**：
  - 在 `Theme.Material.Light.DarkActionBar` 下，API 35+ 开启 Edge-to-Edge 后，系统不再自动为窗口预留状态栏和导航栏空间。
  - **关键设计**：在 `NotesList` 与 `NoteEditor` 的 `onCreate` 中调用 `UiInsetsHelper.configureModernSystemBars(this)`：
    - 顶部：给 `DecorView` 的 ActionBar 宿主（或内容区上方状态栏背景保护）正确应用顶部系统栏 inset，使 `#1D4ED8` 延伸至状态栏区域、ActionBar 完整位于状态栏下方，既不遮挡状态栏也不出现断裂缝隙；
    - 水平方向：在横屏刘海/挖孔屏与三键导航栏在侧边时，对内容容器应用左右 `systemBars | displayCutout` inset，避免内容贴进挖孔区；
    - 底部：`NotesList` 的 `ListView` 应用底部 padding inset（`clipToPadding="false"`），`fab_add` 与 `batch_action_bar` 应用底部 margin inset；`NoteEditor` 根容器应用 `includeIme = true` 的底部 inset，确保软键盘弹出时编辑区与底部留白自动顶起不遮挡光标。
  - **实测验证机制**：在实现阶段直接安装到在线 `emulator-5554`（Android 16, 1080×2400），分别在竖屏、横屏、弹出软键盘、打开多选栏、打开各弹窗状态下截图检查，确保零遮挡、零双倍留白。

### 3.3 触控热区（48dp）与大屏/横屏排版
- 新增 `app/src/main/res/values/dimens.xml` 与 `app/src/main/res/values-sw600dp/dimens.xml`：
  - 定义 `touch_target_min = 48dp`、`page_horizontal_padding`（默认 `12dp` / `sw600dp` 下适当增大以居中控制阅读行宽）、`editor_horizontal_padding`、`dialog_max_width = 520dp`、`dialog_card_padding` 等语义尺寸。
- 修复过小触控热区（保持视觉精致，增大可点击范围）：
  - `notes_list.xml`：`btn_notebook_hub` 改为 `48dp × 48dp`（图标保持合适 padding），顶部导航栏高度相应调整为 `56dp`（`minHeight="56dp"`）。
  - `noteslist_item.xml`：`btn_item_pin` 改为 `48dp × 48dp`（通过合理 padding 保持图标视觉大小优雅，同时极大提升单手点击成功率）。
  - `note_editor.xml`：`btn_add_tag` 与 10 个富文本格式按钮（`btn_format_*`）最小高度提升至 `40dp`–`48dp`、格式栏容器高度提升至 `48dp`（按钮 `minWidth="44dp"`/`minHeight="44dp"`~`48dp`，字号提升至 `13sp`–`14sp` 提升清晰度）。
  - `BatchActionBarView.java`：操作按钮增加 `minHeight="48dp"` 与合理水平 padding。
  - `NotebookHubDialog`、`InsightsHeatmapDialog`、`RandomWalkDialog`：关闭按钮与主要操作按钮触控区域提升至 `44dp`–`48dp`，弹窗外层支持横屏滚动防止小高度裁切。

### 3.4 自适应图标与 `TitleEditor` 现代化
- **自适应图标**：
  - 新增 `res/mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml`（引用 `@drawable/ic_launcher_background`、`@drawable/ic_launcher_foreground`、`@drawable/ic_launcher_monochrome`），以干净的现代蓝色笔记本矢量风格绘制；
  - 同时在 `res/mipmap-mdpi`~`xxxhdpi` 或 `res/drawable/ic_launcher_legacy.xml`（API 23-25 兼容）保证 `minSdk 23` 构建与显示无缺省资源警告（API 23 支持 VectorDrawable 或配合已有 PNG 兜底，实测 Lint 零报错）。
- **`TitleEditor` 与 `styles.xml`**：
  - `styles.xml` 新增 `AppDialogTheme`（`parent="@android:style/Theme.Material.Light.Dialog"`，统一 `colorPrimary`、`colorAccent`）；
  - 新增 `res/values-v28/styles.xml` 配置 `android:windowLayoutInDisplayCutoutMode="shortEdges"`；
  - 更新 `title_editor.xml`：移除过时 `dip`/`ems="25"`/`autoText`/`capitalize`，改用 `match_parent` + `minWidth="280dp"` + `inputType="textCapSentences|textAutoCorrect"` + `minHeight="48dp"` 按钮，视觉与主界面和谐一致。

### 3.5 过时 API 清理（非破坏性）
- 全仓替换 `setBackgroundDrawable(...)` -> `setBackground(...)`（`minSdk 23` 原生可用，无任何兼容风险）。
- `NoteEditor.java` 与 `TitleEditor.java`：
  - 将 `managedQuery(...)` 替换为 `getContentResolver().query(...)`，并在 `onDestroy()` 中安全关闭不再使用的 `Cursor`（注意：`NoteEditor` 和 `TitleEditor` 的 `onResume()` / `onPause()` 以及 `NoteEditorTest` / `TitleEditorTest` 可能依赖重新查询刷新数据，将 `mCursor.requery()` 改为安全的私有 `reloadCursor()` 方法：关闭旧 cursor 后重新 `query()` 并恢复 `moveToFirst()`，零行为回归且彻底消除 API 11 弃用警告）。
  - 注意检查 `NotePadActivityTest` / `NoteEditorTest` / `TitleEditorTest` 是否反射或直接依赖任何字段名——保留 `mCursor`、`mText`、`mUri`、`mState` 等包级/成员字段名称完全不变！

## 4. 全仓 21 个 Java 文件中文注释与命名规范策略
- **注释标准（一目了然）**：
  - **类头 Javadoc**：说明类职责、所属层级、核心交互/数据流。
  - **方法 Javadoc**：每个 `public` / `protected` / 包级方法及核心 `private` 方法，用简体中文写明：做什么、`@param` 每个参数的含义与边界、`@return` 返回值语义（若为 `void` 则省略 `@return`）。
  - **关键行内注释**：对数据库查询条件、Span 拆分边界、WindowInsets 计算、防重复保存、测试契约约束等关键逻辑配精简中文说明；不写废话注释（如 `i++ // i加1`）。
- **命名与结构红线**：
  - 不修改任何对外公开类名、包名、`NotePad` 契约常量名、XML 中测试引用的 `android:id`（如 `R.id.note`、`R.id.title`、`R.id.ok`、`R.id.fab_add` 等）、以及被 `androidTest` 引用的包级字段/方法签名。
  - 仅在私有局部变量或新增方法/资源中统一清晰语义命名。
- **全仓 21 + 1 个文件分组清单**（便于 Swarm 并行零冲突分工）：
  - **UI 与屏幕适配改造组（改动逻辑 + 中文注释同步完成）**：
    1. `util/UiInsetsHelper.java`（新增）
    2. `NotesList.java`
    3. `NoteEditor.java`
    4. `TitleEditor.java`
    5. `widget/BatchActionBarView.java`
    6. `widget/NotebookHubDialog.java`
    7. `widget/InsightsHeatmapDialog.java`
    8. `widget/RandomWalkDialog.java`
    9. `widget/HeatmapView.java`（顺带修复高 `fontScale` 左侧标签截断 + 清理硬编码文本到 `strings.xml` + 中文注释）
    10. `util/CardColorHelper.java`（替换 `setBackgroundDrawable` + 中文注释）
  - **核心数据与工具类中文注释规范组（纯注释与轻量整洁化，零行为变更）**：
    11. `NotePad.java`
    12. `NotePadProvider.java`
    13. `NotesLiveFolder.java`
    14. `data/BackupRestoreHelper.java`
    15. `data/NoteStatsHelper.java`
    16. `util/NoteCardRenderer.java`
    17. `util/NoteShareHelper.java`
    18. `util/RichTextSpanHelper.java`
    19. `util/SearchHighlightHelper.java`
    20. `util/TagHelper.java`
    21. `util/TodoHelper.java`

## 5. 风险与回滚策略
- **风险 1：`compileSdk 37`（目录名 `android-37.0`）与 AGP 8.13.2 的 DSL 语法适配**。
  - *缓解*：作为实施第 1 步优先验证 `.\gradlew.bat assembleDebug compileDebugAndroidTestSources`，若 `compileSdkVersion 37` 报错立即尝试 `compileSdk { version = release(37) { minorApiLevel = 0 } }` 确认通过后再推进后续编码。
- **风险 2：Android 15/16 Edge-to-Edge 下 Platform `ActionBar` 与状态栏重叠或产生双倍 padding**。
  - *缓解*：所有 `OnApplyWindowInsetsListener` 均基于原始 padding 计算（绝不累加），且必须在在线 `emulator-5554`（API 36）通过 `adb screencap` 实机截图目视确认竖屏、横屏与软键盘弹出效果。
- **风险 3：`NoteEditor` / `TitleEditor` 替换 `managedQuery` 与 `requery` 破坏既有 `androidTest`**。
  - *缓解*：保持 `mCursor` 字段与生命周期刷新时序完全等价，改动后立即跑 `connectedDebugAndroidTest` 验证全部 4 套测试 100% 通过。
- **风险 4：全仓 21 个文件补充中文注释误改逻辑或破坏字符编码（UTF-8）**。
  - *缓解*：在 `app/build.gradle` 中明确 `compileOptions { encoding = 'UTF-8' }`（如需要），严格保持 UTF-8 无 BOM 编码；纯注释组与 UI 改造组按文件严格互斥分工，完成后由独立检查员对照 `git diff` 核验零逻辑误改。
- **回滚点**：所有工作均在未提交工作区或独立 `share` 分支完成后再合并，保留原有数据库 Schema v6 与包结构，可按功能模块独立回退。
