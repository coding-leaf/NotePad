# Implementation Plan: UI 深度打磨、自定义分类筛选与搜索高亮优化

## 1. Ordered Checklist

- [ ] **Step 1: 数据库契约与 Provider 平滑升级 (Schema v3)**
  - 在 `NotePad.java` 中新增 `COLUMN_NAME_CATEGORY = "category"`。
  - 在 `NotePadProvider.java` 中将 `DATABASE_VERSION` 升至 `3`，注册 `sNotesProjectionMap`，更新 `onCreate`、`onUpgrade`（`ALTER TABLE` 保留数据）及 `insert` 默认值。
- [ ] **Step 2: 现代图标与分类胶囊 Drawable 资源 + 文案更新**
  - 新增 `bg_category_chip.xml`（浅蓝圆角分类胶囊背景）及顶栏纯白操作图标（分类、排序、保存、删除、纸张颜色等）。
  - 更新 `strings.xml`：保持 `month_header_format` 与 `date_time_format` 不变，将其余界面文案更新为清爽自然的中文，并补充自定义分类与搜索无结果相关字符串。
- [ ] **Step 3: 升级列表布局 `notes_list.xml`、`noteslist_item.xml` 与菜单 `list_options_menu.xml`**
  - `notes_list.xml`：为 `ListView` 设置透明 `listSelector`，为空状态标题和副标题赋予 ID（`@+id/empty_title`、`@+id/empty_subtitle`）以便动态切换“空笔记库”与“搜索/筛选无结果”。
  - `noteslist_item.xml`：移除右侧冗余的 `btn_item_edit`，在底部时间戳旁增加 `@+id/text_category_badge`。
  - `list_options_menu.xml`：新增 `@+id/menu_category_filter`（分类筛选），将 `menu_add` 从顶栏常驻移除（或移至 overflow，主界面统一由右下角 FAB 新建）。
- [ ] **Step 4: 升级 `NotesList.java`（搜索高亮、动态分类筛选、智能空状态）**
  - 扩展 `PROJECTION` 支持 `COLUMN_NAME_CATEGORY`。
  - 实现 `highlightText(String text, String query)`，对标题和正文摘要中命中的搜索词做蓝色加粗高光。
  - 实现 `showCategoryFilterDialog()` 动态提取用户已建分类并组合过滤，更新 `updateEmptyState()`。
- [ ] **Step 5: 升级 `NoteEditor.java` 与 `note_editor.xml`（左上角返回、自由自定义分类）**
  - 开启 ActionBar 左上角返回箭头 `setDisplayHomeAsUpEnabled(true)`。
  - 在元数据栏右侧增加 `@+id/btn_category_chip` 分类胶囊按钮（并在 `editor_options_menu.xml` 增加分类菜单项），点击弹出自定义分类输入/选择对话框，保存并持久化 `COLUMN_NAME_CATEGORY`。
- [ ] **Step 6: 补充单元测试/Instrumentation 测试并真机验证**
  - 更新并运行 `NotePadProviderTest`、`NotePadActivityTest`、`NoteEditorTest`、`TitleEditorTest`，验证全部通过。
  - 部署到模拟器并截图展示搜索高亮与自定义分类效果。

## 2. Validation Commands

```bash
./gradlew assembleDebug test compileDebugAndroidTestSources connectedDebugAndroidTest
```
