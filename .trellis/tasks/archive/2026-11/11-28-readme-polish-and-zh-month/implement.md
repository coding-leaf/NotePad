# Implementation Plan

## Execution Order

### Step 1: 中文月份头代码修复与回归测试（Fail-Repro First）
1. 在 `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java` 新增回归测试 `testMonthHeaderUsesChineseFormat()`，验证非置顶笔记在修改时间排序下 `R.id.text_month_header` 显示 `yyyy年M月` 格式（例如 `2026年11月`）而非英文月份名。
2. 在 `.gitignore` 第 16 行 `*.apk` 下方添加 `!docs/NotePad-debug.apk`。
3. 修改 `app/src/main/res/values/strings.xml:50`：将 `month_header_format` 从 `MMMM yyyy` 改为 `yyyy年M月`。
4. 执行离线编译检查：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug`。

### Step 2: 启动 `Pixel_8` AVD、重截 7 张截图并打包 `docs/NotePad-debug.apk`
1. 启动 `Pixel_8` AVD（`D:\computerstudy\AndroidSDK\emulator\emulator.exe -avd Pixel_8 -no-audio`），等待 `adb wait-for-device` 且 `sys.boot_completed=1`。
2. **先检查演示数据（不要先跑 `connectedDebugAndroidTest`）**：查询 `content://com.google.provider.NotePad/notes`，确认或按 `research/locale-and-screenshots-audit.md` 补齐 6 活跃 + 归档 + 2 回收站演示笔记。
3. 使用 `adb install -r app/build/outputs/apk/debug/app-debug.apk` 安装新包（保留演示数据）。
4. 依次截取并覆盖 7 张截图：
   - `docs/screenshots/01-list-timestamp-and-month.png`
   - `docs/screenshots/02-search-highlight.png`
   - `docs/screenshots/05-tag-filter-popup.png`
   - `docs/screenshots/07-batch-action-and-pinned.png`
   - `docs/screenshots/08-recycle-bin-workspace.png`
   - `docs/screenshots/13-random-walk-review.png`
   - `docs/screenshots/15-backup-and-restore.png`
5. 逐张用 `read_file` 视觉核验 7 张新截图：确认 `2026年11月` / `2026年10月` 清晰完整、无英文月份泄露、无 Stray Toast。
6. 复制 `app/build/outputs/apk/debug/app-debug.apk` 至 `docs/NotePad-debug.apk`，并用 `git check-ignore -v docs/NotePad-debug.apk` 验证未被忽略。

### Step 3: 重构并润色 `README.md`
1. 按 `design.md` 第 2.3 节结构重构 `README.md`（覆盖优化项 1、2、3、4、5，同步更新 3 处中文月份说明）。
2. 运行本地脚本校验 `README.md` 所有图片路径、本地文件链接（含 `docs/NotePad-debug.apk`）及全部 GitHub 锚点（0 断链、0 残留 `November 2026` / `October 2026` / `MMMM yyyy`）。

### Step 4: 全量质量门禁与审查
1. 在 `Pixel_8` AVD 上运行 `.\gradlew.bat connectedDebugAndroidTest` 验证全量 JUnit 3 仪器测试（含新增中文月份头测试）通过。
2. 再次执行离线全量门禁：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug`（确认与最终提交状态一致，且 `docs/NotePad-debug.apk` 与 `app-debug.apk` SHA-256 一致）。
3. 派发 `trellis-check` 子代理审查未提交 `git diff` 与所有验收标准（AC1~AC5），确认无越界修改且 `docs/期中实验_NotePad记事本应用.pdf` 保持未暂存。

## Validation Commands

```powershell
# 离线全量门禁
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# 在线 AVD 全量仪器测试（务必在 7 张截图重截完成后执行）
.\gradlew.bat connectedDebugAndroidTest

# 校验 docs/NotePad-debug.apk 跟踪状态与一致性
git check-ignore -v docs/NotePad-debug.apk
Get-FileHash app\build\outputs\apk\debug\app-debug.apk, docs\NotePad-debug.apk
```
