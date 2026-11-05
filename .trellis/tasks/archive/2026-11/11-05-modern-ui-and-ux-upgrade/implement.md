# Implementation Plan: NotePad 现代化 UI 与交互逻辑升级

## 1. Ordered Steps

- [ ] **Step 1: 创建现代化 Material 主题与图标 Drawable 资源**
  - 新增 `app/src/main/res/values/styles.xml`：配置 `AppTheme` 与 `AppDialogTheme`（现代化状态栏 `#1D4ED8`、顶栏 `#2563EB`）。
  - 新增 XML Drawables：
    - `bg_fab_add.xml` & `ic_fab_plus.xml`（右下角固定圆形 `+` 号按钮）
    - `ic_action_edit.xml` & `ic_action_delete.xml` & `bg_icon_button.xml`（卡片右侧编辑与删除图标按钮）
  - 更新 `app/src/main/res/values/strings.xml`：补充空状态提示、删除确认弹窗、排序菜单、标题输入提示、字数统计格式化与背景色名称文案。
  - 更新 `app/src/main/AndroidManifest.xml`：将 `NotesList` 和 `NoteEditor` 主题指向 `@style/AppTheme`。

- [ ] **Step 2: 升级主界面 `notes_list.xml`、`noteslist_item.xml` 与 `NotesList.java`**
  - 新增 `app/src/main/res/layout/notes_list.xml`：包含 `@android:id/list`、`@android:id/empty` 空状态视图、右下角固定 `@+id/fab_add` 按钮（无常驻胶囊搜索框）。
  - 更新 `app/src/main/res/layout/noteslist_item.xml`：在卡片右侧加入 `@+id/btn_item_edit` 与 `@+id/btn_item_delete` 快捷操作按钮。
  - 更新 `app/src/main/res/menu/list_options_menu.xml` 与 `NotesList.java`：绑定 FAB 新建、卡片右侧编辑/删除（含删除确认弹窗）及顶栏排序切换功能。

- [ ] **Step 3: 升级编辑器 `note_editor.xml` 与 `NoteEditor.java`**
  - 更新 `app/src/main/res/layout/note_editor.xml`：顶部同屏标题输入框 `@+id/note_title` + 时间/字数统计栏 `@+id/note_meta` + 柔和分割线 + 正文编辑区 `@+id/note`。
  - 更新 `app/src/main/res/menu/editor_options_menu.xml` 与 `NoteEditor.java`：支持标题与正文同屏加载和保存、实时字数统计、4 种护眼纸张背景色切换（白/暖黄/护眼绿/极客蓝）及删除确认。

- [ ] **Step 4: 编译、自动化测试与模拟器实机验证**
  - 更新并补充 Instrumentation 测试用例，验证卡片右侧编辑/删除按钮、FAB 新建按钮及编辑器同屏标题保存。
  - 运行 `./gradlew assembleDebug test compileDebugAndroidTestSources` 和 `./gradlew connectedDebugAndroidTest`。

## 2. Validation Commands

```bash
./gradlew assembleDebug test compileDebugAndroidTestSources
./gradlew connectedDebugAndroidTest
```
