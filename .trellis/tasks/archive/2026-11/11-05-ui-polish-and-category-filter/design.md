# Technical Design: UI 深度打磨、自定义分类筛选与搜索高亮优化

## 1. Database & Contract Evolution (Schema v2 -> v3)

### 1.1 Contract (`NotePad.java`)
在 `NotePad.Notes` 中新增：
```java
/**
 * Column name for the user-defined category of the note
 * <P>Type: TEXT</P>
 */
public static final String COLUMN_NAME_CATEGORY = "category";
```

### 1.2 Provider (`NotePadProvider.java`)
- `DATABASE_VERSION` 从 `2` 提升为 `3`。
- `sNotesProjectionMap` 新增映射：
  ```java
  sNotesProjectionMap.put(NotePad.Notes.COLUMN_NAME_CATEGORY, NotePad.Notes.COLUMN_NAME_CATEGORY);
  ```
- `DatabaseHelper.onCreate()` 建表 SQL 增加 `COLUMN_NAME_CATEGORY + " TEXT DEFAULT ''"`。
- `DatabaseHelper.onUpgrade()`：
  ```java
  if (oldVersion < 3) {
      db.execSQL("ALTER TABLE " + NotePad.Notes.TABLE_NAME + " ADD COLUMN "
              + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '';");
  } else {
      db.execSQL("DROP TABLE IF EXISTS " + NotePad.Notes.TABLE_NAME);
      onCreate(db);
  }
  ```
- `insert()` 默认值填充：
  ```java
  if (!values.containsKey(NotePad.Notes.COLUMN_NAME_CATEGORY)) {
      values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "");
  }
  ```

## 2. UI & Interaction Architecture

### 2.1 列表页 `NotesList` 投影、搜索高亮与动态分类筛选
- **Projection 扩展**：
  ```java
  private static final String[] PROJECTION = new String[] {
          NotePad.Notes._ID,                          // 0
          NotePad.Notes.COLUMN_NAME_TITLE,            // 1
          NotePad.Notes.COLUMN_NAME_NOTE,             // 2
          NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,// 3
          NotePad.Notes.COLUMN_NAME_CATEGORY          // 4
  };
  private static final int COLUMN_INDEX_CATEGORY = 4;
  ```
- **组合查询 `performQuery(String queryText)`**：
  - 维护 `mCurrentFilter`（搜索关键字）与 `mCurrentCategory`（`null` 表示全部，`""` 表示未分类，非空字符串表示指定分类）。
  - 动态组装参数化 `selection` 与 `selectionArgs`：
    - 若搜索词非空：`(title LIKE ? OR note LIKE ?)`
    - 若分类筛选生效：
      - 未分类（`""`）：`(category IS NULL OR category = '')`
      - 指定分类：`category = ?`
    - 两者同时存在时以 `AND` 连接。
  - 查询完成后调用 `updateEmptyState()`：根据 `mCurrentFilter` 和 `mCurrentCategory` 是否非空，动态切换 `@+id/empty_title` 与 `@+id/empty_subtitle` 的文案。
- **搜索关键字高亮 `highlightText(String text, String query)`**：
  - 当 `query` 非空且 `text` 包含 `query`（忽略大小写 `toLowerCase(Locale.getDefault())`）时，构造 `SpannableString`，循环查找所有匹配区间 `[idx, idx + query.length())`，设置：
    - `new BackgroundColorSpan(0xFFDBEAFE)`
    - `new ForegroundColorSpan(0xFF2563EB)`
    - `new StyleSpan(Typeface.BOLD)`
- **动态分类筛选弹窗 `showCategoryFilterDialog()`**：
  - 查询全表 `PROJECTION`，用 `LinkedHashSet<String>` 收集所有非空 `category`。
  - 若集合为空且当前未处于分类筛选状态，弹出 Toast 提示用户可在笔记编辑页添加自定义分类。
  - 若集合非空，构造单选列表：`[全部笔记, ...用户自定义分类..., 未分类]`，点击后更新 `mCurrentCategory`、刷新顶栏标题并调用 `performQuery(mCurrentFilter)`。

### 2.2 卡片布局极简化 (`noteslist_item.xml`)
- 移除右侧 `@+id/btn_item_edit`，仅保留 `@+id/btn_item_delete`（36dp × 36dp）。
- 底部行（时间戳 + 分类标签）：
  - 左侧 `@+id/text_time` 显示时间戳。
  - 右侧新增 `@+id/text_category_badge`（圆角浅蓝胶囊背景 `@drawable/bg_category_chip`，字号 `11sp`，颜色 `#2563EB`）：当 `category` 非空时显示 `VISIBLE`，为空时 `GONE`。
- `notes_list.xml` 的 `ListView` 增加 `android:listSelector="@android:color/transparent"` 消除系统默认生硬方框选中态。

### 2.3 编辑页自定义分类交互 (`NoteEditor.java`, `note_editor.xml`)
- `PROJECTION` 扩展包含 `COLUMN_NAME_CATEGORY`（索引 4）。
- 在 `note_editor.xml` 的元数据栏行（`note_meta` 所在行）右侧放置一个轻量可点击的分类胶囊按钮 `@+id/btn_category_chip`（同时在顶栏菜单中也提供 `@+id/menu_category` 入口），显示当前分类名称（无分类时显示 `+ 添加分类`）。
- 点击后调用 `showCategoryInputDialog()`：
  - 弹出 `AlertDialog`，内部包含一个 `EditText`（预填当前分类名）以及当前数据库中已存在的所有自定义分类快捷标签/列表供一键点选。
  - 点击“确定”后更新 `mCurrentCategory`，刷新元数据栏分类胶囊，并立即写回数据库（或随 `updateNote` 保存）。
- 在 `onCreate()` 中调用 `if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);`，并在 `onOptionsItemSelected` 中处理 `android.R.id.home`（执行保存并 `finish()`）。
