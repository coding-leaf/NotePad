# Issue #2 调研报告：顶部分类与 `#标签` 筛选栏逻辑解析与改进方案

> 对应问题：用户反馈看不懂顶部横向筛选栏的行为——选中「未分类」时右侧显示 `| [#阅读]`；点击 `#阅读` 后右侧突然变为 `| [全部标签] [#阅读]` 且两个胶囊同时呈黑底高亮。

---

## 1. 相关代码与资源定位

| 模块 | 文件路径 | 核心行号 / 符号 |
|---|---|---|
| 顶部导航布局 | `app/src/main/res/layout/notes_list.xml` | `L15-96` (`top_navigation_row`, `btn_notebook_hub`, `category_filter_bar`, `category_chips_container`) |
| 主列表筛选逻辑 | `app/src/main/java/com/example/android/notepad/NotesList.java` | `L139-140`, `L237-271`, `L593-605`, `L724-771`, `L875-904`, `L926-1255` |
| 标签解析与 SQL 构造 | `app/src/main/java/com/example/android/notepad/util/TagHelper.java` | `L55-61` (`parseTags`), `L145-172`, `L181-206` (`queryDistinctTags`) |
| 笔记本数据源合并 | `app/src/main/java/com/example/android/notepad/widget/NotebookHubDialog.java` | `L484-516` (`getMergedNotebooks`), `L526+` (`show`) |
| 筛选栏文案与颜色 | `app/src/main/res/values/strings_tags_list.xml` | `L3-5` (`filter_tag_all`, `filter_tag_title_format`, `empty_tag_filter_subtitle`) |
| 颜色资源 | `app/src/main/res/values/colors.xml` | `L9-12` (`surface_subtle`, `surface_chip`, `divider_line`) |
| 关联测试 | `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java` | `L420-455`, `L794-825`, `L950-1036` |

### 已查阅 `.trellis/spec/` 文档路径
- `.trellis/spec/backend/index.md`
- `.trellis/spec/backend/database-guidelines.md`（Schema v6 `tags` 边界查询契约与 `Provider Query Purity`）
- `.trellis/spec/backend/quality-guidelines.md`（`NotebookHubDialog` 抽屉与 `@android:id/empty` 容器规范）
- `.trellis/spec/guides/index.md`

---

## 2. 完整实现机制拆解

### 2.1 顶部栏结构与左侧 `[☰]` 按钮、分隔线 `|` 的作用
1. **左侧 `[☰]` 按钮（`btn_notebook_hub`）**：
   - 定义在 `notes_list.xml:25-34`（图标 `@drawable/sidebar_ic_menu`），在 `NotesList.java:237-254` 初始化了 8dp 圆角 `#ECEEF2` 底色，点击调用 `openNotebookHub()`（`NotesList.java:724-771`）。
   - 它打开 `NotebookHubDialog` 左侧滑抽屉（“笔记分类”中心），用于查看各笔记本计数、新建/长按删除分类，以及切换到“已归档 / 最近删除”工作区。
2. **右侧横向滚动胶囊栏（`category_filter_bar` -> `category_chips_container`）**：
   - 仅在活跃工作区 `WORKSPACE_ACTIVE` 时显示；切换到归档/回收站后隐藏并替换为 `workspace_banner_bar`（`NotesList.java:876-902`）。
   - **分隔线 `|`**（`NotesList.java:951-958`）：`1dp` 宽 × `18dp` 高竖线，颜色为 `R.color.divider_line`（`#ECEEF2`，在 `#F7F7F8` 背景上对比度极低），用于分隔左侧**笔记本分类维度**与右侧**结构化 `#标签` 维度**。

### 2.2 分类胶囊与标签胶囊如何填充（以及为什么 `全部标签` 会突然出现/消失）
每次调用 `refreshCategoryFilterBar()`（`NotesList.java:926-967`）都会先清空 `mCategoryChipsContainer.removeAllViews()`（`L930`），再按顺序重建：

1. **左侧分类区（始终渲染）**：
   - 先添加固定入口 `全部笔记`（`categoryValue = null`，`L935`）。
   - 通过 `NotebookHubDialog.getMergedNotebooks(this, getContentResolver())`（`NotebookHubDialog.java:484-516`）获取“本地已保存的自定义笔记本 + 数据库中活跃笔记正在使用的非空 `category`”，按字母升序逐一添加（`L938-940`）。
   - 最后添加固定入口 `未分类`（`categoryValue = ""`，`L943`）。
2. **右侧标签区（按条件渲染）**：
   - 调用 `TagHelper.queryDistinctTags(getContentResolver())`（`TagHelper.java:181-206`）查询**全库所有活跃笔记**（`status = 0 AND tags != ''`，按 `modified DESC` 排序），提取并去重所有 `#标签`（`L946`）。
   - 若当前选中了某个标签 `mSelectedTag` 但它已不在活跃结果中，则强行把它补到列表第 0 位（`L947-949`）。
   - **空标签状态**：若 `distinctTags.isEmpty()`（全库无标签且当前未选中标签），分隔线 `|` 和整个标签区都不会创建（`L950`）。
   - **多标签状态**：所有去重标签会依次追加 `#tag` 胶囊到同一个 `HorizontalScrollView` 中横向滑动。
   - **为什么 `全部标签` 平时隐藏、点击 `#阅读` 后才突然冒出来？**
     直接原因是 `NotesList.java:960-962` 的条件判断：
     ```java
     if (mSelectedTag != null) {
         addTagChip(getString(R.string.filter_tag_all), null);
     }
     ```
     - **未选标签时（截图 2）**：`mSelectedTag == null`，代码跳过生成 `全部标签`，只显示 `| [#阅读]`。
     - **点击 `#阅读` 后（截图 3）**：`setTagFilter("阅读")` 将 `mSelectedTag` 设为 `"阅读"` 并重建整条栏（`L1028-1029`）。此时 `mSelectedTag != null` 成立，代码在 `|` 紧邻右侧动态插入了 `全部标签`，导致 `#阅读` 向右位移，变成 `| [全部标签] [#阅读]`。
     - 而且在 `addTagChip` 中高亮条件是 `tagValue != null && tagValue.equals(mSelectedTag)`（`L982`），所以 `全部标签`（`tagValue == null`）本身**永远不会有选中高亮态**，仅作为一个临时“清除标签筛选”按钮存在。

### 2.3 分类筛选与标签筛选的交互逻辑
1. **查询条件组合方式：`AND` 交集**（`performQuery()`, `NotesList.java:1120-1192`）：
   - 第 4 段条件（`L1164-1172`）拼接分类条件（`mCurrentCategory == ""` 查 `category IS NULL OR category = ''`；非空查 `category = ?`）。
   - 第 5 段条件（`L1175-1178`）拼接精确逗号边界标签条件（`((',' || tags || ',') LIKE '%,' || ? || ',%' ESCAPE '\')`，见 `TagHelper.java:145-172`）。
   - 所有片段通过 `" AND "` 连接（`L1185-1188`）。因此截图 3 中同时黑底高亮 `未分类` 和 `#阅读`，实际含义是：**既属于“未分类”、又包含 `#阅读` 标签的笔记**。
2. **切换分类不会清除标签，切换标签也不会清除分类**：
   - `setCategoryFilter()`（`L1099-1104`）和 `openNotebookHub()` 的回调（`L728-749`）只修改 `mCurrentCategory`，**不会重置 `mSelectedTag`**。
   - `setTagFilter()`（`L1024-1032`）只修改 `mSelectedTag`，**不会重置 `mCurrentCategory`**。
   - 仅从已归档/回收站点击“返回全部笔记”按钮（`L266-267`）会同时清空两者。
3. **取消选中的方式（分类与标签行为不对称）**：
   - **标签支持再次点击反选，也支持点 `全部标签` 清除**：`addTagChip` 点击回调为 `setTagFilter(isSelected ? null : tagValue)`（`L1012`）；卡片上的标签徽章点击同样可反选（`L602`）。
   - **分类不支持再次点击反选**：`addCategoryChip` 点击回调为 `setCategoryFilter(categoryValue)`（`L1087`），再次点击已选中的 `未分类` 无变化，必须点回 `全部笔记` 才能取消分类筛选。

### 2.4 历史设计意图溯源（Git Log）
- **Commit `604b295`（2026-11-16）**：引入 Schema v6 结构化多标签时，原始实现把 `#标签` 放在同一个 `category_chips_container` 里，但当时标签胶囊是 **16dp 圆角青色描边/填充样式（`#0F766E` / `#CBD5E1` 边框）**，与分类胶囊在视觉上有明确区分；同时当时就采用了 `if (mSelectedTag != null)` 才显示 `全部标签` 的设计，目的是在未筛选标签时节省横向空间。
- **Commit `064307c`（2026-11-26）**：重构 UI 为极简黑白高对比风格时，将 `addTagChip` 与 `addCategoryChip` 的样式**同时改成了完全一模一样的 8dp 圆角 `#ECEEF2` 浅灰底 / `#1F1F23` 黑底白字胶囊**（`NotesList.java:993-1007` vs `1068-1082`），使得原本区分两个维度的视觉暗示消失了。

---

## 3. 导致用户困惑的 6 个 UX 痛点

1. **视觉同质化 + 弱分隔线，两个维度混成一排**：分类（文件夹）和标签（`#阅读`）视觉样式完全一致，中间的 `1dp` `#ECEEF2` 分隔线在 `#F7F7F8` 背景上几乎看不清。用户感知不到这是两个正交维度，因此看到 `[未分类]` 和 `[#阅读]` **同时黑底高亮**时会困惑“为什么能单选栏同时选中两个？”
2. **“全部标签”凭空闪现并挤跑元素（Layout Jump）**：未选标签时不显示 `全部标签`，选中 `#阅读` 的瞬间突然在前面插入一个灰底的 `全部标签` 按钮，把用户刚点中的 `#阅读` 往右顶走，违反空间稳定性预期，也让用户以为“多了一个新标签”或“切换了菜单模式”。
3. **标签池是全局查询，未按当前分类收敛**：`TagHelper.queryDistinctTags()`（`TagHelper.java:181-206`）查全库活跃笔记，忽略了 `mCurrentCategory`。用户在 `未分类` 下会看到只存在于 `生活` 分类下的 `#阅读` 标签，一点就出现空列表；且切到 `未分类` 后标签筛选仍残留，进一步放大迷惑。
4. **顶部 ActionBar 标题隐瞒了标签筛选状态**：`updateNavigationAndTitle()`（`NotesList.java:881-891`）只在 `mCurrentCategory == null` 时把标题设为 `#阅读`；一旦同时选中了 `未分类`，标题只显示 `未分类`，完全不反映 `#阅读` 正在生效。
5. **分类与标签反选规则不对称**：点已选中的 `#阅读` 可以取消筛选（所以 `全部标签` 其实和再次点击 `#阅读` 功能重复），而点已选中的 `未分类` 却不能取消；同时 `mSelectedTag` 保存在 `onSaveInstanceState`（`L658-660`），`mCurrentCategory` 却未保存。
6. **细节边界缺陷（顺带发现）**：`TagHelper.queryDistinctTags`（`TagHelper.java:189`）的 `WHERE` 子句只写了 `status = 0`，未兼容 `status IS NULL`（而 `NotesList.performQuery` 和 `NotebookHubDialog` 都兼容了 `status IS NULL OR status = 0`）。

---

## 4. 改版方案建议（供用户决策）

### 方案 A：双层/独立筛选交互 —— 「左侧专注分类，标签独立入口或次级行」（推荐）
- **交互设计**：
  1. 顶部主导航栏只放 `[☰]` + **笔记本分类胶囊**（全部笔记 / 各分类 / 未分类），彻底移除与分类混排的 `| [全部标签] [#阅读]`。
  2. 标签筛选改为以下二选一：
     - **A1（紧凑右侧图标/下拉）**：在顶部栏右侧放一个 `# 标签` 筛选图标按钮（选中时变为黑底胶囊 `#阅读 ×`），点击弹出标签列表浮层或横向展开标签条；
     - **A2（条件双行或卡片直达）**：有标签时，在分类栏下方增加一行轻量化 `#标签` 横向条（默认展示 `全部标签` 常驻首位，或仅展示 `#tag` 胶囊并支持再次点击取消，不再动态插拔 `全部标签`）。
  3. 明确**联动规则**（需确认）：标签列表按当前分类动态过滤（或切换分类时自动清除不匹配的标签），并在标题/辅助条中明确提示交集状态（如 `未分类 · #阅读`）。
- **优点**：彻底消除“单行双黑底选中”的认知冲突；结构清晰，符合“笔记本（大分类）× 标签（横切属性）”的心智模型。
- **缺点/权衡**：A1 增加一次点击；A2 多占一行 ~36–40dp 垂直空间。

### 方案 B：保留单行混排，但修复“闪现跳动 + 视觉区分 + 交互语义”
- **交互设计**：
  1. **彻底移除动态插拔的 `全部标签` 胶囊**：标签只通过**再次点击当前 `#阅读` 胶囊即可取消**（选中态胶囊右侧可加小 `×` 图标暗示可点击关闭），不再突然插入 `全部标签` 导致按钮位移。
  2. **强化两个维度的视觉区分**：左侧分类保持实心胶囊（全部笔记/生活/未分类），右侧 `#标签` 改回**带边框/不同底色或 `#` 前缀弱化描边胶囊**，并将分隔线颜色加深（如 `#D1D5DB`）。
  3. **标题与联动修复**：同时选中分类与标签时，顶部标题显示 `未分类 · #阅读`；`queryDistinctTags` 可按当前分类过滤（只显示当前分类下实际存在的标签）。
- **优点**：改动最小、不占额外垂直高度，保留高频单手一键切换。
- **缺点/权衡**：横向空间依然较挤，分类与标签多的时候仍需左右滚动寻找。

### 方案 C：将「分类」彻底收归左侧 `[☰]` 抽屉，顶部栏专注「标签」或「当前分类下的子标签」
- **交互设计**：
  - 既然左上角 `[☰]` 已经承载了完整的分类切换（且大标题已显示当前分类名称如 `未分类`），顶部横向胶囊栏不再重复堆砌所有分类，而是改为：**左侧 `[☰ 未分类 ▾]` 下拉/抽屉触发器 + 右侧当前分类下的 `#标签` 胶囊栏**（且常驻或取消 `全部标签`，选中 `#标签` 支持单选/取消）。
- **优点**：解决顶部栏 `[☰]` 与横向分类胶囊**功能重复**的问题，空间利用率最高，逻辑最自洽（大范围去抽屉切，小范围在顶部用标签筛）。
- **缺点/权衡**：改变原有顶部一键切分类的习惯（但已有测试 `testCategoryFilterBar`、`testDrawerDefaultPresetNotebooksDeleteAndRecreate` 检查 `category_chips_container` 内的分类胶囊，若采用方案 C 需同步更新对应 UI 测试）。
