# Design: 中文月份分组头、截图重截、APK 交付与 README 重构

## 1. 模块边界与变更范围

| 模块 | 目标文件 | 变更内容 |
| :--- | :--- | :--- |
| 本地化资源 | `app/src/main/res/values/strings.xml` | `:50` `month_header_format` 从 `MMMM yyyy` 改为 `yyyy年M月` |
| 仪器回归测试 | `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java` | 新增测试验证未置顶笔记按修改时间排序时 `R.id.text_month_header` 显示 `yyyy年M月`（不含英文月份名） |
| Git 忽略白名单 | `.gitignore` | 在 `:16` `*.apk` 后追加 `!docs/NotePad-debug.apk` |
| 交付 APK | `docs/NotePad-debug.apk` | 由最新 `assembleDebug` 生成的 `app/build/outputs/apk/debug/app-debug.apk` 复制生成 |
| 实机截图（7 张） | `docs/screenshots/{01,02,05,07,08,13,15}-*.png` | 在 `Pixel_8` AVD 上基于最新 Debug 包重截覆盖 |
| 项目文档 | `README.md` | 重排章节动线、差异化标题与风格措辞、对照表页内锚点、`<details>` 折叠、更新月份说明与 APK 下载入口 |

## 2. 关键技术设计

### 2.1 中文月份格式与系统 Locale 免疫性
- `NotesList.java:453-454` 使用 `new SimpleDateFormat(getString(R.string.month_header_format), Locale.getDefault())`。
- 当 pattern 为 `yyyy年M月` 时，所有格式令牌（`yyyy`、`M`）均为阿拉伯数字，中文字符 `年`、`月` 为字面量，因此在 `en_US` 与 `zh_CN` 下均稳定输出 `2026年11月`、`2026年10月`、`2026年9月`，不依赖系统语言切换，且不触碰 `SimpleDateFormat` Lint 规则。
- 回归测试需遵循 Fail-Repro First：先验证现有 `MMMM yyyy` 下断言失败，再修改 `strings.xml:50` 验证转绿。

### 2.2 `Pixel_8` AVD 重截顺序与演示数据保护（关键防坑）
- `connectedDebugAndroidTest` 会在 `setUp`/`tearDown` 中清空 `notes` 表。因此严格采用以下执行顺序：
  1. 启动 `Pixel_8` AVD（如已关机，通过 `emulator.exe -avd Pixel_8` 后台启动并等待 `sys.boot_completed=1`）。
  2. 检查现有 `note_pad.db`（`adb shell content query --uri content://com.google.provider.NotePad/notes`）：
     - 若演示数据尚在：确保 6 条活跃 + 归档 + 2 条回收站演示笔记完整（尤其检查 `Android 列表视图复用与绘制性能优化` 与 `2026年10月` 笔记存在）。
     - 若库为空或缺失关键笔记：按 `research/locale-and-screenshots-audit.md` 第 3.2 节清单通过 `adb shell content insert` / `update` 补齐演示数据，确保与保留的 8 张截图数据高度一致。
  3. 编译最新 Debug 包并用 `adb install -r app/build/outputs/apk/debug/app-debug.apk` 覆盖安装（保留演示数据）。
  4. 依次重截 7 张截图（`01`、`02`、`05`、`07`、`08`、`13`、`15`），保存至 `docs/screenshots/`，并逐张用 `read_file` 视觉确认：
     - `01`：主列表默认视图（可见 `置顶笔记` 与 `2026年11月`）
     - `02`：顶栏搜索 `Android` 高亮结果（可见 `2026年11月`）
     - `05`：点开顶栏右侧 `#` 标签筛选浮层（下方列表可见 `2026年11月`）
     - `07`：长按多选呼出底部批量操作坞（可见 `置顶笔记` 与 `2026年11月`）
     - `08`：侧边抽屉进入「最近删除」回收站（可见 `2026年11月`）
     - `13`：菜单进入「随机漫步」抽卡弹窗（背景边缘若有月份头必为 `2026年10月` / `2026年11月`）
     - `15`：菜单进入「备份与恢复」弹窗（背景边缘若有月份头必为 `2026年10月` / `2026年11月`）
  5. 复制 `app/build/outputs/apk/debug/app-debug.apk` 到 `docs/NotePad-debug.apk`。
  6. 最后运行全量离线门禁 + `.\gradlew.bat connectedDebugAndroidTest`（含新增的中文月份头回归测试），完成后可按需选择保留测试结束状态或关停 AVD。

### 2.3 `README.md` 目标信息架构与锚点校验
- **顶层章节顺序**：
  - `# NotePad · 纯原生 Android SDK 纸感记事本`（+ 差异化导语 + 3 图首屏成品横排：`01 主列表` / `02 搜索高亮` / `06 富文本与待办` + 精简环境与 `docs/NotePad-debug.apk` 速览表）
  - `## 目录`
  - `## 一、实验要求与评分对照表`（`1.1` 基本功能 2/2、`1.2` 扩展功能 8 项；表内最右列均改为页内锚点跳转）
  - `## 二、基本功能（对应评分项：10 分）`（`2.1` 笔记列表显示时间戳 5 分、`2.2` 笔记标题/内容搜索功能 5 分）
  - `## 三、扩展功能（对应评分项：8 分，实际完成 8 项）`（`3.1` UI 美化与纯原生现代屏幕适配、`3.2` 笔记本分类抽屉与结构化多标签筛选、`3.3` WYSIWYG 富文本排版/待办清单与撤销重做、`3.4` 三态生命周期/置顶分组/批量操作坞与多维排序、`3.5` 进阶扩展功能）
  - `## 四、原版 NotePad 源码分析与系统架构`（原 `1.2` 原版源码分析与改造对照、原 `1.5` Schema v2→v6 表、以及用 `<details>` 折叠的原 `1.3` 25 类目录树与原 `1.4` 布局/资源清单）
  - `## 五、运行方法与自动化测试记录`（含直接安装 `docs/NotePad-debug.apk`、Android Studio、命令行门禁，以及摘要句 + `<details>` 折叠的 15 项测试明细表）
  - `## 六、说明与边界`
  - `## 七、参考资料`
- **锚点自检**：编辑完毕后，用脚本按 GitHub `github-slugger` 规则校验所有 `[...](#...)` 目录与表内锚点、以及所有本地图片/文件相对路径（含 `docs/NotePad-debug.apk`），确保 0 断链。

## 3. 风险与回滚点

- **演示库漂移风险**：若 `Pixel_8` AVD 中的演示库已被清空，重截 `13` / `15` 时需确保卡片内容与原截图一致且包含 10 月笔记以验证跨月效果；如重截效果不理想，可通过 `git checkout -- docs/screenshots/<name>.png` 单张回滚对比。
- **AVD 资源占用**：截图与 `connectedDebugAndroidTest` 全部完成后记得保持工作区干净（不要把临时截图/脚本留在仓库根目录）。
