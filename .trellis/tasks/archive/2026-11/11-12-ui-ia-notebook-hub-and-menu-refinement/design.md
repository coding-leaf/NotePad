# Technical Design — Notebook Hub Navigation, Empty-State Scoping, Secondary Insights Dialog & Context-Aware Menus

## 1. Layout & View Hierarchy Redesign

### 1.1 `res/layout/notes_list.xml` Scoping Fix (Fixing Issue 1, 2 & 3)
```
FrameLayout (root)
├── LinearLayout (vertical, match_parent)
│   ├── LinearLayout (@+id/top_navigation_row, height=50dp, horizontal)
│   │   ├── ImageButton (@+id/btn_notebook_hub, 36dp x 36dp rounded pill icon)
│   │   ├── HorizontalScrollView (@+id/category_filter_bar, weight=1, visible in WORKSPACE_ACTIVE)
│   │   │   └── LinearLayout (@+id/category_chips_container, horizontal)
│   │   └── LinearLayout (@+id/workspace_banner_bar, weight=1, visible in ARCHIVED / TRASHED)
│   │       ├── TextView (@+id/text_workspace_banner_title, weight=1, e.g. "已归档" / "最近删除")
│   │       └── TextView (@+id/btn_back_to_active, pill "返回全部笔记")
│   ├── View (1dp divider #E2E8F0)
│   ├── LinearLayout (@+id/filter_date_banner, visibility="gone", shown ONLY when heatmap date filter active)
│   │   ├── TextView (@+id/text_filter_date, weight=1)
│   │   └── TextView (@+id/btn_clear_date_filter)
│   └── FrameLayout (@+id/list_content_container, width=match_parent, height=0dp, weight=1)
│       ├── ListView (@android:id/list, match_parent)
│       └── LinearLayout (@android:id/empty, layout_gravity="center", clickable="false", focusable="false")
├── ImageButton (@+id/fab_add, bottom|right)
└── BatchActionBarView (@+id/batch_action_bar, bottom|center_horizontal, visibility="gone")
```
- Because `@android:id/empty` now lives inside `list_content_container` (`height=0dp, layout_weight=1`), Android's `ListActivity` toggles its visibility strictly inside the list viewport below all headers and banners. Overlapping headers is structurally impossible.

### 1.2 `widget/NotebookHubDialog.java` (ColorOS-Inspired Notebook Directory)
- Pure Android SDK `Dialog` / `AlertDialog` with custom programmatic/XML clean card layout (`#F5F6F8` light gray sheet background + white rounded `14dp` group cards):
  1. **Header bar**: Close button `✕`, title `笔记本`.
  2. **Card 1**: `全部笔记` row with total active count and chevron `›`.
  3. **Section header**: `我的笔记本` on left + clickable `新建` action on right (opens an input `AlertDialog` that creates/activates the new notebook category immediately or starts a new note in that category, plus stores custom empty notebooks in `SharedPreferences("notepad_notebooks")` so newly created notebooks appear immediately in both the Hub and `category_filter_bar` even when count is `0`!).
  4. **Card 2**: Dynamic list of custom notebooks (merged from DB distinct categories + `SharedPreferences` saved notebooks) with per-notebook active note counts.
  5. **Card 3**:
     - `默认笔记本（未分类）` + uncategorized active count
     - `已归档` + archived count
     - `最近删除` + trashed count

### 1.3 `widget/InsightsHeatmapDialog.java` (Moving Heatmap to Secondary Menu)
- Triggered from overflow menu `R.id.menu_insights`.
- Queries `NoteStatsHelper.computeStats(getContentResolver())`, renders the 4 metric cards + `HeatmapView` inside a padded card container (adding `8dp` horizontal padding & `2f * mDensity` right margin buffer inside `HeatmapView.onMeasure` so the 16th rightmost column selection border never clips).
- Tapping a cell updates a dialog status row (`2026-11-12 · 共 N 条记录`) with an immediate button **`筛选当天笔记`** (switches to `WORKSPACE_ACTIVE`, sets `mHeatmapDayStartMs / EndMs`, shows `filter_date_banner`, and dismisses the dialog).

---

## 2. Menu Deduplication & State Matrix (Issue 4)

### 2.1 `NotesList` ActionBar & Overflow Menu (`list_options_menu.xml`)
| Menu Item ID | Title | `showAsAction` | `WORKSPACE_ACTIVE` | `WORKSPACE_ARCHIVED` | `WORKSPACE_TRASHED` |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `menu_search` | 搜索 | `always\|collapseActionView` | Visible | Visible | Visible |
| `menu_insights` | 数据统计与热力图 | `never` | Visible | Visible | **Hidden** |
| `menu_random_walk` | 随机漫步 | `never` | Visible | **Hidden** | **Hidden** |
| `menu_batch_mode` | 批量管理 / 退出批量 | `never` | Visible (if count>0 or batch) | Visible (if count>0 or batch) | Visible (if count>0 or batch) |
| `menu_sort` | 排序方式 ▶ | `never` | Visible | Visible | **Hidden** |
| `menu_backup_restore` | 备份与恢复 | `never` | Visible | **Hidden** | **Hidden** |
| `menu_paste` | 粘贴为笔记 | `never` | Visible iff clipboard has clip | **Hidden** | **Hidden** |
| `menu_empty_trash` | 清空最近删除 | `never` | **Hidden** | **Hidden** | Visible (enabled if count>0) |

*(Removed redundant items: `menu_category_filter`, `menu_workspace`, `menu_add`.)*

### 2.2 `NoteEditor` Layout & Menu Deduplication
- **Layout (`note_editor.xml`)**:
  - Metadata row keeps `note_meta` + `btn_category_chip`.
  - Quick accessory bar (`editor_quick_bar`) consolidates the single todo button using ID `@+id/btn_todo_toggle` (`☐ 待办`), `@+id/btn_quick_tag` (`# 标签`), `@+id/btn_quick_time` (`🕒 时间`), `@+id/btn_quick_divider` (`── 分割线`), `@+id/btn_quick_image` (`🖼️ 生成长图`). Removes the duplicate second todo button.
- **Editor Menu (`editor_options_menu.xml`)**:
  - Removes duplicate `menu_category` (already on `btn_category_chip`) and duplicate `menu_share_image` (already on `btn_quick_image` and inside `menu_share` dialog).
  - When `mCurrentStatus == STATUS_TRASHED`: editor sets title/body read-only hint or hides `editor_quick_bar`, hides `menu_pin`, `menu_bg_color`, `menu_share`, `menu_archive`, and shows `menu_restore_note` (`恢复笔记`) + `menu_delete` (`彻底删除`).
  - When `mState == STATE_INSERT`: hides `menu_archive` and `menu_restore_note`.
