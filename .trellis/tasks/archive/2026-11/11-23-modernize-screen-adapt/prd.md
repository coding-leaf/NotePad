# 非破坏性现代化改造与新手机屏幕适配 PRD

## 1. Goal & User Value
在不破坏 NotePad 既有核心架构（`ContentProvider + Activity`）与技术栈（纯 Android Platform SDK、Java + XML、零外部依赖）的前提下，完成面向现代智能手机（全面屏、挖孔/刘海屏、手势导航、Android 15/16 强制 Edge-to-Edge、横竖屏与大屏）的屏幕与体验现代化改造，并按照 KISS 原则、良好命名规范与全量清晰中文 Javadoc 注释全面提升项目可读性与可维护性。

## 2. Verified Baseline & Constraints
依据调研报告 [codebase-audit.md](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/.trellis/tasks/11-23-modernize-screen-adapt/research/codebase-audit.md)：
- **工具链与本机环境**：Gradle `8.13` + AGP `8.13.2`（`build.gradle:8`）+ JDK 21；本机 SDK 已安装 `platforms/android-23`、`platforms/android-37.0`（含 `optional/android.test.{runner,base,mock}.jar`）及 `build-tools/35.0.0`、`36.0.0`；本地无任何 AndroidX 缓存。
- **验证设备**：在线模拟器 `emulator-5554`（Android 16 / API 36，`1080×2400` 20:9 全面屏，`420 dpi`）。
- **代码基线**：21 个主 Java 类（`app/src/main/java/com/example/android/notepad/**`）、4 个布局 XML、3 个菜单 XML、4 套 JUnit 3 仪器测试（`app/src/androidTest/**`）。当前 `app/build.gradle` 为 `compileSdk 23` / `minSdk 11` / `targetSdk 23`，但 `styles.xml:3` 已使用 API 21 的 `Theme.Material.Light.DarkActionBar`。
- **不可突破的红线**：
  1. 不迁移至 Kotlin 或 Jetpack Compose，不引入 AndroidX / 第三方依赖（符合 `.trellis/spec/backend/quality-guidelines.md`）。
  2. 不拆散现有 `ContentProvider + Activity` 核心架构、数据库 Schema v6 契约及包目录组织。
  3. 保留全部 4 套 JUnit 3 `androidTest` 测试且全部通过。

## 3. Key Decisions (Confirmed)
1. **改造范围**：采用「标准现代屏幕适配 + 核心体验与代码整洁化」，**不做**全量深色模式（`values-night`）色板重构。
2. **注释与命名规范**：全仓 21 个主 Java 文件统一补全/整理清晰的**中文注释与 Javadoc**（明确说明类的职责、方法功能、参数含义与返回值，做到一目了然），并在 Phase 3 同步更新 `.trellis/spec/backend/index.md` 注释语言约定。
3. **子代理模型**：本次会话所有研究/实现/检查子代理及 Swarm Worker 统一使用 `gemini-4-hydrogen-high`（Gemini 4 Hydrogen High）。

## 4. Requirements (In Scope)

### R1. 纯 Platform SDK 基线与 Manifest 现代合规升级
- 升级 `app/build.gradle` 至现代纯 Platform SDK 基线：`compileSdk` 适配本地已装 `android-37.0`，`minSdk 23`（对齐 `Theme.Material` 事实并支持现代系统栏 API），`targetSdk 36`（对齐 Android 16，移除不再需要的 `--bypass-low-target-sdk-block` 或保持干净安装）。
- 在 `app/build.gradle` 中显式引入 `useLibrary 'android.test.runner'`、`useLibrary 'android.test.base'`、`useLibrary 'android.test.mock'`，零破坏兼容全部 4 套 JUnit 3 `androidTest`。
- 升级 `app/src/main/AndroidManifest.xml`：
  - 为全部带 `<intent-filter>` 的组件（`NotesList`、`NoteEditor`、`TitleEditor`、`NotesLiveFolder`）显式声明 `android:exported="true"`（满足 `targetSdk >= 31` 要求）。
  - 为 `NoteEditor`（`AndroidManifest.xml:55-59`）补充 `android:windowSoftInputMode="adjustResize|stateHidden"`，并在 `android:configChanges` 补齐 `screenSize|smallestScreenSize|screenLayout` 防止旋转误销毁。
  - 为 `<application>` 补充 `android:supportsRtl="true"`、`android:resizeableActivity="true"` 与自适应图标配置。

### R2. 全面屏、挖孔/刘海屏、Edge-to-Edge 与软键盘（IME）安全区适配
- 抽取 1 个符合 KISS 原则的轻量工具类（`util/UiInsetsHelper.java`，替代 7 个类中 15+ 处重复的 `density`/`setBackgroundDrawable`/弹窗尺寸逻辑），统一处理：
  - 系统栏与刘海/挖孔屏（`WindowInsets` + `DisplayCutout`）安全区避让；
  - Android 15/16（`targetSdk >= 35`）强制 Edge-to-Edge 下的顶部状态栏/ActionBar 视觉衔接（深蓝状态栏背景/顶部安全区 + 白色状态栏图标）与底部导航栏/手势条避让（浅色底部区域 + 深色导航栏图标）；
  - `NotesList`（`notes_list.xml`）：顶部导航区、`ListView` 底部留白（`clipToPadding="false"` + 动态底部 inset）、悬浮按钮 `fab_add` 与底部多选栏 `BatchActionBarView` 均正确避让手势导航条与横屏侧边挖孔/导航栏；
  - `NoteEditor`（`note_editor.xml`）：正文与格式工具栏动态响应系统栏与软键盘（`IME`）底部 inset，输入长文本时软键盘不遮挡光标或底部内容；
  - `values-v28/styles.xml` 配置 `android:windowLayoutInDisplayCutoutMode="shortEdges"`（API 30+/35+ 兼容全面屏延伸）。

### R3. 横竖屏、大屏响应、触控热区（48dp）与自定义弹窗适配
- **48dp 最小触控热区**：修复过小可点击控件热区——`btn_notebook_hub`（`notes_list.xml:25-26`，原 `36dp`）、`btn_item_pin`（`noteslist_item.xml:194-195`，原 `36dp`）、`btn_add_tag` 与 10 个富文本格式按钮（`note_editor.xml:94,134`，原高 `26dp`）、弹窗关闭按钮（原 `30dp`/`32dp`）及 `BatchActionBarView` 操作按钮，确保视觉紧凑的同时触控热区达到 `>= 48dp`（或合理 padding/minWidth/minHeight 保障易点性）。
- **自定义弹窗自适应尺寸与防裁切**：统一 `NotebookHubDialog`（`L436-455`）、`InsightsHeatmapDialog`（`L274-280`）、`RandomWalkDialog` 的窗口尺寸计算——结合 `WindowMetrics`（API 30+）/ `DisplayMetrics`（API 23-29）设置最大宽度上限（如 `520dp`）与最大安全高度上限（如可用高度 `85%`），横屏/分屏下内部列表或内容可滚动不裁切。
- **宽屏/横屏内容可读性**：通过 `dimens.xml` 与 `values-sw600dp/dimens.xml` 为主列表和编辑器提供合理的宽屏水平边距/最大阅读宽度，避免平板或横屏下内容过度拉伸。

### R4. 核心视觉细节现代化与旧式 API 清理
- **自适应应用图标（Adaptive Icon）**：新增 `res/mipmap-anydpi-v26/ic_launcher.xml`（及 `ic_launcher_round.xml`）、矢量前景/背景 drawable，替换老旧 `drawable-hdpi/app_notes.png` 作为主图标，消除现代桌面模糊与白框问题。
- **`TitleEditor` 现代化**：将 `AndroidManifest.xml:86` 中的 `@android:style/Theme.Holo.Dialog` 替换为匹配主色调的 `@style/AppDialogTheme`（基于 `Theme.Material.Light.Dialog`）；修复 `title_editor.xml:21-34` 中过时的 `dip`、`ems="25"`、`autoText`、`capitalize`。
- **清理关键过时 API**：替换已弃用的 `View.setBackgroundDrawable()` 为 `View.setBackground()`；清理 `NoteEditor.java:274` / `TitleEditor.java:85` 的 `managedQuery()` 与 `NoteEditor.java:1023` 的 `Cursor.requery()`（改用标准 `getContentResolver().query()` 配合安全生命周期管理，保持原有行为与测试 100% 兼容）；抽离公共尺寸/色值至 `dimens.xml` 与 `colors.xml`。

### R5. 全仓中文注释、命名规范与 KISS 代码整洁化
- 对 `app/src/main/java/com/example/android/notepad/**` 全部 **21 个主 Java 文件**（含新增 `UiInsetsHelper.java`）进行规范化中文注释整理：
  - 每个类顶部具备清晰中文类说明（职责、协作关系、设计要点）；
  - 每个公开/包级及关键私有方法具备清晰中文 Javadoc（功能说明、`@param` 参数说明、`@return` 返回值说明）；
  - 关键分支、边界保护与复杂逻辑具备精炼中文行内注释，做到“看注释即懂类、方法与参数含义”。
- 规范新代码与改动点的变量/方法/资源命名（遵循项目 `m`/`s`/`UPPER_SNAKE_CASE` 既有约定，避免无意义缩写与魔法数字），不进行破坏性公开类/契约重命名。
- 仅修改注释与必要整洁化重构，不改变原有核心业务逻辑与数据库契约。

## 5. Out of Scope
- 迁移至 Kotlin、Jetpack Compose、Room、ViewModel 或引入任何 AndroidX / Material Components / 第三方库。
- 全量深色模式（`values-night`）及卡片色板/热力图/编辑器暗色视觉体系重构。
- 重写 `NotesList`（`ListActivity`）或 `NoteEditor` 的核心业务流程或拆分现有类结构为全新的多模块/MVVM 架构。
- 修改数据库 Schema 版本（保持 v6）或新增与屏幕适配/代码整洁化无关的新业务功能。
- 修改 `app/src/androidTest/` 下的测试断言语义（除非因 SDK 升级必须兼容构建配置，保持所有现有测试用例有效）。

## 6. Acceptance Criteria
- **AC1（构建与静态门禁）**：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 全部通过，无编译错误与新增严重 Lint 报错（`NewApi`、`ExportedActivity` 等）。
- **AC2（仪器测试全绿）**：在在线模拟器 `emulator-5554`（Android 16 / API 36）上运行 `.\gradlew.bat connectedDebugAndroidTest`，全部 4 套 JUnit 3 测试（`NotePadProviderTest`、`NotePadActivityTest`、`NoteEditorTest`、`TitleEditorTest`）100% 通过。
- **AC3（现代屏幕实机视觉与交互验收）**：在 `emulator-5554`（`1080×2400`，Android 16）竖屏与横屏下实测并截图验证：
  - `NotesList` 顶部 ActionBar/导航栏与状态栏清晰衔接无遮挡，底部 `fab_add`、`BatchActionBarView` 与列表末项完整避让手势导航栏；
  - `NoteEditor` 正常编辑与弹出软键盘时，标题/格式栏/正文光标不被状态栏或软键盘遮挡，旋转屏幕后内容与状态不丢失；
  - `TitleEditor`、`NotebookHubDialog`、`InsightsHeatmapDialog`、`RandomWalkDialog` 在竖屏与横屏下均风格统一、居中自适应且无文字/按钮裁切；
  - 桌面图标呈现清晰自适应图标；关键交互按钮触控热区 `>= 48dp`。
- **AC4（非破坏性与零外部依赖）**：`app/build.gradle` 保持零外部依赖；`NotePad` 契约、`NotePadProvider` 行为、现有包结构与 4 个主布局结构未被破坏。
- **AC5（全仓中文注释与命名达标）**：全部 21+1 个主 Java 文件均完成规范中文类/方法/参数/返回值注释，命名清晰，遵循 KISS 原则；`.trellis/spec/backend/index.md` 在 Phase 3 同步更新注释语言与 SDK 基线约定。
