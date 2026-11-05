# Implementation Plan: NotePad 基础体验修复、条目卡片排版与时间显示、笔记查询功能

## 1. Ordered Implementation Checklist

- [ ] **Step 1: 修复 `NoteEditor.java` 与 `TitleEditor.java` 的基础 BUG**
  - 在 `NoteEditor.java` 中引入 `mExplicitSave` 标志，区分点击“Save”菜单与按返回键退出空笔记的行为；点击 Save 允许保存空正文笔记（保留 `<Untitled>` 标题），未点 Save 直接返回且正文为空时删除空记录并弹出 `R.string.nothing_to_save` Toast。
  - 在 `NoteEditor.performPaste()` 中将 `mCursor.getColumnIndex(...)` 修正为 `orig.getColumnIndex(...)`。
  - 在 `TitleEditor.onPause()` 中新增 `values.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, System.currentTimeMillis())`。
- [ ] **Step 2: 准备卡片式 UI 资源 (`drawable/`, `values/strings.xml`, `AndroidManifest.xml`)**
  - 新增 `app/src/main/res/drawable/bg_note_card.xml`：白色圆角卡片背景（圆角 `12dp`，带浅色细边框或柔和层次感）。
  - 新增 `app/src/main/res/drawable/ic_note_doc.xml`：仿参考图的蓝色圆角文档图标（`layer-list` 绘制蓝色圆角矩形底 + 两条白色横线）。
  - 更新 `app/src/main/res/values/strings.xml`：补充搜索菜单文案 `menu_search`、搜索框提示 `search_hint`、空正文占位 `empty_note_content`、空列表提示 `empty_notes_list`。
  - 更新 `app/src/main/AndroidManifest.xml`：为 `NotesList` 设置 `android:theme="@android:style/Theme.Holo.Light.DarkActionBar"`。
- [ ] **Step 3: 升级 `noteslist_item.xml` 与 `list_options_menu.xml`**
  - 重构 `app/src/main/res/layout/noteslist_item.xml`：包含顶部年月分组头 `@+id/text_month_header`，以及白色圆角卡片容器（内部含 `@drawable/ic_note_doc` 图标 + `@android:id/text1` 加粗标题、`@+id/text_content` 两行正文摘要、`@+id/text_time` 底部时间戳）。
  - 更新 `app/src/main/res/menu/list_options_menu.xml`：添加 `@+id/menu_search`（使用 `android.widget.SearchView`，`showAsAction="always|collapseActionView"`）。
- [ ] **Step 4: 实现 `NotesList.java` 卡片数据绑定、年月分组头与实时搜索**
  - 扩展 `PROJECTION` 包含 `_ID`、`COLUMN_NAME_TITLE`、`COLUMN_NAME_NOTE`、`COLUMN_NAME_MODIFICATION_DATE`。
  - 设置 `ListView` 浅灰蓝背景 `#F4F6F9`、去除默认分割线，并配置自定义 `SimpleCursorAdapter` 绑定标题、两行摘要、`yyyy.MM.dd HH:mm` 时间戳及 `yyyy年MM月` 动态分组头。
  - 在 `onCreateOptionsMenu` 中绑定 `SearchView` 的 `OnQueryTextListener`，实现 `title LIKE ? OR note LIKE ?` 参数化实时查询，并在 `onResume` 中保持数据同步刷新。
- [ ] **Step 5: 编译与验证**
  - 执行 Gradle 编译与单元测试、Instrumentation 测试编译检查。
  - 若模拟器在线，安装 Debug APK 并验证创建空笔记、创建带正文笔记、时间戳卡片展示与搜索过滤。

## 2. Validation Commands

```bash
./gradlew assembleDebug test compileDebugAndroidTestSources
```

## 3. Risky Files & Rollback Points

- `app/src/main/java/com/example/android/notepad/NotesList.java`：注意 `SimpleCursorAdapter` 中 Cursor 位置移动后必须恢复原位，以及 `onDestroy` 关闭游标防止泄漏。
- `app/src/main/java/com/example/android/notepad/NoteEditor.java`：注意 `STATE_INSERT` 下首次 `onPause` 转 `STATE_EDIT` 时标题的生成逻辑。
