# Issue #1 (Residual Emojis) & Issue #4 (UI Style Inconsistency) Codebase Audit

**Scope**: Read-only audit of `app/src/main/` (Java, XML layouts, menus, strings, drawables, colors, styles/themes).  
**Primary Design System**: Warm/monochrome high-contrast paper-ink minimalist aesthetic (OPPO/ColorOS Notes style).

---

## Discovered `.trellis/spec/` Paths

For curating `implement.jsonl` / `check.jsonl`:
- `.trellis/spec/backend/index.md`
- `.trellis/spec/backend/directory-structure.md`
- `.trellis/spec/backend/database-guidelines.md`
- `.trellis/spec/backend/error-handling.md`
- `.trellis/spec/backend/logging-guidelines.md`
- `.trellis/spec/backend/quality-guidelines.md`
- `.trellis/spec/guides/index.md`
- `.trellis/spec/guides/code-reuse-thinking-guide.md`
- `.trellis/spec/guides/cross-layer-thinking-guide.md`

---

## 1. Primary Design System Tokens (Baseline)

Verified from `app/src/main/res/values/colors.xml`, `colors_editor.xml`, `colors_cards.xml`, `styles.xml`, `dimens_editor.xml`, `notes_list.xml`, `note_editor.xml`, `NotebookHubDialog.java`, `InsightsHeatmapDialog.java`, `RandomWalkDialog.java`, `CardColorHelper.java`, and `BatchActionBarView.java`:

| Category | Token / Resource | Value | Usage |
|---|---|---|---|
| **Page / Dialog Canvas** | `window_background` / `surface_subtle` | `#F7F7F8` | `NotesList` root, `ActionBar`, `NotebookHubDialog`, `InsightsHeatmapDialog`, `RandomWalkDialog` |
| **Card / Sheet / Editor Surface** | `surface_white` / `card_white_fill` / `editor_panel_bg` | `#FFFFFF` | `NoteEditor` default surface, bottom sheets, list cards, inner cards |
| **Secondary Neutral Fill** | `surface_chip` / `editor_sheet_close_bg` / `editor_cell_bg` | `#ECEEF2` / `#F2F3F5` / `#F5F5F7` | Unselected chips, icon buttons, close button circle/square, format grid cells |
| **Hairlines & Borders** | `divider_line` / `card_white_stroke` / `editor_panel_border` | `#ECEEF2` (`1dp`) | Card borders, sheet top border, drawer card dividers (`14dp` inset) |
| **Primary Ink / Active Fill** | `text_primary` / `editor_ink_primary` / `primary` | `#1A1A1A` / `#1F1F23` | Headings, active chips, FAB (`bg_fab`), selected card border, primary dialog buttons |
| **Secondary / Hint Ink** | `text_secondary` / `text_muted` / `text_hint` | `#666B75` / `#999EA8` | Subtitles, card summaries, timestamps, negative dialog buttons |
| **Warm Selection / Highlight** | `editor_cell_selected_bg` / `editor_slash_badge_bg` / `surface_banner_blue` | `#FFF4D9` (plus `#66FFE58F` in `RichTextSpanHelper`) | Selected format cells, slash badges, `NotebookHubDialog` active row, date filter banner |
| **Semantic Status** | `editor_danger_text` / `text_teal` | `#DC2626` / `#15803D` | Permanent delete text, todo completion accent |
| **Corner Radii** | `editor_sheet_corner_radius` / `editor_dock_radius` | `18dp` (sheets), `12dp` (dialogs/cards/popups/batch bar), `10dp` (inner cards/swatches), `8dp` (chips/buttons), `24dp` (floating dock) | Consistent rounded paper geometry across modern components |
| **Iconography** | `sidebar_ic_*`, `editor_ic_*`, `ic_search_ink`, `card_ic_check` | `1.5–2dp` stroke vector icons in `#1A1A1A` / `#555B66` | Monochrome line icons replacing emojis |

---

## 2. Issue #1 — Complete Residual Emoji & Pictograph Inventory

### 2A. User-Visible Decorative Emojis (Should Be Removed / Replaced with Vector Icons or Clean Text)

| # | File & Line | Resource / Symbol | Exact Content | Where Rendered |
|---|---|---|---|---|
| 1 | `app/src/main/res/values/strings.xml:66` | `pinned_section_header` | `📌 置顶笔记` (`📌` U+1F4CC) | `NotesList` pinned section header (`NotesList.java:427`) |
| 2 | `app/src/main/res/values/strings.xml:142` | `workspace_banner_archived` | `📦 已归档 · %1$d 篇` (`📦` U+1F4E6) | `NotesList` top workspace banner (`NotesList.java:916`) |
| 3 | `app/src/main/res/values/strings.xml:143` | `workspace_banner_trashed` | `🗑️ 最近删除 · %1$d 篇` (`🗑️` U+1F5D1+FE0F) | `NotesList` top workspace banner (`NotesList.java:919`) |
| 4 | `app/src/main/res/values/strings.xml:163` | `menu_insights` | `📊 数据统计与热力图` (`📊` U+1F4CA) | `NotesList` overflow menu (`list_options_menu.xml:12`) — **Screenshot 1** |
| 5 | `app/src/main/res/values/strings.xml:164` | `menu_random_walk` | `🎲 随机漫步` (`🎲` U+1F3B2) | `NotesList` overflow menu (`list_options_menu.xml:17`) — **Screenshot 1** |
| 6 | `app/src/main/res/values/strings.xml:165` | `menu_batch_mode` | `☑ 批量管理` (`☑` U+2611) | `NotesList` overflow & context menus (`list_options_menu.xml:22`, `list_context_menu.xml:12`) |
| 7 | `app/src/main/res/values/strings.xml:191` | `insights_dialog_title` | `📊 数据统计与记录热力图` (`📊` U+1F4CA) | `InsightsHeatmapDialog.java:109` (currently stripped at runtime via `stripLeadingEmoji`, still dirty in XML) |
| 8 | `app/src/main/res/values/strings.xml:203` | `insights_filter_active_format` | `📅 日期筛选：%1$s (%2$d 篇)` (`📅` U+1F4C5) | `NotesList` active date filter banner (`NotesList.java:816`) |
| 9 | `app/src/main/res/values/strings.xml:212` | `menu_share_image` | `🖼️ 生成长图分享` (`🖼️` U+1F5BC+FE0F) | Unused resource in `strings.xml` |
| 10 | `app/src/main/res/values/strings.xml:213` | `share_dialog_image` | `🖼️ 分享排版长图 (杂志级笔记卡)` (`🖼️`) | `NoteShareHelper.showShareDialog` (`NoteShareHelper.java:134`) |
| 11 | `app/src/main/res/values/strings.xml:214` | `share_dialog_text` | `📝 分享纯文本笔记` (`📝` U+1F4DD) | `NoteShareHelper.showShareDialog` (`NoteShareHelper.java:135`) |
| 12 | `app/src/main/res/values/strings.xml:215` | `share_dialog_copy` | `📋 复制完整文本到剪贴板` (`📋` U+1F4CB) | `NoteShareHelper.showShareDialog` (`NoteShareHelper.java:136`) |
| 13 | `app/src/main/res/values/strings.xml:225` | `quick_insert_image` | `🖼️ 长图` (`🖼️`) | `contentDescription` in `note_editor.xml:869` |
| 14 | `app/src/main/res/values/strings.xml:239` | `random_walk_dialog_title` | `🎲 随机漫步 · 历史回顾` (`🎲`) | `RandomWalkDialog.java:257` (stripped at runtime via `stripLeadingEmoji`, still dirty in XML) |
| 15 | `app/src/main/res/values/strings.xml:243` | `random_walk_meta_format` | `🎲 %1$s  ·  %2$s` (`🎲`) | **Rendered unstripped** inside `RandomWalkDialog.java:167` |
| 16 | `app/src/main/res/values/strings.xml:245` | `random_walk_edit` | `✏️ 编辑笔记` (`✏️` U+270F+FE0F) | **Rendered unstripped** on positive button (`RandomWalkDialog.java:269`) |
| 17 | `app/src/main/res/values/strings.xml:246` | `random_walk_next` | `🎲 换一篇` (`🎲`) | **Rendered unstripped** on neutral button (`RandomWalkDialog.java:278`) |
| 18 | `app/src/main/java/.../widget/CategoryPickerDialog.java:197` | `show(...)` | `"\uD83D\uDCE5"` (`📥`) | "未分类" row icon — **Screenshot 5** |
| 19 | `app/src/main/java/.../widget/CategoryPickerDialog.java:264` | `show(...)` | `"\uD83D\uDCD3"` (`📓`) | Custom category row icon |
| 20 | `app/src/main/java/.../widget/CategoryPickerDialog.java:548` | `resolvePresetIcon(0)` | `"\uD83D\uDCBC"` (`💼`) | "工作" row icon — **Screenshot 5** |
| 21 | `app/src/main/java/.../widget/CategoryPickerDialog.java:549` | `resolvePresetIcon(1)` | `"\uD83C\uDF3F"` (`🌿`) | "生活" row icon — **Screenshot 5** |
| 22 | `app/src/main/java/.../widget/CategoryPickerDialog.java:550` | `resolvePresetIcon(2)` | `"\uD83D\uDCDA"` (`📚`) | "学习" row icon — **Screenshot 5** |
| 23 | `app/src/main/java/.../widget/CategoryPickerDialog.java:551` | `resolvePresetIcon(3)` | `"\uD83D\uDCA1"` (`💡`) | "灵感" row icon — **Screenshot 5** |
| 24 | `app/src/main/java/.../widget/CategoryPickerDialog.java:552` | `resolvePresetIcon(4)` | `"\u2705"` (`✅`) | "待办" row icon — **Screenshot 5** |
| 25 | `app/src/main/java/.../widget/CategoryPickerDialog.java:557` | `resolvePresetIcon(default)` | `"\uD83D\uDCC1"` (`📁`) | Fallback preset category icon |
| 26 | `app/src/main/java/.../util/NoteCardRenderer.java:260` | `renderCardInternal(...)` | `"🏷️ " + category + "  ·  " + dateStr` (`🏷️` U+1F3F7+FE0F) | Rendered onto exported PNG long-image card |
| 27 | `app/src/main/java/.../util/NoteCardRenderer.java:262` | `renderCardInternal(...)` | `"📅 " + dateStr` (`📅` U+1F4C5) | Rendered onto exported PNG long-image card |

### 2B. Functional / Typographic Unicode Symbols (Keep or Review Separately — Do NOT Blindly Strip)

| File & Line | Resource / Constant | Symbol | Role |
|---|---|---|---|
| `TodoHelper.java:43,46` & `NoteEditor.java:126,128` | `TODO_UNCHECKED_PREFIX`, `TODO_CHECKED_PREFIX` | `\u2610 ` (`☐`), `\u2611 ` (`☑`) | Persisted note body syntax for interactive todo checkboxes (also `strings.xml:89,90,223`) |
| `TodoHelper.java:49` & `strings_editor_format.xml:56` | `BULLET_PREFIX`, `slash_badge_bullet` | `\u2022 ` (`•`) | Bullet list prefix & slash menu badge |
| `strings_cards_sidebar.xml:8` & `NotesList.java:460-469` | `color_section_header_format` | `● %1$s` | Colored dot indicator for sort-by-color section headers |
| `strings.xml:204,236` | `insights_clear_filter`, `batch_action_close` | `✕` (U+2715) | Close / clear symbol (`InsightsHeatmapDialog:117`, `BatchActionBarView:180`) |
| `CategoryPickerDialog.java:527` | `createCategoryRow(...)` | `\u2713` (`✓`) | Selected checkmark (replace with `card_ic_check` or ink icon) |

*Note*: `InsightsHeatmapDialog.java:373` and `RandomWalkDialog.java:319` contain workaround `stripLeadingEmoji(...)` methods that can be removed once `strings.xml` is cleaned.

---

## 3. Issue #4 — Deep Inspection of `CategoryPickerDialog` ("选择分类")

File: `app/src/main/java/com/example/android/notepad/widget/CategoryPickerDialog.java` (pure programmatic View construction, no XML layout).

1. **Why `+ 添加分类` pill text is clipped / tight against borders (`createAddCategoryButton`, lines 409–435)**:
   - Line 418–422 calls `btn.setPadding(12dp, 6dp, 12dp, 6dp)`.
   - Line 430 subsequently calls `btn.setBackground(new InsetDrawable(pillBg, 0, insetV, 0, insetV))` (`insetV = 6dp`, `pillBg` is a `GradientDrawable` with no padding).
   - In Android's `View.setBackground(Drawable)`, calling `setBackground` queries `drawable.getPadding(Rect)`. Because `InsetDrawable` has non-zero top/bottom insets, `getPadding` returns `true` with `Rect(0, 6dp, 0, 6dp)`, **overwriting the `TextView`'s padding and resetting `paddingLeft` and `paddingRight` to `0px`**.
   - Combined with default `WRAP_CONTENT` layout params (`headerRow.addView(btnAddCategory)` at line 173), the pill stroke hugs `+ 添加分类` with zero horizontal inner padding.
2. **Where all the blue colors come from (`CategoryPickerDialog.java`)**:
   - Line 412: `btn.setTextColor(0xFF2563EB)` (`+ 添加分类` text)
   - Line 427: `pillBg.setColor(0xFFEFF6FF)` (`+ 添加分类` pill fill)
   - Line 428: `pillBg.setStroke(..., 0xFFBFDBFE)` (`+ 添加分类` pill border)
   - Line 485: `row.setBackgroundColor(isSelected ? 0xFFEFF6FF : 0xFFFFFFFF)` (selected row highlight)
   - Line 507: `nameView.setTextColor(isSelected ? 0xFF2563EB : 0xFF1E293B)` (selected row text)
   - Line 528: `checkView.setTextColor(0xFF2563EB)` (selected `\u2713` checkmark)
3. **Where the emojis come from**:
   - Lines 197, 264, 548–552, 557 (see Inventory #18–25 above). By contrast, `NotebookHubDialog.java` (`createHubRow`, lines 1778–1828) uses `18dp` monochrome vector icons (`sidebar_ic_uncategorized`, `sidebar_ic_folder`) tinted `#1A1A1A` / `#555B66`.
4. **Old-style white card, sharp dividers, and cool-Slate palette**:
   - Root container (`:141`) uses `0xFFF8FAFC` (cool slate) instead of `#F7F7F8` (`window_background`).
   - Header (`:149`) & bottom cancel bar (`:304`) use flat `#FFFFFF` bands separated by full-bleed `1dp` `#E2E8F0` sharp dividers (`:179`, `:294`), giving an older Material/Settings card feel rather than `InsightsHeatmapDialog` (`12dp` `#F7F7F8` shell, `#ECEEF2` stroke, top-right `#F2F3F5` close button) or `NotebookHubDialog` (`10dp` `#FFFFFF` cards, `1dp #ECEEF2` stroke, `14dp`-inset `#ECEEF2` hairlines, `#FFF4D9` warm selection tint + `RippleDrawable`).
   - Inner cards (`:571, 574`) use `14dp` radius + `#E2E8F0` stroke; row dividers (`:589`) use `#F1F5F9`; section labels (`:447`) use `#64748B`; unselected text (`:507`) uses `#1E293B`.
   - Nested `showAddCategoryDialog` (`:349–400`) uses a raw `AlertDialog.Builder` with no rounded `#FFFFFF` window background, no `UiInsetsHelper.applyResponsiveDialogWindow`, and no `#1F1F23`/`#666B75` button colors (unlike `NotebookHubDialog.showAddNotebookDialog` at `:1635–1657`).

---

## 4. Global UI Style Inconsistency Audit (`app/src/main/`)

| # | Component / File & Lines | Current Visual Style | Inconsistency vs. Primary Design System |
|---|---|---|---|
| 1 | `CategoryPickerDialog.java:128-595` | `#2563EB` / `#EFF6FF` / `#BFDBFE` blue, emojis, `#F8FAFC` / `#E2E8F0` / `#64748B`, full-bleed sharp dividers, `0dp` horiz-padded pill button, raw nested `AlertDialog` | **High**: Breaks warm paper-ink palette, icon style, card/divider tokens, and has padding clipping bug. |
| 2 | `SearchHighlightHelper.java:38, 70-75` | `BackgroundColorSpan(0xFFDBEAFE)` + `ForegroundColorSpan(0xFF2563EB)` bold | **High (Active Runtime)**: Search keyword matches on `NotesList` cards highlight in bright blue instead of warm amber/ink (`#FFF4D9` / `#66FFE58F` + `#1A1A1A`). |
| 3 | `res/drawable/bg_icon_button.xml:5` (used by `noteslist_item.xml:197`) | `state_pressed` fill `#E0E7FF` (periwinkle blue) | **Medium (Active Runtime)**: Tapping pin button on note cards flashes blue instead of neutral ink (`#121A1A1A` / `#EAECEF` / `RippleDrawable`). |
| 4 | `res/drawable/ic_checkbox_checked.xml:8`, `ic_pin_active.xml:8`, `ic_pin_inactive.xml:8`, `ic_empty_notes.xml:8`, `ic_checkbox_unchecked.xml:8` | `ic_checkbox_checked` & `ic_pin_active` fill `#2563EB`; `ic_pin_inactive`, `ic_empty_notes`, `ic_checkbox_unchecked` fill `#94A3B8` | **Medium**: `ic_pin_active` is masked at runtime (`NotesList.java:621` `0xFF1F1F23`), while `NoteEditor` uses `editor_ic_pin_active.xml` (`#FFD97706` amber). Slate `#94A3B8` differs slightly from `text_hint` (`#999EA8`). `ic_checkbox_checked` is unused in `NotesList` (replaced by `card_ic_check` `#1F1F23`), but remains blue in `drawable/`. |
| 5 | `res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml` | `#2563EB` / `#1D4ED8` / `#3B82F6` / `#60A5FA` / `#93C5FD` | **Medium**: App launcher icon is still Material blue rather than paper-ink. |
| 6 | Orphaned legacy drawables (`bg_fab_add.xml`, `bg_format_toggle.xml`, `bg_format_toggle_touch.xml`, `bg_tag_pill.xml`, `bg_tag_pill_touch.xml`, `bg_note_card.xml`, `bg_notebook_hub_btn.xml`, `bg_notebook_hub_btn_touch.xml`, `ic_note_doc.xml`, `ic_notebook_hub.xml`) | Blue (`#2563EB` / `#DBEAFE` / `#93C5FD` / `#3B82F6`) & cool Slate (`#F1F5F9` / `#CBD5E1` / `#E2E8F0`) | **Low (Dead Assets)**: Unreferenced legacy drawables left in `res/drawable/` after prior redesigns (except `bg_notebook_hub_btn_touch` -> `bg_notebook_hub_btn` and `bg_tag_pill_touch` -> `bg_tag_pill`, which only reference each other). |
| 7 | `NoteEditor.showTagDialog()` (`NoteEditor.java:2760-2846`) | Raw `AlertDialog.Builder`, `#64748B` label (`:2779`), default `EditText` underline & system `CheckBox` | **Medium**: Visually plain system dialog; no `12dp` `#FFFFFF`/`#F7F7F8` window styling, no `applyResponsiveDialogWindow`, cool slate `#64748B` instead of `#666B75`, no ink button tinting. |
| 8 | `NotebookHubDialog.showDeleteCategoryDialog()` (`NotebookHubDialog.java:1707-1723`) | Raw `AlertDialog.Builder` without custom rounded bg or button colors | **Medium**: Directly contradicts `showAddNotebookDialog` in the same file (`:1635-1657`), which applies `12dp` `#FFFFFF` rounded window, `applyResponsiveDialogWindow`, and `#1F1F23`/`#666B75` button colors. |
| 9 | Unstyled `AlertDialog.Builder` confirmations & list pickers: `NoteEditor.confirmAndDeleteNote` (`:3411,3424`), `NotesList.handleBatchDeleteOrTrash` (`:1522`), `NotesList.emptyTrash` (`:1662`), `NotesList.confirmAndDeleteNote` (`:1724`), `NotesList.showBackupRestoreDialog` (`:2114`), `NoteShareHelper.showShareDialog` (`:139`) | Raw `AlertDialog.Builder` with default system window & `.setItems(...)` sharp plain list | **Medium**: Standard Material Light dialogs without `12dp` rounded paper card window, `applyResponsiveDialogWindow`, destructive `#DC2626` confirm styling, or modern card-row item styling (plus emoji prefixes in `showShareDialog`). |
| 10 | `TitleEditor.java` + `res/layout/title_editor.xml` + `styles.xml:33-38` (`AppDialogTheme`) | `Theme.Material.Light.Dialog` Activity with default system dialog frame, raw `EditText`, and borderless `Button` | **Low (Legacy Entry)**: Uses legacy Material dialog appearance if launched via `EDIT_TITLE` intent. |
| 11 | `res/menu/editor_options_menu.xml` + `ic_action_save.xml`, `ic_action_pin.xml`, `ic_action_palette.xml`, `ic_action_share.xml`, `ic_action_delete_white.xml` | Menu items specify `#FFFFFF` (white) vector icons | **Low**: `NoteEditor.showMoreOptionsPopup()` (`:2107`) uses `PopupMenu` (icons hidden by default), so mostly latent, but white icons clash with the light `#FFFFFF` / `#1A1A1A` theme if ever shown. |
| 12 | `NoteCardRenderer.java:129,134,138,225` | Canvas bg `0xFFF4F6F9`, title `0xFF1D2129`, meta `0xFF86909C`, body `0xFF334155` | **Low-Medium**: Exported long-image card uses cool slate tones (plus `🏷️`/`📅` emojis at `:260,262`) instead of warm paper-ink (`#F7F7F8`, `#1A1A1A`, `#999EA8`, `#666B75`). |
| 13 | Token naming & minor hex drift: `colors.xml:11` (`surface_banner_blue` = `#FFF4D9`); `NotesList.java:998-1003,1073-1078` (`#4B5563` chip text); `TodoHelper.java:474` (`#94A3B8`); `NoteEditor.java:2729` (`#555B66`) | Misnamed color token (`_blue` for warm yellow) & slight cool-gray hex variations (`#4B5563`, `#555B66`, `#94A3B8` vs `#666B75`, `#999EA8`) | **Low**: Functional today, but cleaning up token names and unifying gray/close-button patterns across `InsightsHeatmapDialog`, `RandomWalkDialog`, and `CategoryPickerDialog` will eliminate drift. |
