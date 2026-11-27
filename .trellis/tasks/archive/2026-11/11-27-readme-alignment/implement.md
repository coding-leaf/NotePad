# Implementation Plan: README 重写与模拟器实机截图交付

## 1. Ordered Execution Checklist

1. **构建并部署最新 Debug APK 至 `emulator-5554`**
   - 执行 `.\gradlew.bat assembleDebug installDebug` 确保当前工作区最新代码（含纸墨统一、顶栏标签筛选解耦、格式面板等）已安装到模拟器。
2. **注入演示笔记数据并采集 `docs/screenshots/` 实机截图**
   - 创建 `docs/screenshots/` 目录。
   - 通过 `adb shell` 向 `com.google.provider.NotePad`（或应用数据库）写入 `design.md` 定义的跨月、多色卡、多分类、多标签、含富文本与待办清单、含归档与回收站的中文演示笔记。
   - 依次触发并截取以下 9 张核心运行截图：
     1. `01-list-timestamp-and-month.png`：主列表展示时间戳（`yyyy.MM.dd HH:mm`）、置顶分组与跨月分组头（`十一月 2026` / `十月 2026`）、彩色卡片与待办进度徽章。
     2. `02-search-highlight.png`：顶栏 `SearchView` 搜索关键词（如 `实验` 或 `NotePad`），列表卡片标题与摘要呈现暖黄加粗高亮。
     3. `03-ui-paper-theme-and-pattern.png`：编辑页展开底部「外观」面板（6 套纸感色卡 + 3 种书写底纹切换）。
     4. `04-notebook-drawer.png`：主界面左侧滑出「笔记本」分类管理抽屉（`NotebookHubDialog`）。
     5. `05-tag-filter-popup.png`：主界面顶栏分类胶囊 + 右侧展开 `#` 标签筛选浮层。
     6. `06-editor-richtext-and-todo.png`：编辑页展示 WYSIWYG 富文本（标题/加粗/暖黄高亮/引用块）+ 待办清单（`☑` 删除线与 `☐` 未完成）+ 底部「格式」二级面板 + 顶栏撤销/重做按钮。
     7. `07-batch-action-and-pinned.png`：长按进入多选模式，底部弹出悬浮胶囊批量操作坞（`BatchActionBarView`）。
     8. `08-recycle-bin-workspace.png`：切换至「最近删除」回收站工作区，展示顶部空间提示条与恢复/清空保护。
     9. `09-insights-heatmap.png`：打开「数据统计与热力图」弹窗（`InsightsHeatmapDialog`），展示 4 维统计指标与 16×7 翡翠绿记录热力图。
   - 调用 `read_file` 逐张检视截图画面，确认每一张都精准展现对应功能。
3. **撰写根目录 `README.md`**
   - 严格按照 `prd.md` 与 `design.md` 的章节结构、每节“五件套”公式、15~30 行真实核心代码块与 `docs/screenshots/*.png` 相对路径重写 `README.md`。
   - 逐项核对 4 条避坑红线（无 AI 营销腔、无虚构未做功能、无整文件大段代码、图文并茂）。
4. **运行质量门禁与 Git 提交**
   - 执行离线质量门禁：`.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug`。
   - 检查 `git status` 与 `git diff --stat`，按用户要求将代码改动、`docs/screenshots/*.png` 与新版 `README.md` 完成提交。

## 2. Validation Commands

```powershell
# 1. 编译安装 Debug 包到在线模拟器
.\gradlew.bat assembleDebug installDebug

# 2. 离线全量质量门禁（主工程构建 + 测试源码编译 + Lint 检查）
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# 3. 核对 Git 状态与变更统计
git status --short
git diff --stat
```

## 3. Risky Points & Rollback Considerations

- **截图时机与 UI 状态残留**：模拟器截图时需关闭或收起遮挡画面的系统弹窗/输入法（在需要展示底部二级面板时，编辑器已具备 `setShowSoftInputOnFocus(false)` 免弹键盘能力）。若某张图角度不理想，重新触发后覆盖同名 PNG 并再次用 `read_file` 核验。
- **不污染生产代码**：所有演示数据仅写入模拟器运行态数据库，不硬编码进 APK 源码。
