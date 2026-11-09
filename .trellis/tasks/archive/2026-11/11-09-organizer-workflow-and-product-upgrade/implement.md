# Implementation Plan: 面向高效任务与学习/工作整理者的产品化升级

## 1. Ordered Execution Checklist

- [ ] **Step 1: 数据库契约与 Provider 平滑升级 (Schema v3 -> v4)**
  - 在 `NotePad.java` 中新增 `COLUMN_NAME_COLOR = "color"`、`COLUMN_NAME_IS_PINNED = "is_pinned"` 及 5 种标准护眼色卡常量，更新 `DEFAULT_SORT_ORDER = "is_pinned DESC, modified DESC"`。
  - 在 `NotePadProvider.java` 中将 `DATABASE_VERSION` 升至 `4`，在 `sNotesProjectionMap` 中注册新列，更新 `onCreate`、`onUpgrade`（`ALTER TABLE` 无损迁移）及 `insert` 默认值填充逻辑。

- [ ] **Step 2: 图标与文案资源准备 (`drawable/`, `values/strings.xml`, `menu/`)**
  - 新增置顶图钉图标 `ic_pin_active.xml`（皇家蓝实心图钉）、`ic_pin_inactive.xml`（浅灰轮廓图钉）、顶栏分享图标 `ic_action_share.xml`。
  - 在 `strings.xml` 中新增置顶分组头（`📌 置顶笔记`）、置顶/取消置顶提示、珊瑚粉配色名、按颜色排序、待办按钮与进度文案、分享及备份恢复相关中文字符串。
  - 更新 `list_options_menu.xml`（加入「按颜色排序」`menu_sort_color`、「备份与恢复」`menu_backup_restore`）、`list_context_menu.xml`（加入「置顶/取消置顶」`context_pin`、「分享」`context_share`）及 `editor_options_menu.xml`（加入「置顶」`menu_pin`、「分享」`menu_share`、「珊瑚粉」`menu_bg_pink`）。

- [ ] **Step 3: 升级主界面布局与交互 (`notes_list.xml`, `noteslist_item.xml`, `NotesList.java`)**
  - 在 `notes_list.xml` 顶部增加常驻横向分类胶囊栏 `@+id/category_filter_bar`（含 `@+id/category_chips_container`），实现动态渲染「全部笔记 | <各分类> | 未分类」及点击瞬时切换。
  - 在 `noteslist_item.xml` 中为卡片容器赋予 `@+id/card_container`，底部行增加待办进度徽章 `@+id/text_todo_badge`，右侧将删除按钮替换为置顶图钉按钮 `@+id/btn_item_pin`（保持 `focusable="false"`）。
  - 在 `NotesList.java` 中实现：
    - 置顶优先排序与「📌 置顶笔记」独立分组头 + 普通笔记年月分组头逻辑。
    - 单条笔记色卡动态渲染（`applyCardColor`）与按颜色排序。
    - 待办数量统计与 `☑ done/total` 进度徽章绑定。
    - 卡片右侧一键切换置顶、长按菜单安全确认删除与单条分享。
    - 全量笔记本地 JSON 备份与无损合并恢复（`backupNotesToJson` / `restoreNotesFromJson`）。

- [ ] **Step 4: 升级编辑器待办引擎、独立色卡与分享 (`note_editor.xml`, `NoteEditor.java`)**
  - 在 `note_editor.xml` 元数据栏增加 `@+id/btn_todo_toggle`（`☑ 待办`）胶囊按钮。
  - 在 `NoteEditor.java` 中实现：
    - 读取并保存单条笔记的 `COLUMN_NAME_COLOR` 与 `COLUMN_NAME_IS_PINNED`，支持在撤销（Revert）时恢复原颜色与原置顶状态。
    - 实现 `toggleCurrentLineTodo()`、回车自动续接 `☐ `、点击行首复选框直接切换 `☐`/`☑` 以及已完成行的删除线（`StrikethroughSpan`）渲染。
    - 实现顶栏一键置顶切换与系统分享调起（`ACTION_SEND`）。

- [ ] **Step 5: 升级单元测试 / Instrumentation 测试与 `README.md` 文档**
  - 在 `NotePadProviderTest`、`NotePadActivityTest`、`NoteEditorTest` 中补充 Schema v4 列默认值、置顶切换与分组排序、单条色卡保存、待办勾选/统计、JSON 备份与恢复的自动化测试用例。
  - 全面重写 `README.md`，详述产品定位、用户痛点驱动的功能设计、数据库架构与实验完成情况。
  - 更新 `.trellis/spec/backend/` 规范文档以同步 Schema v4 与新增组件约定。

---

## 2. Validation Commands & Review Gates

```bash
# 1. 编译主工程与测试工程
./gradlew assembleDebug compileDebugSources compileDebugAndroidTestSources

# 2. 运行本地单元测试
./gradlew test

# 3. 若连接了模拟器/真机，运行 Instrumentation 集成测试
./gradlew connectedDebugAndroidTest
```

---

## 3. Rollback Points

- 数据库升级采用 `if (oldVersion < 4)` 增量 `ALTER TABLE`，不破坏 v2/v3 表原有列；若需回退 UI 层变更，原有 CRUD 契约保持 100% 兼容。
- 卡片右侧按钮由 `@+id/btn_item_delete` 改为 `@+id/btn_item_pin` 时，同步更新 `NotePadActivityTest` 中对应的视图断言。
