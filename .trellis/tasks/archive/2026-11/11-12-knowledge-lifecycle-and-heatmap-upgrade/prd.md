# 知识生命周期闭环升级：类 GitHub 热力图、归档回收站与批量坞、漫步回顾与长图导出及模块化重构

## Goal

打破传统课程实验“纯文本增删改查 + 散装功能堆砌”的同质化现象，从真实知识管理痛点出发进行系统化需求分析，融合桌面端 `Memora (idea-snap)` 的**卡片生命周期流转与底部胶囊多选悬浮坞**、`flomo` 的**类 GitHub 记录热力图与每日随机漫步回顾**、以及**锤子便签**的**杂志级排版长图分享**，在纯 Android Platform SDK（API 11–23，零第三方库依赖）工程约束下，将 `NotePad` 打造为覆盖 **「无压捕捉（Capture）→ 秩序整理（Organize）→ 沉淀内化（Review & Share）」** 全闭环的个人灵感与效率笔记产品，同步完成大类模块化重构与规范化《需求分析与系统架构设计书》交付。

---

## Confirmed Repository Facts & Compatibility Constraints

1. **纯原生平台基线**（`app/build.gradle`）：`compileSdkVersion 23`，`minSdkVersion 11`，`targetSdkVersion 23`，零外部依赖（严禁引入 `androidx.*`、`android.support.*` 或第三方库）。
2. **Provider 契约与现有测试兼容**（`NotePad.java`，`NotePadProvider.java`，`NotePadProviderTest.java:253`）：
   - `NotePadProvider` 已配置 `android:authorities="com.google.provider.NotePad"` 与 `<grant-uri-permission android:pathPattern=".*" />`（`AndroidManifest.xml:34-38`）。
   - `NotePadProvider.query()` 对 `CONTENT_URI` 必须保持全表无隐式过滤语义，生命周期状态筛选统一由 UI 层 `selection` 参数控制，确保既有 Provider 测试 100% 兼容。
3. **测试套件与布局反射不变式**：
   - `res/layout/note_editor.xml:99` 硬编码引用 `com.example.android.notepad.NoteEditor$LinedEditText`，拆包时必须保留 `NoteEditor.LinedEditText` 静态内部类入口。
   - `NotePadActivityTest` 与 `NoteEditorTest` 直接调用的包级/公有方法（`highlightText`、`countTodos`、`backupNotesToFile`、`restoreNotesFromFile`、`deleteNoteById`、`toggleNotePin`、`setPaperColor`、`getCurrentColor`、`togglePinState`、`toggleCurrentLineTodo`）必须在原 Activity 上保留委托转发签名。

---

## Requirements

### R1: 数据库契约演进与全生命周期状态机 (Schema v4 -> v5)
- **R1.1 生命周期契约（`NotePad.java`）**：新增 `COLUMN_NAME_STATUS = "status"`（`INTEGER`）及状态常量 `STATUS_ACTIVE = 0`（活跃笔记）、`STATUS_ARCHIVED = 1`（已归档沉淀）、`STATUS_TRASHED = 2`（回收站待清理）。
- **R1.2 无损迁移与投影注册（`NotePadProvider.java`）**：`DATABASE_VERSION` 升至 `5`；`sNotesProjectionMap` 注册 `status`；`onCreate` 包含 `status INTEGER DEFAULT 0`；`onUpgrade` 移除 `oldVersion >= 4` 的破坏性删表分支，改为增量 `ALTER TABLE notes ADD COLUMN status INTEGER DEFAULT 0`，保证 v2/v3/v4 升级零数据丢失；`insert()` 默认填充 `STATUS_ACTIVE`。
- **R1.3 三态空间视图切换与安全回收站（`NotesList.java`）**：
  - 支持在 **「活跃笔记（默认）」**、**「归档库」**、**「回收站」** 三种工作空间视图间切换，顶栏标题与空状态文案随空间动态反馈。
  - 在「活跃笔记」或编辑器中执行删除时，默认移入「回收站」（`status = 2`，取消置顶防干扰）并支持一键恢复；在「回收站」中支持**恢复笔记**、**单条彻底物理删除**及**一键清空回收站**。
  - JSON 本地备份升级至 `version: 5`（含 `status` 字段），恢复时兼容旧版 v4 备份（缺省回退 `STATUS_ACTIVE`）。

### R2: 类 GitHub 记录热力图与数据洞察看板 (`HeatmapView` + Insights Panel)
- **R2.1 原生 Canvas 贡献热力图（`widget/HeatmapView.java`）**：
  - 基于纯原生 `Canvas` 绘制最近 **16 周 × 7 天（112 天）** 的记录活跃度矩阵，按每日新增/修改笔记频次渲染 5 级翡翠绿阶梯色块（严守 `onDraw` 零对象分配纪律）。
  - **点按日期联动筛选**：支持手指点击热力图任意日期格子高亮选中，主列表立即联动筛选该自然日（`00:00:00`–`23:59:59`）内创建或修改的笔记；再次点击同一格子或清除按钮恢复全量视图。
- **R2.2 多维知识统计卡片**：在主界面可折叠/展开的「数据洞察」头部面板（或独立洞察抽屉卡）中实时汇总非回收站笔记的 **累计笔记数、累计总字数、当前连续记录天数（Streak）、待办总完成率**。

### R3: Memora 同款多选模式与底部胶囊悬浮操作坞 (`BatchActionBarView`)
- **R3.1 多选模式与焦点安全勾选（`noteslist_item.xml`，`NotesList.java`）**：
  - 支持从顶栏「批量管理」入口进入多选模式（保留原有列表项长按上下文菜单兼容习惯，并在长按菜单提供「多选管理」与「归档/移入回收站」快捷项）。
  - 多选态下卡片左侧展示非抢焦点勾选指示器（`clickable="false"`，`focusable="false"`），点击整张卡片即切换选中态；退出多选态后恢复正常点击编辑与右侧图钉交互。
- **R3.2 底部圆角胶囊悬浮坞（`notes_list.xml`，`widget/BatchActionBarView.java`）**：
  - 复刻 `Memora` 交互，多选态时底部浮起胶囊操作栏，实时显示 `已选 N 项`，提供 **全选/取消、批量归档（或移出归档/恢复）、批量换色卡、批量移入回收站（回收站下为彻底删除）、退出多选**。

### R4: 每日「随机漫步」抽卡回顾、锤子风「精美长图分享」与快捷输入栏
- **R4.1 flomo 式「随机漫步（Random Walk）」回顾弹窗（`widget/RandomWalkDialog.java`）**：
  - 主界面提供「🎲 随机漫步」入口，从活跃与归档库中随机抽取历史笔记（优先权重倾向较早记录），展示距离今天的天数（如 `12 天前`）、色卡信纸样式、分类与正文摘要，支持 **「🎲 换一篇」**、**「✏️ 立即编辑/批注」**。
- **R4.2 锤子便签式离屏高清长图生成与零依赖分享（`util/NoteCardRenderer.java`，`NotePadProvider.java`）**：
  - 使用原生 `Bitmap` + `Canvas` + `StaticLayout` 将笔记渲染为高质感信纸长图：同步笔记专属 5 色护眼底色与精致边框、大标题、分类胶囊、多行正文（保留已完成待办 `☑` 删除线渲染）、底部修改时间与字数印章，并内置最大高度与 `RGB_565` 防 OOM 保护。
  - 在 `NotePadProvider` 扩展 `content://com.google.provider.NotePad/share_image/#` 只读 `openFile` 流式路由，配合 `FLAG_GRANT_READ_URI_PERMISSION` 实现**零 AndroidX 依赖的系统级图片分享**与保存预览弹窗。
- **R4.3 编辑器快捷输入辅助栏（`note_editor.xml`，`NoteEditor.java`）**：
  - 在编辑区提供轻量快捷输入条：一键切换/插入 `☐ 待办`、插入 `#标签 `、插入当前格式化时间戳、插入优雅分割线 `──────────`、以及一键预览/生成分享长图。

### R5: 模块化架构解耦与《需求分析与系统架构设计书》文档
- **R5.1 职责拆包重构**：将 `NotesList` 与 `NoteEditor` 中的通用逻辑按职责拆分为清晰子包：
  - `com.example.android.notepad.data.BackupRestoreHelper`（JSON v4/v5 序列化与去重恢复）
  - `com.example.android.notepad.data.NoteStatsHelper`（热力图日期分桶、连续天数、字数与待办率统计）
  - `com.example.android.notepad.util.TodoHelper`、`SearchHighlightHelper`、`CardColorHelper`、`NoteCardRenderer`、`NoteShareHelper`
  - `com.example.android.notepad.widget.HeatmapView`、`BatchActionBarView`、`RandomWalkDialog`
- **R5.2 规范设计文档与产品说明**：新建 `docs/需求分析与系统架构设计书.md`（完整阐述背景与 AI 时代设计理念、竞品吸收矩阵、三阶段闭环模型、生命周期状态机图、Schema v5 设计、核心自定义绘制算法与模块分层图），并同步更新根 `README.md`。

---

## Out of Scope

- 远程云端账号登录与社区广场（`Memora` 的在线市集依赖后端服务器，本实验保持纯本地离线高可靠运行）。
- 引入任何第三方开源库、AndroidX 或更改 `compileSdkVersion 23` 构建基线。
- 音频/视频富媒体录制解码及在线大模型 API 强依赖。

---

## Acceptance Criteria

- [ ] **AC1（Schema v5 与三态生命周期）**：数据库平滑升级至 v5，支持活跃（0）、归档（1）、回收站（2）流转、恢复与清空；旧版数据升级及 JSON v4/v5 备份恢复零丢失。
- [ ] **AC2（类 GitHub 热力图与联动筛选）**：主界面可展开包含 16 周 `Canvas` 热力图与 4 项核心指标的洞察面板；点击热力图日期格可准确筛选当日笔记并支持取消筛选。
- [ ] **AC3（Memora 底部胶囊批量坞）**：进入多选模式后底部浮起胶囊栏，支持全选、批量归档/恢复、批量设色、批量移入回收站/彻底删除，且正常模式下列表点击与右侧置顶图钉互不抢焦点。
- [ ] **AC4（随机漫步回顾 + 锤子风长图分享 + 快捷输入栏）**：支持「随机漫步」抽卡切换与跳转编辑；支持预览并生成信纸排版 PNG 长图并通过 `NotePadProvider.openFile` 调起系统图片分享；编辑器支持一键插入待办、标签、时间戳、分割线。
- [ ] **AC5（模块化架构、全量测试与设计文档）**：子包职责清晰，`./gradlew assembleDebug test compileDebugAndroidTestSources` 零错误通过，新增 Schema v5 / 热力图统计 / 长图渲染 / 生命周期单元测试或仪器测试完备，`docs/需求分析与系统架构设计书.md` 与 `README.md` 详实规范。
