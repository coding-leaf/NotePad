# NotePad 代码库现状与现代屏幕适配调研报告

> 调研范围：构建与本地 SDK 环境、Manifest / Java / Res / AndroidTest 全量清单、`.trellis/spec` 规范约束、现代屏幕适配痛点及非破坏性改造边界评估。所有结论均基于仓库实测与源码锚点。

---

## 1. 构建与本地 SDK 环境

### 1.1 构建配置与脏工作区现状
- **Root Gradle** ([build.gradle:1-17](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/build.gradle#L1-L17))：`repositories` 为 `google()`、`jcenter()`；`git diff build.gradle` 显示当前脏工作区仅改动第 8 行，将 AGP 从 `8.12.2` 升级为 `8.13.2`。
- **App Module** ([app/build.gradle:1-27](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/build.gradle#L1-L27))：
  - `namespace 'com.example.android.notepad'` (`L4`)
  - `compileSdkVersion 23`、`buildToolsVersion "23.0.1"` (`L5-6`)
  - `minSdkVersion 11`、`targetSdkVersion 23` (`L10-11`)
  - `testInstrumentationRunner "android.test.InstrumentationTestRunner"` (`L14`)
  - `adbOptions { installOptions '-r', '--bypass-low-target-sdk-block' }` (`L24-26`，用于绕过现代 Android 系统对低 `targetSdk` APK 的安装拦截)
  - **无 `dependencies {}` 块**：零第三方/AndroidX 依赖。
- **Settings / Wrapper / Properties**：
  - [settings.gradle:1](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/settings.gradle#L1)：`include ':app'`
  - [gradle/wrapper/gradle-wrapper.properties:3](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/gradle/wrapper/gradle-wrapper.properties#L3)：Gradle `8.13`
  - `gradle.properties`：仓库中不存在
  - [local.properties:8](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/local.properties#L8)：`sdk.dir=D\:\\computerstudy\\AndroidSDK`

### 1.2 本机实测工具链、SDK 与设备环境
- **JVM / Gradle**：`.\gradlew.bat --version` 实测为 Gradle `8.13`，JVM `21.0.8`（Oracle JDK 21，Windows 11）。
- **已安装 Android SDK**（`D:\computerstudy\AndroidSDK`）：
  - `platforms/`：**仅存在 `android-23` 与 `android-37.0`**（Android 17, `ExtensionLevel=22`, `Pkg.Revision=2`；无 `android-24`~`android-36`）。
  - `build-tools/`：`35.0.0`、`36.0.0`（无 `23.0.1`）。
  - `platforms/android-37.0/optional/`：包含 `android.test.base.jar`、`android.test.mock.jar`、`android.test.runner.jar`、`org.apache.http.legacy.jar`。
- **本地 Gradle 缓存**：`~/.gradle/caches/modules-2/files-2.1` 中**没有任何 `androidx` / `appcompat` / `material` / `junit` 缓存**，纯离线状态下无法直接解析新增的 Maven 依赖。
- **在线测试设备**：`adb devices` 检测到 `emulator-5554 device`，系统版本 **Android 16（SDK 36）**，物理分辨率 **`1080x2400`**（20:9 全面屏比例），密度 **`420 dpi`**。

---

## 2. 代码与资源全量清单

### 2.1 `AndroidManifest.xml` 现状
文件：[app/src/main/AndroidManifest.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/AndroidManifest.xml)（120 行）
- `<application>` (`L25-27`)：仅配置 `android:icon="@drawable/app_notes"`、`android:label="@string/app_name"`；**缺失** `roundIcon`、`supportsRtl`、`resizeableActivity`。
- `NotePadProvider` (`L28-32`)：`authorities="com.google.provider.NotePad"`, `exported="true"`，带 `<grant-uri-permission android:pathPattern=".*" />`。
- `NotesList` (`L34-53`)：Launcher 入口，`android:theme="@style/AppTheme"`，处理 `MAIN`/`VIEW`/`EDIT`/`PICK`/`GET_CONTENT`。
- `NoteEditor` (`L55-81`)：`android:theme="@style/AppTheme"`、`android:screenOrientation="sensor"`、`android:configChanges="keyboardHidden|orientation"`（**缺失 `screenSize`**，API 13+ 旋转仍会重建 Activity），**未声明 `android:windowSoftInputMode`**。
- `TitleEditor` (`L83-108`)：使用过时的 `android:theme="@android:style/Theme.Holo.Dialog"` (`L86`) 与 `android:windowSoftInputMode="stateVisible"` (`L87`)。
- `NotesLiveFolder` (`L110-116`)：响应 `ACTION_CREATE_LIVE_FOLDER`。

### 2.2 Java 主源码全量清单（`app/src/main/java/com/example/android/notepad/`，共 21 个文件）

| 类 / 文件 | 行数 | 核心职责 | 命名与注释现状 | 已弃用 API / 关注点 |
| --- | --- | --- | --- | --- |
| [NotePad.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NotePad.java) | 220 | 数据库契约常量（v6 列、状态、颜色、URI） | 规范 `UPPER_SNAKE_CASE`，全英文 Javadoc | 无明显问题 |
| [NotePadProvider.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NotePadProvider.java) | 868 | `ContentProvider`、SQLiteOpenHelper v6、`PipeDataWriter`、`openFile(share_image/#)` | `m`/`s` 前缀规范，全英文注释 | 无核心弃用 API；`openFile` 依赖应用私有 `cacheDir` |
| [NotesList.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NotesList.java) | 1726 | 主列表 `ListActivity`、工作区切换、分类/标签筛选、搜索高亮、批量多选协调 | 超大类（1726 行），英文注释为主，含大量内联颜色/dp 计算 | `setBackgroundDrawable` (`L816, L873`)；`ListActivity` 本身 API 30 弃用 |
| [NoteEditor.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NoteEditor.java) | 1665 | 笔记编辑器、标题/标签/分类、`LinedEditText`、富文本工具栏、`onPause` 自动保存 | 超大类（1665 行），英文注释为主（`L800` 含中文 `标签`） | `managedQuery` (`L274`)、`Cursor.requery` (`L1023`)；硬编码 dp/颜色较多 |
| [TitleEditor.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/TitleEditor.java) | 168 | 标题编辑弹窗 Activity | 原生示例风格，英文注释 | `managedQuery` (`L85`)；Manifest 使用 `Theme.Holo.Dialog` |
| [NotesLiveFolder.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/NotesLiveFolder.java) | 113 | Live Folder 快捷方式创建 | 原生示例风格，英文注释 | `android.provider.LiveFolders` (`L25` 等，API 14 已弃用) |
| [BackupRestoreHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/data/BackupRestoreHelper.java) | 258 | Schema v4–v6 JSON 导出/导入与去重 | 静态工具类，英文注释 | 无 |
| [NoteStatsHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/data/NoteStatsHelper.java) | 266 | 112 天热力图统计、连续记录天数、待办聚合 | 静态工具类，英文注释 | 无 |
| [CardColorHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/CardColorHelper.java) | 123 | 卡片圆角底色、选中边框、徽章样式 | 静态工具类，英文注释 | `setBackgroundDrawable` (`L66, L121`) |
| [NoteCardRenderer.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/NoteCardRenderer.java) | 301 | 720px 离屏长图渲染与 OOM 降级 | 静态工具类，英文注释；硬编码字号与色值 | `new StaticLayout(...)` (`L115, L127`，API 28 弃用) |
| [NoteShareHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/NoteShareHelper.java) | 136 | 纯文本/PNG 长图分享与剪贴板复制 | 静态工具类，英文注释 | 使用 `content://` URI 分享图片（兼容现代系统） |
| [RichTextSpanHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/RichTextSpanHelper.java) | 790 | 自定义 `Rich*Span`、选区拆分、JSON 序列化、IME 兼容保护 | 结构清晰，英文注释 | 无 |
| [SearchHighlightHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/SearchHighlightHelper.java) | 75 | 搜索关键词不区分大小写高亮 | 精简工具类，英文注释 | 无 |
| [TagHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/TagHelper.java) | 189 | 多标签 CSV 规范化、去重查询、SQL 边界过滤 | 精简工具类，英文注释 | 无 |
| [TodoHelper.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/util/TodoHelper.java) | 416 | `☐`/`☑`、无序/编号列表切换与回车续行 | 结构清晰，英文注释 | 无 |
| [BatchActionBarView.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/BatchActionBarView.java) | 200 | 底部悬浮多选批量操作胶囊栏 | 自定义 `LinearLayout`，英文注释 | `setBackgroundDrawable` (`L84`)；按钮无 `minHeight` 48dp |
| [HeatmapView.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/HeatmapView.java) | 332 | 16x7 Canvas 贡献热力图与点击命中 | 零分配 `onDraw`，含中文硬编码星期数组 (`L59-61`) | 硬编码色值；高 `fontScale` 下左侧标签宽度固定 `18dp` |
| [InsightsHeatmapDialog.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/InsightsHeatmapDialog.java) | 306 | 统计卡片 + 热力图弹窗 | 全代码构建 UI，英文注释 | `setBackgroundDrawable` (`L59, L71, L98, L117, L151, L188`)；`dm.widthPixels * 0.94f` (`L277`) |
| [NotebookHubDialog.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java) | 570 | 笔记本目录与生命周期空间切换弹窗 | 全代码构建 UI，含少量中文注释 (`L224, L287`) | `setBackgroundDrawable` (`L208, L220, L239, L516`)；`0.92f`/`0.72f` 屏幕比例硬编码 (`L437, L446`) |
| [RandomWalkDialog.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/RandomWalkDialog.java) | 238 | 随机漫步回顾卡片弹窗 | 英文注释（`L50` 含“随机漫步”） | `setBackgroundDrawable` (`L129`) |

### 2.3 `res/` 资源全量清单
目录仅包含 `color/`、`drawable/`、`drawable-hdpi/`、`drawable-ldpi/`、`layout/`、`menu/`、`values/`（无 `mipmap-*`、`drawable-xhdpi/xxhdpi/xxxhdpi`、`values-night`、`values-sw600dp`、`values-v*`）：
- **Layouts（4）**：
  - [notes_list.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/notes_list.xml)（226 行）：`FrameLayout` 根布局 + 顶部 `50dp` 导航条 + `ListView`/`@android:id/empty` + 右下角 `56dp` FAB + 底部 `BatchActionBarView`。
  - [noteslist_item.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/noteslist_item.xml)（207 行）：分组标题 + 圆角卡片容器（含 `36dp` 置顶按钮）。
  - [note_editor.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/note_editor.xml)（319 行）：内联标题 `EditText` + 元数据栏 + 横向标签栏 + `40dp` 横向富文本格式栏 + `LinedEditText`。
  - [title_editor.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/title_editor.xml)（43 行）：含过时 `dip`、`ems="25"`、`autoText`、`capitalize`。
- **Menus（3）**：[list_options_menu.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/menu/list_options_menu.xml)（`SearchView` + 二级菜单）、[list_context_menu.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/menu/list_context_menu.xml)、[editor_options_menu.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/menu/editor_options_menu.xml)。
- **Styles & Colors & Strings**：
  - [styles.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/styles.xml)：`AppTheme` 继承 `@android:style/Theme.Material.Light.DarkActionBar`，固定 `statusBarColor = #1D4ED8`。
  - [colors.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/colors.xml)：仅 4 个基础色值（其余数十处色值硬编码在布局与 Java 代码中）。
  - [strings.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/strings.xml)（244 行）、[strings_editor_format.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/strings_editor_format.xml)（29 行）、[strings_tags_list.xml](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/strings_tags_list.xml)（6 行）：默认文案均为简体中文。
- **Drawables & Icons**：25 个 XML（矢量图标 `ic_action_*`/`ic_pin_*`/`ic_fab_plus` 等 + Shape/Selector 背景）及少量旧 PNG（`app_notes.png` 最高仅 `drawable-hdpi` 3941B，无自适应图标）。

### 2.4 `androidTest` 测试套件与 SDK 升级影响评估
共 4 个 JUnit 3 Instrumentation 测试文件，均运行在 `android.test.InstrumentationTestRunner` 上：
- [NotePadProviderTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/NotePadProviderTest.java)（1049 行）：`ProviderTestCase2<NotePadProvider>` + `MockContentResolver`
- [NotePadActivityTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java)（1036 行）：`ActivityInstrumentationTestCase2<NotesList>`
- [NoteEditorTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/NoteEditorTest.java)（1155 行）：`ActivityInstrumentationTestCase2<NoteEditor>`
- [TitleEditorTest.java](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/androidTest/java/com/example/android/notepad/TitleEditorTest.java)（88 行）：`ActivityInstrumentationTestCase2<TitleEditor>`

**升级 `compileSdk` / `targetSdk` 对测试框架的影响**：
1. 从 Android API 28（Android 9）起，`android.test.base`、`android.test.runner`、`android.test.mock` 从默认 bootclasspath 拆分为可选库。本地 SDK `android-37.0/optional/` 已自带这 3 个 jar，**若将 `compileSdkVersion` 升至 37，必须在 `app/build.gradle` 中显式声明 `useLibrary 'android.test.runner'`、`useLibrary 'android.test.base'`、`useLibrary 'android.test.mock'`**，否则 4 个测试文件全部无法通过 `compileDebugAndroidTestSources`。
2. `targetSdk >= 28` 运行期还需注意：测试/应用声明 `<uses-library android:name="android.test.runner" android:required="false" />` 等兼容性，需在模拟器（API 36）实际跑通验证。
3. `targetSdk >= 35`（Android 15+）强制启用 Edge-to-Edge，可能改变测试中依赖屏幕固定布局或窗口尺寸的 UI 状态，需用 `connectedDebugAndroidTest` 实测回归。

### 2.5 `.trellis/spec/` 发现与约束清单
本次调研读取并整理的 spec 文件清单（供后续 `implement.jsonl` / `check.jsonl` 精确引用）：
- `.trellis/spec/backend/index.md`
- `.trellis/spec/backend/directory-structure.md`
- `.trellis/spec/backend/database-guidelines.md`
- `.trellis/spec/backend/error-handling.md`
- `.trellis/spec/backend/logging-guidelines.md`
- `.trellis/spec/backend/quality-guidelines.md`
- `.trellis/spec/guides/index.md`
- `.trellis/spec/guides/code-reuse-thinking-guide.md`
- `.trellis/spec/guides/cross-layer-thinking-guide.md`

**硬约束与规范冲突点**：
- **零外部依赖规范**（`quality-guidelines.md:15-18`, `index.md:41`）：严禁在 `app/build.gradle` 添加 `androidx.*`、`material` 或第三方库。
- **注释语言规范冲突**：`index.md:66` 要求全英文文档与注释，而用户 PRD (`prd.md:10`) **推荐中文注释**。进入实现前需由用户/协调者明确是以用户本次要求为准（全量新增/改造代码用中文注释并更新 spec）还是保持英文。
- **强制门禁**（`index.md:58-61`）：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug`（离线全量）+ `.\gradlew.bat connectedDebugAndroidTest`（设备在线）。

---

## 3. 现代手机屏幕适配与现代化改造痛点分析

### 3.1 屏幕、系统栏与交互适配痛点清单

| 适配维度 | 当前代码事实（`file:line`） | 现代设备（如当前 API 36 / 1080x2400）表现与痛点 |
| --- | --- | --- |
| **Compile/Target SDK 过低** | [app/build.gradle:5,11](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/build.gradle#L5) (`compileSdk 23`, `targetSdk 23`) | 无法直接调用 API 26–36 的 `WindowInsets`、`DisplayCutout`、Adaptive Icon、手势导航 API；安装需 `--bypass-low-target-sdk-block`。 |
| **Edge-to-Edge 与 WindowInsets** | [notes_list.xml:1-226](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/notes_list.xml#L1), [note_editor.xml:16-21](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/note_editor.xml#L16) 均未处理 `fitsSystemWindows` 或 `OnApplyWindowInsetsListener` | 仅靠 `notes_list.xml:150` 硬编码 `paddingBottom="88dp"`；若升级 `targetSdk 35+`（Android 15/16 强制 Edge-to-Edge），顶部 `ActionBar`/`top_navigation_row` 与底部 `fab_add`、`batch_action_bar`、`ListView`、`LinedEditText` 会与状态栏、导航栏/手势条重叠。 |
| **刘海屏 / 挖孔屏 (`DisplayCutout`)** | Manifest 与主题未配置 `layoutInDisplayCutoutMode`，页面未消费 cutout inset | 横屏或全面屏下侧边内容（列表卡片、编辑区文字、悬浮胶囊栏）可能贴边或被摄像头挖孔遮挡。 |
| **软键盘（IME）遮挡** | `NoteEditor` 在 [AndroidManifest.xml:55-59](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/AndroidManifest.xml#L55-L59) 未配置 `windowSoftInputMode` | 输入长文本或 Edge-to-Edge 模式下，软键盘弹出容易遮挡 `LinedEditText` 下半部分光标及内容，且底部安全区未联动 IME inset。 |
| **横竖屏与配置变更** | [AndroidManifest.xml:58](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/AndroidManifest.xml#L58) `configChanges="keyboardHidden|orientation"` 缺失 `screenSize` | 旋转屏幕仍会销毁并重建 `NoteEditor`；大屏/分屏/折叠屏展开时无最大内容宽度（`maxWidth`）限制，卡片与正文横跨整屏难以阅读。 |
| **自定义弹窗大屏/横屏失真** | [NotebookHubDialog.java:436-455](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java#L436-L455) (`0.92f` 宽 / `0.72f` 高), [InsightsHeatmapDialog.java:274-280](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/java/com/example/android/notepad/widget/InsightsHeatmapDialog.java#L274-L280) (`0.94f` 宽) | 横屏或平板上对话框宽度占比过宽、高度受限且未结合 `ScrollView` / 最大宽度封顶（如 `560dp`），易出现内容裁切或布局拉伸。 |
| **触摸热区小于 48dp** | `btn_notebook_hub` (`36dp`, [notes_list.xml:25-26](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/notes_list.xml#L25-L26))、`btn_item_pin` (`36dp`, [noteslist_item.xml:194-195](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/noteslist_item.xml#L194-L195))、`btn_add_tag` 与 10 个格式按钮（高 `26dp`, [note_editor.xml:94,134](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/note_editor.xml#L94)）、弹窗关闭按钮 (`30dp`/`32dp`)、`BatchActionBarView` 按钮（仅 `6dp` padding） | 高分全面屏单手操作极易误触或难以点中，不符合 Android 无障碍 48dp 最小触控目标规范；且编辑器格式栏按钮文字仅 `11sp`–`12sp`。 |
| **应用图标与旧式资源** | [AndroidManifest.xml:25](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/AndroidManifest.xml#L25) 仅 `app_notes.png`（最高 `hdpi`）；[title_editor.xml:21-34](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/layout/title_editor.xml#L21-L34) 用 `dip`、`ems="25"`、`autoText` | 现代桌面缺少 `mipmap-anydpi-v26` 自适应图标（foreground/background + monochrome），图标呈现模糊加白底；`TitleEditor` 使用 `Theme.Holo.Dialog` 视觉严重割裂，且窄屏下 `ems="25"` 可能溢出。 |
| **主题、状态栏与深浅色对比** | [styles.xml:3-9](file:///d:/code/Workspace/AndroidProjectProduct/NotePad/app/src/main/res/values/styles.xml#L3-L9) 硬编码深蓝状态栏与浅色背景，无 `values-night`；`NoteEditor` 正文与卡片大量硬编码十六进制颜色 | 缺乏深色模式支持；若启用透明系统栏 / Edge-to-Edge，需按背景亮度显式设置 `lightStatusBars` / `lightNavigationBars`，否则系统栏图标对比度失效。 |

### 3.2 非破坏性改造边界评估：纯 Platform SDK vs 最小化 AndroidX

| 维度 | 方案 A：纯 Platform SDK 升级（推荐） | 方案 B：最小化引入 AndroidX（如 `core`/`appcompat`） |
| --- | --- | --- |
| **本地离线可行性** | **立即可行**：本地已安装 `android-37.0` + `build-tools 35.0.0/36.0.0` + 测试 optional jar。 | **受阻**：本地 `.gradle` 缓存无任何 AndroidX 包，需联网且增加构建复杂度。 |
| **spec 与架构契合度** | **100% 契合**：零外部依赖，继续保留 `Activity` / `ListActivity` / `ContentProvider`。 | **违反现有 spec**：`quality-guidelines.md:15` 明令禁止；引入 `AppCompatActivity` 会迫使重构 `NotesList`（`ListActivity` 不可多继承）。 |
| **屏幕适配能力覆盖** | 通过 `compileSdk 37` + `Build.VERSION.SDK_INT` 版本安全分支可完整覆盖：`WindowInsets` / `DisplayCutout` / `WindowInsetsController` / `AdaptiveIcon` / `values-night` / `sw600dp` / IME insets。 | 提供 `ViewCompat` 等薄封装，但对已有纯 Platform `ListActivity` 与手写 `Dialog` 收益有限。 |
| **风险点** | 需将 `minSdkVersion` 评估提升（如从 `11` 升至 `21`/`23`，与现有 `Theme.Material` 事实一致——当前 `styles.xml:3` 已使用 API 21 的 `Theme.Material`，且 `minSdk 11` 实际已存在兼容性隐患），并处理 `compileSdk 37` 下 `android.test.runner` 声明与少量新 Lint 检查。 | 包体积增大、主题全面重构（`Theme.Material` -> `Theme.AppCompat` / `MaterialComponents`）、测试基类冲突风险。 |

### 3.3 代码命名、中文注释与 KISS 改造点清单
1. **抽取轻量屏幕适配工具类（KISS）**：当前 `getResources().getDisplayMetrics().density` 与 `setBackgroundDrawable` 在 `NotesList`、`NoteEditor`、`BatchActionBarView`、`NotebookHubDialog`、`InsightsHeatmapDialog`、`RandomWalkDialog`、`CardColorHelper` 中重复 **15+ 次**，可收口为 1 个极简 `UiInsetsHelper` / `UiHelper`（负责 `dp()`、`applySystemBarInsets()`、`applyImeBottomInset()`、`computeDialogWidth()`、`setBackgroundCompat()`）。
2. **消除旧式过时 API（兼容可控范围）**：清理 `managedQuery()`（`NoteEditor.java:274`、`TitleEditor.java:85`）、`Cursor.requery()`（`NoteEditor.java:1023`）、`setBackgroundDrawable()`、`title_editor.xml` 的 `dip`/`autoText`/`capitalize` 与 `Theme.Holo.Dialog`。
3. **色彩与尺寸资源化**：将布局与 Java 中的核心界面色值、边距/热区尺寸（如 `48dp` 触控最小尺寸、横屏/大屏最大内容宽度）收口至 `colors.xml` / `dimens.xml`，同时保持现有 `NotesList` / `NoteEditor` 核心业务逻辑不变。
4. **中文注释与命名规范对齐**：
   - 将新增及本次触及类的 Javadoc / 关键逻辑注释统一按现代工程规范整理为清晰中文注释（需先确认覆盖 `index.md:66` 的英文注释要求）。
   - 修复硬编码中文与资源混用（如 `HeatmapView.java:59-61` 星期数组、`NotebookHubDialog.java:272,353` emoji 拼接等可视情况收口）。
