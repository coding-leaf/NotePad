# Technical Design: NotePad 基础体验修复、条目卡片排版与时间显示、笔记查询功能

## 1. Architecture & Boundaries

本任务严格在现有 Android SDK API 11–23 原生架构内演进，不引入任何第三方库或 AndroidX 依赖，不改动 SQLite 数据库表结构（Database Version 保持为 `2`），完全复用 `NotePad.Notes` 契约与 `NotePadProvider` 的标准 CRUD 接口。

涉及修改的模块边界如下：
- **Manifest & Theme (`AndroidManifest.xml`)**：调整 `NotesList` 主题为 `@android:style/Theme.Holo.Light.DarkActionBar`。
- **Editor Layer (`NoteEditor.java`, `TitleEditor.java`)**：修复生命周期保存逻辑、剪贴板粘贴列索引及标题修改时间戳更新。
- **List UI & Search Layer (`NotesList.java`, `noteslist_item.xml`, `list_options_menu.xml`, `drawable/*`, `values/strings.xml`)**：实现云笔记卡片式布局、年月分组头计算、毫秒时间戳格式化，以及 `SearchView` 实时双字段过滤。

## 2. Data Flow & Contracts

### 2.1 `NotesList` 查询投影与索引契约
```java
private static final String[] PROJECTION = new String[] {
        NotePad.Notes._ID,                      // 0
        NotePad.Notes.COLUMN_NAME_TITLE,        // 1
        NotePad.Notes.COLUMN_NAME_NOTE,         // 2
        NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE // 3
};
private static final int COLUMN_INDEX_TITLE = 1;
private static final int COLUMN_INDEX_NOTE = 2;
private static final int COLUMN_INDEX_MODIFICATION_DATE = 3;
```
- `COLUMN_INDEX_TITLE` 保持为 `1`，确保 `onCreateContextMenu` 中 `cursor.getString(COLUMN_INDEX_TITLE)` 完全兼容。
- 标题 TextView 的资源 ID 保持为 `@android:id/text1`，确保任何依赖 `android.R.id.text1` 的自动化测试或系统行为不断裂。

### 2.2 卡片视图绑定与年月分组头计算
在 `NotesList` 中使用自定义 `SimpleCursorAdapter`（重写 `bindView` 或结合 `ViewBinder`）：
1. **标题 (`@android:id/text1`)**：绑定 `COLUMN_NAME_TITLE`。
2. **正文摘要 (`@+id/text_content`)**：读取 `COLUMN_NAME_NOTE`，将换行符替换为空格并去除首尾空白；若非空则显示（`maxLines="2"`, `ellipsize="end"`），若为空则显示浅色占位文本 `@string/empty_note_content`（“暂无正文内容”）。
3. **时间戳 (`@+id/text_time`)**：读取 `COLUMN_NAME_MODIFICATION_DATE`（`long` 毫秒值），通过 `SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault())` 格式化为字符串（例如 `2026.11.05 14:30`）。
4. **年月分组头 (`@+id/text_month_header`)**：
   - 使用 `SimpleDateFormat("yyyy年MM月", Locale.getDefault())` 格式化当前行的修改时间 `currentMonth`。
   - 检查当前 `Cursor` 的位置 `position = cursor.getPosition()`：
     - 若 `position == 0`，显示分组头 `text_month_header`。
     - 若 `position > 0`，将 cursor 临时移动到 `position - 1` 读取上一条的修改时间并格式化为 `prevMonth`，再移回 `position`；若 `!currentMonth.equals(prevMonth)` 则显示分组头，否则设置 `View.GONE`。

### 2.3 笔记查询（按标题或内容）数据流
- 在 `list_options_menu.xml` 中配置 `SearchView` 菜单项 `R.id.menu_search`。
- 在 `NotesList.onCreateOptionsMenu()` 中获取 `SearchView` 实例，设置 `setQueryHint(getString(R.string.search_hint))` 及 `OnQueryTextListener`。
- 定义统一查询方法 `performQuery(String queryText)`：
  - 当 `TextUtils.isEmpty(queryText)` 时：`selection = null; selectionArgs = null;`
  - 当 `queryText` 非空时：
    ```java
    String selection = NotePad.Notes.COLUMN_NAME_TITLE + " LIKE ? OR "
                     + NotePad.Notes.COLUMN_NAME_NOTE + " LIKE ?";
    String pattern = "%" + queryText.trim() + "%";
    String[] selectionArgs = new String[] { pattern, pattern };
    ```
  - 使用 `getContentResolver().query(getIntent().getData(), PROJECTION, selection, selectionArgs, NotePad.Notes.DEFAULT_SORT_ORDER)` 获取新 `Cursor`，或配合 `SimpleCursorAdapter.changeCursor(cursor)` 更新列表；同时在 Activity `onResume()` 时根据当前搜索词刷新 Cursor，保证从编辑器返回列表时数据最新且搜索状态保持一致。

### 2.4 `NoteEditor` 空笔记保存与返回键区分
- 新增布尔成员变量 `private boolean mExplicitSave = false;`。
- 在 `onOptionsItemSelected` 处理 `R.id.menu_save` 时：
  ```java
  mExplicitSave = true;
  String text = mText.getText().toString();
  updateNote(text, null);
  finish();
  ```
- 在 `updateNote(String text, String title)` 中，当 `mState == STATE_INSERT && title == null` 时：
  - 若 `text.trim().length() == 0`，不将 `title` 截断为空字符串 `""`，而是保持 `NotePadProvider.insert()` 已写入的默认标题 `<Untitled>`（即不向 `values` 放入空 `title`，或显式放入 `Resources.getSystem().getString(android.R.string.untitled)`）。
- 在 `onPause()` 中：
  ```java
  if (isFinishing() && (length == 0) && !mExplicitSave) {
      setResult(RESULT_CANCELED);
      deleteNote();
      Toast.makeText(this, R.string.nothing_to_save, Toast.LENGTH_SHORT).show();
  } else if (mState == STATE_EDIT) {
      updateNote(text, null);
  } else if (mState == STATE_INSERT) {
      updateNote(text, length == 0 ? null : text);
      mState = STATE_EDIT;
  }
  ```

## 3. Compatibility & Migration Notes

- **数据库兼容性**：不修改 `note_pad.db` 表结构，已有数据无缝读取。
- **测试兼容性**：
  - `NotePadProviderTest` 直接测试 `NotePadProvider`，不受 UI 层变更影响。
  - `NotePadActivityTest` 测试 `NotesList` 启动，保持 `NotesList` 继承 `ListActivity` 且保留 `@android:id/text1`。
- **游标生命周期管理**：将 `NotesList` 中已弃用且不便于动态替换搜索条件 `selection` 的 `managedQuery` 升级为 `getContentResolver().query(...)` 配合 `SimpleCursorAdapter.changeCursor(...)`，并在 `onResume()` / `onDestroy()` 中妥善管理 Cursor 刷新与关闭，避免游标泄漏或后台返回时崩溃。

## 4. Operational & Rollback Considerations

- 所有 UI 样式通过原生 XML Shape Drawable（`bg_note_card.xml`、`ic_note_doc.xml`）实现，无需外部二进制图片资源，体积小且各分辨率自适应。
- 如需回滚，仅需还原 `AndroidManifest.xml`、`NotesList.java`、`NoteEditor.java`、`TitleEditor.java` 及对应 XML 资源文件，无数据库迁移副作用。
