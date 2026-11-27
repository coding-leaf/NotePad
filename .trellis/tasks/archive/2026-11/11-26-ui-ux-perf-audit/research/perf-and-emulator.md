# Issue #5 性能卡顿与模拟器环境专项调研报告

> 针对用户反馈「还有哦，是模拟器问题么？感觉好卡好卡，操作延迟超级大」的只读实机 + 代码全链路诊断。
>
> **核心结论**：**是「模拟器图形显示管线严重瓶颈」与「NotePad 主线程/视图管线额外开销」双重叠加**——模拟器本身已经导致系统全局处于 ~48ms/帧（约 20fps、61%–68% 掉帧）的高延迟基线；而 NotePad 的编辑器逐字主线程重算、IME Insets 动画重排以及列表绑定开销，又将卡顿进一步放大到 **98.52% 掉帧率、93ms 中位帧耗时**（约为同机 Launcher/SystemUI 的 2 倍）。

---

## 一、实机 ADB / 模拟器环境诊断证据（`emulator-5554`）

### 1.1 设备与宿主机硬件配置

| 维度 | 实测值 | 来源 |
|---|---|---|
| 在线设备 | `emulator-5554` (`sdk_gphone64_x86_64`, `emu64xa`, Android 16 / API 36) | `adb devices -l`, `getprop ro.build.version.release`/`sdk` |
| Guest ABI / 虚拟化 | `x86_64`，6 vCPU (`nproc=6`)，WHPX (`WHPX(10.0.26300) is installed and usable`)，Hyper-V 已开启 | `getprop ro.product.cpu.abi`, `emulator-check.exe accel`, `/proc/cpuinfo` |
| Guest 内存 / Swap | `MemTotal: 4007756 kB` (~3.91 GiB), `Swap: 3005812 kB` 中 **880–938 MB 已占用** | `/proc/meminfo`, `free -m`, `vmstat` |
| 宿主机 CPU / GPU / RAM | 13th Gen Intel Core i5-13500HX (20 逻辑核), ~31.7 GiB RAM, Intel UHD Graphics + **NVIDIA GeForce RTX 4050 Laptop GPU** | `Win32_Processor`, `Win32_VideoController`, `Win32_ComputerSystem` |
| AVD 配置 (`Pixel_8.avd`) | `hw.gpu.enabled=yes`, `hw.gpu.mode=host`, `hw.ramSize=4096`, `hw.cpu.ncore=6`, `1080x2400 @ 420dpi`, `android-36.1 google_apis_playstore` | `D:\computerstudy\AndroidSDK\avd\Pixel_8.avd\config.ini` |
| 模拟器启动参数 | `emulator.exe ... -avd Pixel_8 -qt-hide-window -grpc-use-token -idle-grpc-timeout 300`（Android Studio 内嵌 Running Devices 模式） | `Win32_Process` |
| GL / HWUI 渲染器 | `Pipeline=Skia (OpenGL)`, `debug.hwui.renderer=skiagl`, `GLES: Android Emulator OpenGL ES Translator (NVIDIA GeForce RTX 4050 Laptop GPU)`, `ro.boot.qemu.gltransport.name=pipe`, `drawFlushInterval=800` | `dumpsys SurfaceFlinger`, `dumpsys gfxinfo`, `getprop` |
| SurfaceFlinger 同步 | `PresentFences=false`, `debug.sf.vsync_reactor_ignore_present_fences=true`, `service.sf.present_timestamp=0`, **`HWC missed frame count: 10974`** | `dumpsys SurfaceFlinger`, `getprop` |
| 应用构建/运行状态 | `com.example.android.notepad` (`pid 12049`), `flags=[ DEBUGGABLE ... ]`, `artd: base.apk has no usable artifacts`（无 AOT 编译产物）, Java Heap `~4.7 MB`, Native Heap `~34.2 MB` | `dumpsys package`, `dumpsys meminfo`, `logcat` |

### 1.2 横向对比：`NotePad` vs 同模拟器 `NexusLauncher` & `SystemUI`

在完全相同的模拟器与运行时下，对比三个进程的 `adb shell dumpsys gfxinfo <pkg>`：

| 进程 | 总帧数 | 掉帧数 (Janky %) | p50 | p90 | p95 | p99 | Slow UI Thread | Slow Issue Draw | GPU p50 / `4950ms` 哨兵帧数 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `com.google.android.apps.nexuslauncher` | 3207 | 1975 (**61.58%**) | **48ms** | 150ms | 250ms | 550ms | 1285 (40.1%) | 1859 (58.0%) | 25ms / 1572 (49.0%) |
| `com.android.systemui` | 3641 | 2475 (**67.98%**) | **48ms** | 150ms | 200ms | 500ms | 1559 (42.8%) | 2259 (62.0%) | 未截断前至少 5+ (`Davey! 910ms`, `Skipped 50 frames`) |
| `com.example.android.notepad` | 1284 | 1265 (**98.52%**) | **93ms** | 200ms | 300ms | 450ms | **727 (56.6%)** | **1229 (95.7%)** | **4950ms** / **1059 (82.5%)** |

### 1.3 `NotePad` 帧级时间戳拆解 (`dumpsys gfxinfo com.example.android.notepad framestats`)

从实机采集的 `framestats` 可以精确区分「RenderThread/模拟器 Swap 阻塞」与「NotePad UI 线程自身卡顿」：

1. **Buffer Queue / GPU Swap 阻塞（模拟器显示管线主导）**：
   - Frame `380459`: `DequeueBufferDuration` = **114.08 ms** (`114083100 ns`), `IssueDrawCommandsStart -> SwapBuffers` = **75.15 ms**。
   - 多帧反复出现几十毫秒 `DequeueBufferDuration`：Frame `380052` = **75.01 ms**、Frame `380250` = **63.11 ms**、Frame `379042` = **50.67 ms**、Frame `379853` = **45.19 ms**、Frame `379171` = **41.84 ms**。
   - **含义**：RenderThread 在 `dequeueBuffer` / `eglSwapBuffers` 阶段干等宿主机 GL Translator + `-qt-hide-window` gRPC 帧回读（`ANDROID_EMU_read_color_buffer_dma`）释放 Surface Buffer，导致**即使 UI 线程不干活，每帧也会额外卡住 40–114ms**。
2. **NotePad UI 线程与 Sync 阶段超时（App 代码主导）**：
   - Frame `380310`: `PerformTraversalsStart -> DrawStart`（纯 UI 线程 measure/layout）耗时 **183.0 ms**，`SyncQueued -> SyncStart` 耗时 **166.4 ms**，整帧 **470.0 ms**。
   - Frame `380449`: `AnimationStart -> PerformTraversalsStart` 耗时 **201.7 ms**，整帧 **385.8 ms**。
   - Frame `378893`: `SyncQueued -> SyncStart` 耗时 **229.3 ms**，`SwapBuffers -> FrameCompleted` 耗时 **136.0 ms**，整帧 **394.2 ms**。
3. **SQLite 实测耗时**：
   - `dumpsys dbinfo com.example.android.notepad` 显示当前测试库数据量较小，单条 SQL 执行记录均为 `0ms`（累计 183 条语句 / 315ms），日志模式 `journalMode=TRUNCATE, syncMode=FULL`。这说明**当前测试机上的 93ms 中位帧卡顿并非测试库 SQL 慢查询导致**，但随着笔记数量增多，同步 UI 线程查询风险会放大。

---

## 二、原因分类与严重度排序

### A. 已确认的模拟器 / 环境根因（Confirmed Emulator Causes）

| 优先级 | 根因 | 实测证据 | 影响 |
|---|---|---|---|
| **E1 (严重)** | **Android Studio 内嵌模拟器 (`-qt-hide-window` + gRPC 帧流传输) + `PresentFences=false` 导致渲染管线严重阻塞** | 宿主机虽启用 WHPX 与 RTX 4050 (`OpenGL ES 3.1 Translator`)，但 `emulator` 以 `-qt-hide-window -grpc-use-token` 运行，SurfaceFlinger 显示 `PresentFences=false`、`HWC missed frame count: 10974`、`gltransport.name=pipe`；系统自带 `NexusLauncher` 掉帧 **61.58%** (p50=48ms)、`SystemUI` 掉帧 **67.98%** (p50=48ms, `Davey! 910ms`, `Skipped 50 frames`)；NotePad `DequeueBufferDuration` 实测 **41–114 ms**，`4950ms` GPU 哨兵帧占比 82.5%。 | 整个系统所有应用操作均存在 50–150ms 基础迟滞和强掉帧感，属于模拟器显示管线固有瓶颈。 |
| **E2 (中等)** | **API 36 `google_apis_playstore` 镜像 4GB 内存吃紧 + zram 高换页** | `hw.ramSize=4096` (`MemTotal: 4007756 kB`)，空闲物理内存仅 ~154–198 MB，zram `Swap` 已用 **850–938 MB**，且持续存在 `si=212 / so=290` 换入换出；Play Store 系统进程与 SystemUI 在 4GB 下频繁触发后台 GC（`logcat`: `system_server` GC 102ms）。 | 加剧 Vsync 调度抖动与后台进程抢占。 |
| **E3 (轻-中)** | **Debuggable APK 无 AOT 编译 + Windows 双显卡/笔记本调度** | `dumpsys package` 显示 `DEBUGGABLE`，`logcat` 显示 `artd: base.apk has no usable artifacts`（首次运行纯 JIT/解释执行）；宿主机同时存在 Intel UHD 核显与 RTX 4050 独显，若在笔记本电源管理或核显路径下做帧合成/读取，会放大 `eglSwapBuffers` 延迟。 | 首次操作与高频 Java 反射/循环路径执行更慢。 |

---

### B. 已确认的应用代码瓶颈（Confirmed App Code Causes）

对比基线（Launcher/SystemUI p50 = `48ms`），NotePad 实测 p50 = **`93ms`**、掉帧 **`98.52%`**、`Slow UI thread` **`56.6%`**，代码中存在以下明确主线程与渲染热点：

| 优先级 | 瓶颈点 | 精确代码位置 | 问题机制与性能影响 |
|---|---|---|---|
| **C1 (高)** | **`NoteEditor` 每次按键触发 4 重主线程全量计算 + 布局重测 (`requestLayout`)** | `NoteEditor.java:1124-1241` (`editorWatcher`), `:1151`, `:1225`, `:1231`, `:1237`<br>`:2677-2685` (`updateMetaBar`)<br>`:1989-2002` (`captureEditorSnapshot`)<br>`:2493-2569` (`syncFormatButtonStates`)<br>`TodoHelper.java:448-479` (`applyTodoCompletedSpans`)<br>`RichTextSpanHelper.java:398-448` (`serializeSpans`), `:612-650` (`isStyleActive`)<br>`note_editor.xml:178-185` | 每输入一个字符（包含输入法组合期每个字母）：<br>1. `onTextChanged` 调用 `updateMetaBar()`：执行 `mMetaDateFormat.format(new Date(...))` + `String.format` 并调用 `mMetaText.setText(...)`。由于 `note_meta` 在 `note_editor.xml:180` 为 `wrap_content`，**每次按键都会触发顶栏元信息容器及父级 LinearLayout 的 `requestLayout()`**！<br>2. `afterTextChanged` 调用 `TodoHelper.applyTodoCompletedSpans(s)`：每次按键都**全量移除文档所有** `TodoStrikethroughSpan` / `TodoForegroundColorSpan`，再 `editable.toString()` 按 `\n` 扫描全文重建 Span。<br>3. `afterTextChanged` 调用 `syncFormatButtonStates()`：连续调用 11 次 `syncSingleFormatButton` + 3 次 `TodoHelper.isLine*`。折叠光标下 `RichTextSpanHelper.isStyleActive()` (`:628`) 每次都在 `[0, len]` **全篇调用 `getSpans(0, len, spanClass)`**。<br>4. `afterTextChanged` 调用 `mUndoManager.scheduleTypingCommit(captureEditorSnapshot())`：虽然 `EditorUndoManager` 做了 600ms 防抖，但 **Java 参数是在调用前立即求值的**！导致**每一次按键都立刻执行 `captureEditorSnapshot()`**：生成标题与全文 `String`，并调用 `RichTextSpanHelper.serializeSpans()` 扫描 11 种 Span 类、合并区间、构造 `JSONObject`/`JSONArray` 并 `toString()`——防抖仅延迟了入栈，完全没省掉序列化 CPU 与 GC 分配！ |
| **C2 (高)** | **`UiInsetsHelper.applyEditorRootInsets` 在 IME 动画每帧无条件 `setPadding` + `requestLayout`** | `UiInsetsHelper.java:295-360`<br>`NoteEditor.java:722-742`, `:1512-1531`, `:1559-1612` | API 30+ 系统软键盘弹起/收起会逐帧派发 `onApplyWindowInsets`：<br>1. `UiInsetsHelper.java:334-354` **未判重**，每帧无条件对 `mRootView`、`mEditorTopBar`、`mBottomContainer` 调用 `setPadding(...)`。<br>2. `mBottomContainer` 在 `UiInsetsHelper.java:349` 被写入 `navBarBottomPx + imeNetHeightPx` 后，紧接着 `listener.onImeInsetsChanged` 又调用 `updateBottomContainerPadding()` (`NoteEditor.java:1512`) 和 `updateBottomChromeVisibility()` (`NoteEditor.java:1559`)，后者每帧重复 `setVisibility` 与 `syncPredictiveBackInterception()`。在 `LinedEditText` 占据 `weight=1` 的容器上每帧触发布局重算，直接对应 `framestats` 中 183–201ms 的 traversal 尖峰。 |
| **C3 (中-高)** | **`NotesList` 列表 `bindView` 无 ViewHolder、每行重建 Ripple/Outline/Regex/游标移动** | `NotesList.java:380-632` (`bindView`)<br>`:396-474` (`cursor.moveToPrevious`)<br>`:525` (`replaceAll`)<br>`CardColorHelper.java:298-333` (`applyCardColor`), `:354-367` (`applyChipBadgeStyle`)<br>`noteslist_item.xml:40-50` | 每次滚动/刷新列表项时：`bindView` 内执行 **11+ 次 `view.findViewById()`**；对 `position > 0` 行调用 `cursor.moveToPrevious()` + `moveToPosition()` 查上条日期/颜色；每次对正文执行 `summary.replaceAll("[\\r\\n]+", " ")`（隐式编译正则 `Pattern`）；调用 `CardColorHelper.applyCardColor()` 为每个卡片**新建 `GradientDrawable` + `RippleDrawable` + `ColorStateList` + `setOutlineProvider(BACKGROUND)` + `setClipToOutline(true)`**（配合 `elevation=1.5dp`）；对每个可见徽章再新建 `GradientDrawable`。同时在批量选中模式点击单行 (`NotesList.java:1367`) 调用 `notifyDataSetChanged()` 全量重绑所有可见项。 |
| **C4 (中)** | **`NotesList` 顶部筛选栏全量销毁重建 + 同步 UI 线程 SQLite 查询（含无防抖实时搜索）** | `NotesList.java:643-648` (`onResume`)<br>`:926-967` (`refreshCategoryFilterBar`)<br>`:1024-1032`, `:1099-1104`<br>`:1120-1213` (`performQuery`)<br>`:1760-1763` (`onQueryTextChange`)<br>`NotebookHubDialog.java:484-516` (`getMergedNotebooks`)<br>`TagHelper.java:181-206` (`queryDistinctTags`) | 每次 `onResume()` 以及**每次点击顶部任意分类或标签胶囊**，都会执行 `mCategoryChipsContainer.removeAllViews()`，并在主线程连续执行 3 次同步 SQLite 查询（`getMergedNotebooks` 查全表活跃分类 + `queryDistinctTags` 查全表活跃标签 + `performQuery` 查列表数据），同时为所有胶囊重新实例化 `TextView`、`GradientDrawable`、`RippleDrawable` 和 `Typeface`。此外 `SearchView.onQueryTextChange` (`:1760`) 无输入防抖，每敲一个字同步执行全表 3 字段 `LIKE '%...%'` 查询（且 SQLite 表无任何二级索引，`NotePadProvider.java:182-194`）。 |
| **C5 (中)** | **`LinedEditText` 点阵底纹绘制开销 + `onResume` / `onPause` 同步主线程 DB 与菜单校验** | `NoteEditor.java:462-482` (`drawDottedPaper`)<br>`:2960-3069` (`onResume`)<br>`:3135-3159` (`onPause`)<br>`:3271-3304` (`onPrepareOptionsMenu`) | 1. 启用点阵底纹（`PATTERN_DOTS`）时，`onDraw` 在可视区循环调用约 400–600 次抗锯齿 `canvas.drawCircle()`，每次光标闪烁或按键都会重绘全部点阵。<br>2. `NoteEditor.onResume` (`:2963`) 同步执行 `reloadNoteCursor()`、`applySpans()`、`applyTodoCompletedSpans()`、`captureEditorSnapshot()`；`onPause` (`:3153`) 在主线程同步调用 `updateNote()`（`syncMode=FULL` 磁盘写入），导致退出编辑返回列表动画与落盘同步串行。<br>3. 打开更多菜单 `onPrepareOptionsMenu` (`:3301`) 会实时执行 `RichTextSpanHelper.serializeSpans()` 做脏检查。 |
| **C6 (低-中)** | **长图导出与数据统计全部在主线程同步执行** | `NoteEditor.java:2640-2672` (`shareNoteAsImage`)<br>`InsightsHeatmapDialog.java:81-82` (`computeStats`)<br>`NotebookHubDialog.java:541-576` (`show`) | 分享长图时在主线程离屏创建 `720 x <=8000` `ARGB_8888` Bitmap 并压缩 PNG 写缓存（`NoteCardRenderer.java`）；打开热力图/抽屉时在主线程同步全表扫描正文与待办进度。 |

---

### C. 待验证假设与未知项（Hypotheses / Unknowns）

1. **宿主机显卡切换（Optimus 核显 vs RTX 4050）与虚拟显示驱动干扰**：
   - `Win32_VideoController` 检测到宿主机除 Intel UHD 与 RTX 4050 外，还存在 `GameViewer Virtual Display Adapter`（远控虚拟显卡驱动）。虽然 Guest `SurfaceFlinger` 显示 GLES Translator 绑定在 `RTX 4050`，但 Android Studio Embedded Emulator（Qt + ANGLE/Skia 显示端）若被 Windows 调度到核显、或被虚拟显示驱动影响桌面合成 VSync，可能进一步恶化 `-qt-hide-window` 的帧回读延迟。需通过宿主机任务管理器 GPU 引擎或切换**独立模拟器窗口（取消勾选 Android Studio "Launch in the Running Devices tool window"）**来验证。
2. **大数据量下的 DB 阻塞放大倍数**：
   - 当前设备库内仅少量测试笔记（`dbinfo` 单次 SQL `0ms`），因此尚无法量化 500–2000 条长笔记下 `NotesList.performQuery` 与 `NoteStatsHelper.computeStats` 的真实毫秒耗时；但在 `journalMode=TRUNCATE, syncMode=FULL` 且无索引的条件下，数据量增长后 C4/C5/C6 的主线程 I/O 阻塞会迅速显性化。

---

## 三、给用户的客观结论与排查/优化建议

### 1. 回答用户疑问：「是模拟器问题么？」
- **一半是，一半不是**：
  - **确实有明显的模拟器原因**：当前 `Pixel_8` (API 36) 以 Android Studio 内嵌模式 (`-qt-hide-window`) 运行，系统桌面和系统栏自身就已经掉帧 61%–68%（中位耗时 48ms，相当于仅 ~20fps），Buffer 出队最长卡顿 **114ms**。
  - **但 NotePad 自身代码也把卡顿翻倍了**：NotePad 掉帧率高达 **98.52%**、中位帧耗时 **93ms**，编辑打字、键盘动画、列表滚动和筛选都在主线程做了大量本可避免的重复计算与全量对象分配。

### 2. 模拟器环境侧可立即验证的提速手段（零改代码）
1. **关闭 Android Studio 内嵌模拟器窗口**：在 `Settings -> Tools -> Emulator` 取消勾选 *Launch in the Running Devices tool window*，改用独立 QEMU/Qt 窗口运行，避免 `-qt-hide-window` 的 gRPC 跨进程图像回读开销。
2. **检查 AVD 图形与内存设置**：在 AVD `Pixel_8` 编辑页尝试将 `Graphics` 在 `Hardware - GLES 2.0` 与 `Automatic` 间对比（或启用 Vulkan/ANGLE 参数测试），并将 RAM 从 `4096 MB` 适当调高至 `6144 MB`（宿主机有 32GB 内存，可消除 Guest 约 900MB zram swap 换页抖动）。
3. **测试 Release 构建对比**：当前安装的是 `debuggable` APK（`artd` 无可用 AOT 产物），复杂 Java 循环在 JIT 预热前开销更高。

### 3. 应用代码侧高收益优化方向（供后续 Phase 2 方案收敛）
1. **编辑器按键热路径瘦身（针对 C1）**：
   - 将 `captureEditorSnapshot()`（尤其 `RichTextSpanHelper.serializeSpans()`）移入 `EditorUndoManager` 防抖到期后的 `Runnable`（或仅在 `mUndoManager` 真正需要提交时懒序列化），**不要在每次按键时提前生成快照和 JSON**。
   - `updateMetaBar()` 仅在字符数实际变化时更新文本，并将 `note_meta` 改为固定最小宽度或避免触发布局重测；长按/连续输入时合并或轻量刷新 `syncFormatButtonStates()` 与 `applyTodoCompletedSpans()`（例如只扫描光标所在行而非全文 `toString()` + 全量删建 Span）。
2. **IME Insets 去重与防抖（针对 C2）**：
   - `UiInsetsHelper.applyEditorRootInsets()` 对 `setPadding` 做值比较判重，避免值未变时重复调用 `setPadding`，并消除与 `updateBottomContainerPadding()` 的双重 `setPadding`。
3. **列表适配器 ViewHolder 与 Drawable 复用（针对 C3）**：
   - 为 `NotesList` 的 `SimpleCursorAdapter` 引入静态 `ViewHolder` 缓存 11 个子视图引用；预编译换行正则 `Pattern`；避免在 `bindView` 中每行每帧 `new GradientDrawable` / `new RippleDrawable` / 重复设置 `OutlineProvider`（按颜色主题或选中态复用状态背景）。
4. **顶部筛选栏增量更新与异步/防抖查询（针对 C4/C5/C6）**：
   - 切换分类/标签选中态时直接刷新既有芯片的选中样式，而非 `removeAllViews()` + 重查 SQLite；`SearchView.onQueryTextChange` 增加 150–250ms 防抖；将 `NoteStatsHelper`、`NoteCardRenderer` 导出与 `NoteEditor` 存盘逐步异步化或使用 SQLite WAL 模式。

---

## 四、已检索的 `.trellis/spec/` 文档清单

为便于后续 `implement.jsonl` / `check.jsonl` 编排引用，本次审计确认的 `.trellis/spec/` 文档路径如下：
- `.trellis/spec/guides/index.md`
- `.trellis/spec/guides/code-reuse-thinking-guide.md`
- `.trellis/spec/guides/cross-layer-thinking-guide.md`
- `.trellis/spec/backend/index.md`
- `.trellis/spec/backend/quality-guidelines.md`
- `.trellis/spec/backend/database-guidelines.md`
- `.trellis/spec/backend/directory-structure.md`
- `.trellis/spec/backend/error-handling.md`
- `.trellis/spec/backend/logging-guidelines.md`
