# UI 深度打磨、自定义分类筛选与搜索高亮优化

## Goal

消除 NotePad 应用残存的老旧视觉元素与交互冗余（替换 2010 年代低清菜单图标、移除顶栏重复的新建按钮与卡片右侧多余的编辑按钮），实现无预设死板分类的用户自由自定义分类与动态筛选体系，增加搜索关键字命中高亮与上下文感知空状态，并在不改变现有日期/年份显示格式的前提下完善中文界面体验。

## Requirements

### R1: 顶栏与卡片操作区极简打磨
1. **R1.1 移除顶栏重复的新建按钮与替换现代纯白矢量图标**：
   - 主界面 `list_options_menu.xml` 中移除与右下角 `+` FAB 重复的 `@+id/menu_add`（或在 ActionBar 上隐藏，仅保留右下角 FAB 作为主新建入口）。
   - 为搜索、分类筛选、排序、保存、删除、撤销、背景纸色切换提供干净的现代纯白矢量/Shape 图标（替代 2010 年代灰暗模糊的 PNG 老图标），确保在皇家蓝（`#2563EB`）ActionBar 上清晰锐利。
2. **R1.2 编辑页左上角返回导航**：
   - 在 `NoteEditor.onCreate()` 中启用 `getActionBar().setDisplayHomeAsUpEnabled(true)`，点击左上角 `android.R.id.home` 时正常保存并退出（`finish()`）。
3. **R1.3 砍掉卡片右侧意义不明的编辑按钮并优化卡片按压视觉**：
   - 从 `noteslist_item.xml` 和 `NotesList.java` 中彻底移除右侧冗余的铅笔编辑按钮（`btn_item_edit`），仅保留一个干净的右侧删除图标按钮（`btn_item_delete`），将横向空间归还给标题与正文摘要。
   - 隐藏 `ListView` 默认生硬的矩形选中框（`android:listSelector="@android:color/transparent"`），依靠卡片自身的圆角按压态与阴影层次提供现代点击反馈。

### R2: 无预设自由自定义分类与动态筛选（Schema v3）
1. **R2.1 数据库契约与平滑升级 (`NotePad.java`, `NotePadProvider.java`)**：
   - 在 `NotePad.Notes` 中新增分类列名常量 `COLUMN_NAME_CATEGORY = "category"`（TEXT，默认空字符串 `""`）。
   - 在 `NotePadProvider.sNotesProjectionMap` 中注册 `COLUMN_NAME_CATEGORY`。
   - 将 `DATABASE_VERSION` 从 `2` 升级为 `3`：在 `onCreate` 的建表语句中包含 `category TEXT DEFAULT ''`；在 `onUpgrade` 中当 `oldVersion == 2 && newVersion == 3` 时执行 `ALTER TABLE notes ADD COLUMN category TEXT DEFAULT '';`，确保用户已有笔记数据 100% 保留不丢失。
   - 在 `insert()` 中若未提供 `COLUMN_NAME_CATEGORY`，默认填入 `""`。
2. **R2.2 编辑页自由定义/选择分类 (`NoteEditor.java`, `note_editor.xml`)**：
   - **不内置任何死板的预设分类**。
   - 在 `NoteEditor` 的元数据栏右侧或顶栏菜单提供“设置分类（Category）”入口，点击弹出自定义分类对话框：
     - 包含一个 `EditText` 供用户自由输入任意分类名称（留空或点击“清除分类”即为无分类）。
     - 自动从数据库中查询用户曾经创建过的所有非空分类（去重），在对话框内供用户一键点选复用。
   - 当笔记设置了非空分类时，在编辑页元数据栏（时间戳与字数统计旁）直观显示当前分类名。
3. **R2.3 列表页动态分类筛选与卡片展示 (`NotesList.java`, `noteslist_item.xml`)**：
   - 卡片底部时间戳行：当笔记具有非空 `category` 时，在时间戳右侧展示分类标签（例如低调精致的浅蓝/灰蓝胶囊或 `· 分类名`）；若无分类则仅显示时间戳，干干净净。
   - 顶栏“分类筛选”菜单（`@+id/menu_category_filter`）：点击时动态查询数据库中已有的所有非空分类（去重）：
     - 若当前数据库没有任何自定义分类，轻提示用户“暂无自定义分类，可在编辑笔记时自由添加”。
     - 若已有自定义分类，弹出单选筛选弹窗：包含 **“全部笔记”**、用户已创建的各个分类、以及 **“未分类”**。
     - 选中某个分类后，与当前搜索词组合过滤（`category = ?`），并在顶栏标题直观反映当前筛选状态（如 `笔记 · <分类名>`）。

### R3: 搜索关键字高亮与智能空状态
1. **R3.1 搜索命中词高亮 (`NotesList.java`)**：
   - 当搜索框处于非空过滤状态时，在绑定卡片标题（`@android:id/text1`）和正文摘要（`@+id/text_content`）时，使用 `SpannableString` 对不区分大小写命中的关键字片段施加皇家蓝加粗（`ForegroundColorSpan(0xFF2563EB)` + `StyleSpan(Typeface.BOLD)`）及柔和浅蓝底色高光（`BackgroundColorSpan(0xFFDBEAFE)`）。
2. **R3.2 上下文感知空状态 (`NotesList.java`, `notes_list.xml`)**：
   - 当列表为空时，根据当前是否处于搜索/分类过滤状态动态更新 `@android:id/empty` 的标题与副标题：
     - 无任何过滤条件（真正没有任何笔记）：显示“还没有笔记 / 点击右下角 + 创建第一条笔记”。
     - 处于搜索或分类筛选无结果：显示“未找到匹配的笔记 / 请尝试其他搜索词或切换分类筛选”。

### R4: 日期年份格式保留与界面文案中文化
1. **R4.1 保持现有年份/日期格式不变**：
   - 严格按照用户要求，不改动现有的日期与年份格式配置（保留 `month_header_format` 与 `date_time_format` 现有格式定义）。
2. **R4.2 其他界面文案统一中文化**：
   - 将按钮、菜单、对话框、空状态、元数据栏、纸张颜色等用户可见文案统一打磨为自然流畅的中文（同时保持资源键规范，兼容全部自动化测试）。

## Acceptance Criteria

- [ ] **AC1（极简卡片与顶栏）**：卡片右侧不再有冗余的铅笔按钮，仅保留删除按钮；ListView 点击无生硬方框底色；编辑页左上角支持返回箭头；菜单图标清晰现代。
- [ ] **AC2（无预设自由分类与动态筛选）**：无任何硬编码死板分类；用户可在编辑页自由输入新分类或点选已建分类；主界面可按用户已建分类动态筛选，且升级数据库不丢失原有笔记。
- [ ] **AC3（搜索高亮与智能空状态）**：输入搜索词时，匹配的卡片标题与正文摘要中关键字呈蓝色高光高亮；搜不到结果时显示“未找到匹配的笔记”而非“还没有笔记”。
- [ ] **AC4（日期格式不变与构建测试全绿）**：年份/时间戳格式保持不变，其他 UI 文案中文化，且 `./gradlew assembleDebug test compileDebugAndroidTestSources connectedDebugAndroidTest` 全部通过。
