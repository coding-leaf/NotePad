# README 评审体验重构、中文月份分组头修复、受影响截图重截与 Debug APK 打包

## Goal

围绕《移动软件开发》期中实验评分标准（时间戳 5 分 + 搜索 5 分 + 扩展功能 8 分 + README 2 分 = 20 分），完成两方面闭环优化：
1. **消除界面英文月份分组头**：彻底修复 `NotesList` 在 `en_US` 环境下显示 `November 2026` / `October 2026` 的根因，并重截全部 7 张受影响实机截图，确保界面全中文一致；
2. **重构 README 与交付体验**：按评审打分动线重排 `README.md`（首屏核心截图 + 评分对照表 → 基本功能 → 扩展功能 → 原版分析与架构），避免与同组 README 撞车，折叠大段参考细节，修复对照表页内跳转，并在 `docs/NotePad-debug.apk` 提供可直接安装的纯原生 Debug APK。

## Confirmed Facts

以下事实均已通过源码、资源、测试与 15 张实机截图逐一核验（详见 `research/locale-and-screenshots-audit.md`）：

- **英文月份头唯一根因**：`app/src/main/res/values/strings.xml:50` 定义 `<string name="month_header_format">MMMM yyyy</string>`，由 `NotesList.java:453-454` 以 `Locale.getDefault()` 构造 `SimpleDateFormat` 渲染 `R.id.text_month_header`。其余 6 处日期/时间格式均为纯数字，热力图星期（`strings.xml:267-275`）已为纯中文，源码与布局中无其他硬编码英文 UI 文本。
- **测试兼容性**：`NotePadActivityTest.java` 仅在 `:349-353`（置顶分组头）与 `:1225-1236`（配色分组头）断言 `R.id.text_month_header`，未耦合 `MMMM yyyy`，修改为中文格式不会破坏现有测试。
- **受影响截图精确清单（7 / 15）**：
  - 明显显示 `November 2026`（5 张）：`01-list-timestamp-and-month.png`、`02-search-highlight.png`、`05-tag-filter-popup.png`、`07-batch-action-and-pinned.png`、`08-recycle-bin-workspace.png`。
  - 暗色遮罩边缘漏出 `October 2026` / `N`（2 张）：`13-random-walk-review.png`、`15-backup-and-restore.png`。
  - 其余 8 张（`03`、`04`、`06`、`09`、`10`、`11`、`12`、`14`）已为纯中文 UI，保持不变。
- **AVD 与数据顺序约束**：本机 `D:\computerstudy\AndroidSDK\emulator\emulator.exe` 可启动 `Pixel_8` AVD；`connectedDebugAndroidTest` 在 `setUp`/`tearDown` 中会清空 `notes` 表，因此必须在测试前先完成 7 张截图重截（或备份/恢复演示库）。
- **APK 跟踪约束**：`.gitignore:16` 配置了 `*.apk`，默认忽略 `docs/NotePad-debug.apk`；需添加 `!docs/NotePad-debug.apk` 白名单规则。
- **README 现状引用**：`README.md` 在 `:186`、`:191`、`:633` 存在 3 处 `MMMM yyyy` / `November 2026` / `October 2026` 引用；主标题（`:1`）、开篇导语与「纸墨」命名与同组仓库 `jiangjiu830/Android` 高度相似；`1.1` 对照表（`:50-66`）链接指向原始 PNG 而非页内章节锚点。

## Requirements

### R1. 中文月份分组头修复与回归测试（对应优化项 7）
- 将 `app/src/main/res/values/strings.xml:50` 的 `month_header_format` 从 `MMMM yyyy` 修改为 `yyyy年M月`（例如 `2026年11月`、`2026年10月`、`2026年9月`），确保无论设备/模拟器系统语言为中文还是英文均稳定显示规范中文年月。
- 在 `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java` 新增针对中文月份分组头（如 `2026年11月`）的 JUnit 3 回归测试用例（Fail-Repro First 纪律验证）。

### R2. 重截全部 7 张受影响实机截图（对应优化项 7）
- 在 `Pixel_8` AVD 上安装修复后的 Debug 包，保留或补齐演示数据，重截以下 7 张截图并覆盖至 `docs/screenshots/`：
  `01-list-timestamp-and-month.png`、`02-search-highlight.png`、`05-tag-filter-popup.png`、`07-batch-action-and-pinned.png`、`08-recycle-bin-workspace.png`、`13-random-walk-review.png`、`15-backup-and-restore.png`。
- 逐张肉眼复核重截图片：确认所有月份头均显示 `2026年11月` / `2026年10月`（含弹窗遮罩背景边缘），且无 Stray Toast 或 UI 截断瑕疵。

### R3. 打包并纳入 `docs/NotePad-debug.apk`（对应优化项 5）
- 在中文月份修复完成后运行 `.\gradlew.bat assembleDebug`，将最新生成的 `app/build/outputs/apk/debug/app-debug.apk` 复制为 `docs/NotePad-debug.apk`。
- 在 `.gitignore` 的 `*.apk` 规则下方添加 `!docs/NotePad-debug.apk`，确保 Git 正常跟踪该 APK（不放行其他临时 APK）。
- 在 `README.md` 顶部项目信息表与运行方法章节提供 `docs/NotePad-debug.apk` 直接下载与 `adb install` 说明（顺带标注纯原生零依赖包体约 320 KB 的工程亮点）。

### R4. 重构并优化 `README.md` 评审动线与差异化表达（对应优化项 1、2、3、4）
- **结构重排（项 1）**：采用「标题与差异化导语 + 3 图核心效果首屏横排 + 项目与 APK 速览表 → 目录 → 一、实验要求与评分对照表 → 二、基本功能（对应评分项：10 分）→ 三、扩展功能（对应评分项：8 分，完成 8 项）→ 四、原版 NotePad 源码分析与系统架构（原 1.2~1.5 后移）→ 五、运行方法与自动化测试记录 → 六、说明与边界 / 参考资料」。
- **差异化命名与去“应试味”（项 2）**：
  - 主标题改为凸显纯原生与视觉特色的差异化标题（如 `# NotePad · 纯原生 Android SDK 纸感记事本`），重写开篇导语段，整体风格命名调整为「纸感素笺 / 暖纸风格」（避免与组员 `jiangjiu830/Android` 的主标题与「纸墨」撞车）。
  - 将「二、基础模块（10 分保底，单列置顶）」「三、扩展模块（8 分封顶）」改为正式客观的「二、基本功能（对应评分项：10 分）」「三、扩展功能（对应评分项：8 分，实际完成 8 项）」。
- **页内锚点跳转（项 3）**：将「一、实验要求与评分对照表」中的截图/跳转列改为页内章节锚点（如 `[查看实现、代码与截图](#21-笔记列表显示时间戳5-分)`），并核验全部目录及表内锚点在 GitHub 渲染规则下 100% 可达。
- **降噪折叠与版面紧凑化（项 4）**：
  - 使用 `<details><summary>...</summary></details>` 折叠三段大块参考内容：25 类完整目录树、布局与资源改造清单、15 项完整测试验证明细（正文保留测试汇总结论与命令）。
  - 各模块「改了哪些文件」精简为单行反引号列表，「修改逻辑」凝练为 3~4 条要点；同步更新 `README.md` 中原 `MMMM yyyy` / `November 2026` / `October 2026` 3 处描述为 `yyyy年M月` / `2026年11月` / `2026年10月`。

## Acceptance Criteria

- [ ] **AC1（代码与测试）**：`app/src/main/res/values/strings.xml:50` 的 `month_header_format` 为 `yyyy年M月`；`NotePadActivityTest` 新增中文月份分组头回归断言且通过。
- [ ] **AC2（截图全中文复核）**：`01`、`02`、`05`、`07`、`08`、`13`、`15` 共 7 张截图已基于新包在 `Pixel_8` 重截，逐张视觉核验 0 处英文月份残留（包含暗色弹窗背景边缘）。
- [ ] **AC3（APK 交付）**：`docs/NotePad-debug.apk` 与最新 `app-debug.apk` 字节一致且不被 `.gitignore` 忽略（`git check-ignore docs/NotePad-debug.apk` 无输出）。
- [ ] **AC4（README 评审友好度）**：`README.md` 完成 1~5 项优化（首屏即见 3 图横排与对照表、基本与扩展功能置顶、原版分析与架构后移、`details` 折叠生效、主标题与措辞去雷同去应试化、无英文月份描述、所有图片链接与 GitHub 锚点 0 断链）。
- [ ] **AC5（全量质量门禁）**：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug` 全通过（0 error），且在 `Pixel_8` AVD 上 `.\gradlew.bat connectedDebugAndroidTest` 全量通过。

## Out of Scope

- **不清理**仓库根目录的 `.agent/`、`.agents/`、`.pi/`、`.trellis/`、`AGENTS.md`（用户本次未勾选优化项 6）。
- **不修改** GitHub 远端仓库的 `Description`（远端网页设置项，且用户未勾选优化项 6）。
- **不提交**本地未跟踪的老师课件 `docs/期中实验_NotePad记事本应用.pdf`。
- **不修改** `app/build.gradle` 依赖或引入任何外部库（严格坚守纯原生 Android Platform SDK 约束）；不改动与英文月份头无关的 8 张干净截图（`03`、`04`、`06`、`09`、`10`、`11`、`12`、`14`）及 `android.R.string.untitled` 系统兜底契约。
