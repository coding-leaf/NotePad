# Research: Locale, Month Header, 15 Screenshots, Seed Process & APK Audit

- **Query**: Audit date/month/UI English strings in code & tests, visually inspect all 15 screenshots under `docs/screenshots/`, investigate original screenshot capture & seed data, and audit README/docs cross-references + APK packaging configuration.
- **Scope**: `app/src/main/java/**`, `app/src/main/res/**`, `app/src/androidTest/**`, `docs/screenshots/*.png`, `README.md`, `docs/需求分析与系统架构设计书.md`, `app/build.gradle`, `.gitignore`, `.trellis/tasks/archive/2026-11/11-27-readme-alignment/**`.
- **Date**: 2026-11-28

---

## 1. Date / Month / UI English Localization Audit (Code & Tests)

### 1.1 Root Cause of English Month Headers

- `app/src/main/res/values/strings.xml:50`:
  ```xml
  <string name="month_header_format">MMMM yyyy</string>
  ```
- `app/src/main/java/com/example/android/notepad/NotesList.java:453-454`:
  ```java
  final SimpleDateFormat monthFormat = new SimpleDateFormat(
          getString(R.string.month_header_format), Locale.getDefault());
  ```
  Used in `NotesList.java:502,527` (`bindView()`) to generate month section headers (`R.id.text_month_header`) when sorted by modification date.
- **Why it renders English**: On an `en_US` device/emulator (such as `Pixel_8` AVD), `MMMM yyyy` with `Locale.getDefault()` outputs `November 2026` / `October 2026`. Even on `zh_CN`, `MMMM yyyy` outputs month-first `十一月 2026` instead of idiomatic Chinese `2026年11月`.
- **Recommended fix**: Change `month_header_format` in `app/src/main/res/values/strings.xml:50` to `yyyy年M月` (e.g., `2026年11月`, `2026年10月`, `2026年9月`) or `yyyy年MM月` (e.g., `2026年11月`, `2026年09月`). Because the pattern uses numeric year/month fields with literal Chinese characters `年`/`月`, it outputs Chinese month headers even on an `en_US` AVD. Optionally pass `Locale.CHINA` (or keep `Locale.getDefault()`, which is safe for `en_US`/`zh_CN` and satisfies Android Lint `SimpleDateFormat`).

### 1.2 All `SimpleDateFormat` / `Locale` / `Calendar` Usages in Codebase

| File:Line | Pattern / Usage | Locale | User-Visible Output | Status |
| :--- | :--- | :--- | :--- | :--- |
| `app/src/main/res/values/strings.xml:50` & `NotesList.java:453-454` | `R.string.month_header_format` (`"MMMM yyyy"`) | `Locale.getDefault()` | `November 2026` / `October 2026` | **Needs fix** → `yyyy年M月` (or `yyyy年MM月`) |
| `app/src/main/res/values/strings.xml:51` & `NotesList.java:455-456` | `R.string.date_time_format` (`"yyyy.MM.dd HH:mm"`) | `Locale.getDefault()` | `2026.11.27 07:45` | Clean (numeric) |
| `app/src/main/java/com/example/android/notepad/NoteEditor.java:727-728` | `R.string.date_time_format` (`"yyyy.MM.dd HH:mm"`) | `Locale.getDefault()` | `2026.11.27 06:20 · 151 字` | Clean (numeric) |
| `app/src/main/java/com/example/android/notepad/util/NoteCardRenderer.java:256` | `"yyyy.MM.dd HH:mm"` | `Locale.getDefault()` | Exported long-image card timestamp | Clean (numeric) |
| `app/src/main/java/com/example/android/notepad/widget/RandomWalkDialog.java:166` | `"yyyy.MM.dd"` | `Locale.getDefault()` | `6 天前 · 2026.11.22` | Clean (numeric) |
| `app/src/main/java/com/example/android/notepad/data/NoteStatsHelper.java:165` | `"yyyy-MM-dd"` | `Locale.US` | Heatmap internal key & `2026-11-23 · 共 N 条记录` | Clean (numeric ISO-like) |
| `app/src/main/java/com/example/android/notepad/NotesList.java:2616` | `String.format(Locale.getDefault(), R.string.restore_success_format, count)` | `Locale.getDefault()` | `已从备份成功恢复/同步 N 条笔记` | Clean |

### 1.3 Other UI Strings & Hardcoded Text Audit

- **Zero hardcoded English UI text** in `app/src/main/java/**`, `app/src/main/res/layout/**`, or `app/src/main/res/menu/**`.
- **Heatmap weekday labels** (`app/src/main/res/values/strings.xml:267-275`, consumed by `HeatmapView.java:154,284-287`): Already pure Chinese (`日`, `一`, `二`, `三`, `四`, `五`, `六`; renders `一`/`三`/`五` and legend `低`/`高`).
- **Intentional brand / technical / glyph strings in `res/values/strings*.xml`** (keep as-is):
  - `strings.xml:18` `app_name`: `NotePad`
  - `strings.xml:83` `menu_sort_title`: `按标题 (A–Z)`
  - `strings.xml:136` `backup_action_export`: `备份全部笔记到本地 (JSON)`
  - `strings.xml:226-227` `card_brand_header` / `card_footer_format`: `NOTEPAD · 知识笔记`, `NotePad  ·  %1$d 字`
  - `strings_editor_format.xml:41-45,51-54`: Standard editor glyphs `B`, `I`, `U`, `S`, `A`, `H1`, `H2`, `H3`, `Aa`
- **System string fallback**: `NotePadProvider.java:499` and `NoteEditor.java:3198,3712` use `android.R.string.untitled` (resolves to `<Untitled>` on `en_US`). Keep untouched because `NotePadProviderTest` / `NoteEditorTest` and `quality-guidelines.md` rely on this contract, and none of the demo notes are untitled.

### 1.4 `androidTest` Dependency Audit

- `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java:349-353`: Checks `R.id.text_month_header` against `R.string.pinned_section_header` (pinned note only).
- `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java:1225-1236`: Checks `R.id.text_month_header` against `R.string.color_section_header_format` (color sort mode only).
- **Result**: **No existing `androidTest` asserts `MMMM yyyy` or any month header text format.** Changing `month_header_format` will break 0 tests. Adding a JUnit 3 assertion in `NotePadActivityTest` verifying the Chinese `yyyy年M月` (or `yyyy年MM月`) month header rendering is recommended as regression coverage.

---

## 2. Visual Audit of All 15 Screenshots (`docs/screenshots/`)

**Summary**: **7 of 15 screenshots** contain unintended English UI text (exclusively `November 2026` / `October 2026` month headers — including two subtle edge leaks behind dimmed dialogs in `13` and `15`). **8 of 15 screenshots** are completely clean.

| # | Filename | Unintended English UI Text? | Exact Findings (UI Chrome vs. Note Content) | Action |
| :---: | :--- | :---: | :--- | :--- |
| 01 | `01-list-timestamp-and-month.png` | **YES** | Prominent **`November 2026`** month header above card #3. (Tech terms `Android`, `SQLite`, `Schema v6`, `ViewHolder`, `RippleDrawable` are legitimate note content.) | **Recapture** |
| 02 | `02-search-highlight.png` | **YES** | Prominent **`November 2026`** month header above card #2. (Query `Android` is search input.) | **Recapture** |
| 03 | `03-ui-paper-theme-and-pattern.png` | No | Pure Chinese UI (`完成`, `外观`, `纸张配色`, `信纸底纹`, `无纹/横线/点阵`). Tech terms `Android SDK`, `README`, `#Android` are note content. | Keep |
| 04 | `04-notebook-drawer.png` | No | Pure Chinese UI (`笔记分类`, `全部笔记`, `我的分类`, `已归档`, `最近删除`). Solid left drawer fully covers the left-aligned month header on the underlying list. | Keep |
| 05 | `05-tag-filter-popup.png` | **YES** | Prominent **`November 2026`** month header visible on list below the tag popup. (Popup itself is pure Chinese; `#Android`, `#SQLite` are user tags.) | **Recapture** |
| 06 | `06-editor-richtext-and-todo.png` | No | Pure Chinese UI (`完成`, `格式`, `标题/副标题/小标题/正文/注释`, `清除`) + standard formatting glyphs (`B/I/S/A/U`). | Keep |
| 07 | `07-batch-action-and-pinned.png` | **YES** | Prominent **`November 2026`** month header between pinned and unpinned sections. (Batch dock is pure Chinese.) | **Recapture** |
| 08 | `08-recycle-bin-workspace.png` | **YES** | Prominent **`November 2026`** month header at top of trash list. (Header banner `最近删除 · 2 篇` and `返回全部笔记` are pure Chinese.) | **Recapture** |
| 09 | `09-insights-heatmap.png` | No | Pure Chinese UI (`数据统计与记录热力图`, `一/三/五`, `低/高`). Dialog completely covers the `November 2026` header behind it; no English month text peeks out. | Keep |
| 10 | `10-search-empty-state.png` | No | Pure Chinese UI (`未找到匹配的笔记`, `请尝试其他搜索词或切换笔记本分类`). `NotFoundXYZ` is intentional test query. | Keep |
| 11 | `11-editor-category-picker.png` | No | Pure Chinese UI (`选择分类`, `+ 添加分类`, `未分类`, `预设分类`, `取消`). | Keep |
| 12 | `12-sort-by-color-grouping.png` | No | Pure Chinese UI (`置顶笔记`, `● 护眼绿`, `● 雾霭紫`). Color sort replaces month headers with color headers. | Keep |
| 13 | `13-random-walk-review.png` | **YES (subtle)** | Dialog itself is pure Chinese, **but dimmed background leaks `October 2026` at bottom-left edge** and **`N` (from `November 2026`) at middle-left margin**! | **Recapture** |
| 14 | `14-share-and-long-image.png` | No | Pure Chinese UI (`分享/导出笔记`, `分享排版长图 (杂志级笔记卡)`, `分享纯文本笔记`, `复制完整文本到剪贴板`, `取消`) over `NoteEditor`. | Keep |
| 15 | `15-backup-and-restore.png` | **YES (subtle)** | Dialog itself is pure Chinese (`JSON` is legitimate format term), **but dimmed background leaks `October 2026` at bottom-left edge** and **`N` (from `November 2026`) at middle-left margin**! | **Recapture** |

---

## 3. Original Screenshot Capture Process & Demo Seed Data

### 3.1 How Screenshots Were Captured

- **No committed seed script or SQL file exists** in the repo.
- Per `.trellis/tasks/archive/2026-11/11-27-readme-alignment/implement.md:5-20` and `design.md:94-109`:
  - **Device**: `Pixel_8` AVD (`1080×2400 @ 420dpi`, Android 16 / API 36, `D:\computerstudy\AndroidSDK\emulator\emulator.exe -list-avds` confirms `Pixel_8` is available; currently powered off, `adb devices` empty).
  - **Method**: Demo notes were inserted at runtime via `adb shell` (`content insert` / `sqlite3` on `note_pad.db`), UI states triggered with `adb shell am start` / `uiautomator dump` + `adb shell input tap`, and captured via `adb exec-out screencap -p > docs/screenshots/<name>.png`.
  - **Two capture batches**:
    - Batch 1 (`01`–`09`, commit `ec1c8d7`, 2026-11-27): 6 active + 5 archived + 2 trashed notes (Heatmap shows `11 累计笔记`, `1056 累计字数`, `7天 连续记录`, `87% 待办完成率`).
    - Batch 2 (`10`–`15`, commit `9790947`, 2026-11-28): Minor dataset drift vs Batch 1 (card #1 `移动软件开发期中实验清单` was warm yellow `2026.11.27 06:20` instead of mist lavender `07:45`, and card #3 `Android 列表视图复用与绘制性能优化` was not visible in `12/13/15`).

### 3.2 Practical Recapture Strategy (Preserve AVD DB First)

1. Boot `Pixel_8` AVD and **inspect existing `note_pad.db` BEFORE wiping or running `connectedDebugAndroidTest`** (note: `connectedDebugAndroidTest` deletes all notes in `setUp`/`tearDown`!).
   - Run `adb shell content query --uri content://com.google.provider.NotePad/notes` to check if the demo dataset is still intact.
   - Install updated APK via `.\gradlew.bat installDebug` (`app/build.gradle:28` uses `-r`, preserving app data).
   - **Sequence tip**: Recapture the 7 screenshots **before** running `connectedDebugAndroidTest` (or export JSON backup first via app/provider and restore afterward).
2. **Reconstructed Demo Dataset** (if re-seeding is needed, extracted from existing screenshots & `11-27-readme-alignment/design.md:98-104`):
   - **Active (`status=0`), Pinned (`is_pinned=1`)**:
     1. `移动软件开发期中实验清单` | cat=`学习` | tags=`Android,实验` | color=mist lavender (`01/02/05/07`) or warm yellow (`03/11/12/14/15`) | time=`2026.11.27 07:45` | todo `2/3` + H1/bold/highlight/quote rich-text spans.
     2. `NotePad 数据库 Schema v6 设计笔记` | cat=`学习` | tags=`SQLite,实验` | color=geek blue | time=`2026.11.26 11:45` | todo `2/2`.
   - **Active (`status=0`), Unpinned (`is_pinned=0`)**:
     3. `Android 列表视图复用与绘制性能优化` | cat=`工作` | tags=`Android,性能` | color=pure white | time=`2026.11.27 07:46` | todo `1/1`. *(Needed for `01`, `02`, `05`, `07` consistency!)*
     4. `本周算法与数据结构实验复盘` | cat=`学习` | tags=`算法,实验` | color=eye-care green | time=`2026.11.24 08:10` | todo `1/2`.
     5. `周末秋游与校园摄影采购备忘` | cat=`生活` | tags=`出行,清单` | color=coral pink | time=`2026.11.21 03:05` | todo `2/2`.
     6. `读书摘录：软件设计的简洁之道` | cat=`灵感` | tags=`阅读,架构` | color=mist lavender | time=`2026.10.18 13:30` *(October 2026 — produces cross-month header `2026年10月`)*.
   - **Archived (`status=1`)** (e.g., for `13-random-walk-review.png`):
     7. `移动开发课堂笔记：ContentProvider 与 UriMatcher` | cat=`学习` | tags=`Android` | color=geek blue | created=`2026.11.22`.
   - **Trashed (`status=2`)** (for `08-recycle-bin-workspace.png`):
     8. `旧版实验草稿：测试布局参数（待清理）` | cat=`学习` | tags=`实验` | color=warm yellow | time=`2026.11.20 01:15`.
     9. `临时备忘：上周超市采购零散记录` | cat=`生活` | tags=`清单` | color=pure white | time=`2026.11.19 13:00`.

---

## 4. README & Docs Cross-References + APK Packaging Info

### 4.1 Mentions of English Month Formats & Screenshot Filenames

- **`README.md` mentions requiring update after Chinese month header change**:
  - `README.md:186`: `SimpleDateFormat("MMMM yyyy")` → update to `SimpleDateFormat("yyyy年M月")` (or `yyyy年MM月` matching `strings.xml:50`).
  - `README.md:191`: `按修改时间排序时列表自动按月份（如 \`November 2026\`、\`October 2026\`）插入分组标题头` → update to `2026年11月`、`2026年10月`.
  - `README.md:633`: `跨月自动显示 \`November 2026\` 等分组头` → update to `2026年11月`、`2026年10月`.
- **`README.md` screenshot references**: All 15 PNGs (`01`–`15`) are referenced in the overview tables (`README.md:52-66`) and inline `<img>` tags (`README.md:233,310,368,425,493,551,597,601`).
- **`docs/需求分析与系统架构设计书.md`**: Zero mentions of `MMMM`, `November`, `October`, or `docs/screenshots/`.

### 4.2 `app/build.gradle` & Debug APK Packaging Details

- `app/build.gradle:4-14`:
  - `namespace`: `com.example.android.notepad`
  - `applicationId`: `com.example.android.notepad`
  - `compileSdk`: `37` | `minSdk`: `23` | `targetSdk`: `36`
  - `versionCode` / `versionName`: **Not explicitly declared** in `app/build.gradle` or `app/src/main/AndroidManifest.xml` (`output-metadata.json:14-15` emits `"versionCode": -1`, `"versionName": ""`).
- **Debug APK build output**: `app/build/outputs/apk/debug/app-debug.apk` (currently `330,123` bytes ≈ 322 KB, zero external dependencies).
- **CRITICAL `.gitignore` blocker for `docs/NotePad-debug.apk`**:
  - `.gitignore:16` has `*.apk`. `git check-ignore -v docs/NotePad-debug.apk` confirms `docs/NotePad-debug.apk` is **ignored by Git**.
  - To track `docs/NotePad-debug.apk` cleanly, add `!docs/NotePad-debug.apk` right below `*.apk` in `.gitignore` (preferred over one-off `git add -f`).

---

## 5. Files Found

| Path | Role |
| :--- | :--- |
| `app/src/main/res/values/strings.xml` | Defines `month_header_format` (`:50`, `MMMM yyyy`), `date_time_format` (`:51`), `heatmap_weekdays` (`:267-275`), and core Chinese UI copy |
| `app/src/main/res/values/strings_cards_sidebar.xml` | 6th card color (`color_lavender`) & sidebar Chinese strings |
| `app/src/main/res/values/strings_editor_format.xml` | Editor toolbar, rich-text panel, slash menu, appearance panel strings |
| `app/src/main/res/values/strings_tags_list.xml` | Tag filter list Chinese strings |
| `app/src/main/java/com/example/android/notepad/NotesList.java` | Instantiates `monthFormat` (`:453-454`) & `timeFormat` (`:455-456`); binds `R.id.text_month_header` (`:499-588`) |
| `app/src/main/java/com/example/android/notepad/NoteEditor.java` | Instantiates `mMetaDateFormat` (`:727-728`); uses `android.R.string.untitled` (`:3198,3712`) |
| `app/src/main/java/com/example/android/notepad/util/NoteCardRenderer.java` | Long-image card timestamp (`:256`, `yyyy.MM.dd HH:mm`) & brand/footer strings |
| `app/src/main/java/com/example/android/notepad/widget/RandomWalkDialog.java` | Random walk card date (`:166`, `yyyy.MM.dd`) |
| `app/src/main/java/com/example/android/notepad/data/NoteStatsHelper.java` | Heatmap bucket date key (`:165`, `yyyy-MM-dd`, `Locale.US`) |
| `app/src/main/java/com/example/android/notepad/widget/HeatmapView.java` | Draws Chinese `heatmap_weekdays` (`:154,284-287`) and `低`/`高` legend (`:155-156`) |
| `app/src/androidTest/java/com/example/android/notepad/NotePadActivityTest.java` | Tests `R.id.text_month_header` for pinned (`:349-353`) and color sort (`:1225-1236`), plus emoji guard (`:1400-1426`) |
| `README.md` | Contains 3 English month format references (`:186,191,633`) and all 15 screenshot references |
| `app/build.gradle` | Defines `applicationId`, `compileSdk 37`, `minSdk 23`, `targetSdk 36`, `adbOptions installOptions '-r'` (no `versionName`/`versionCode`) |
| `.gitignore` | Line 16 `*.apk` currently ignores `docs/NotePad-debug.apk` |
| `.trellis/tasks/archive/2026-11/11-27-readme-alignment/design.md` | Original demo dataset & screenshot capture workflow specification |
| `.trellis/tasks/archive/2026-11/11-27-readme-alignment/implement.md` | Original `emulator-5554` deployment & 9-screenshot capture checklist |

---

## 6. Relevant `.trellis/spec/` Files (Candidate Context for `implement.jsonl` / `check.jsonl`)

- `.trellis/spec/backend/index.md`
- `.trellis/spec/backend/quality-guidelines.md`
- `.trellis/spec/backend/directory-structure.md`
- `.trellis/spec/guides/index.md`
- `.trellis/spec/guides/cross-layer-thinking-guide.md`

---

## 7. Caveats / Open Questions

1. **`.gitignore:16` ignores `*.apk`**: Must add `!docs/NotePad-debug.apk` to `.gitignore` so the packaged Debug APK can be tracked and updated cleanly in Git.
2. **Untracked PDF in working tree**: `git status --short` shows untracked `docs/期中实验_NotePad记事本应用.pdf` — confirm with the user whether to keep it ignored/untracked before final `git commit`.
3. **Recapture order vs. `connectedDebugAndroidTest`**: `connectedDebugAndroidTest` clears all rows in `note_pad.db` during test execution. Capture the 7 updated screenshots on `Pixel_8` **before** running `connectedDebugAndroidTest` (or back up/re-seed the demo notes if already wiped).
4. **Month pattern choice (`yyyy年M月` vs `yyyy年MM月`)**: Both produce `2026年11月` / `2026年10月` for Oct/Nov, differing only for Jan–Sep (`2026年9月` vs `2026年09月`). Confirm preferred zero-padding convention (standard Chinese UI convention is `yyyy年M月`) and whether `app/build.gradle` should declare explicit `versionCode 1` / `versionName "1.0"` before packaging `docs/NotePad-debug.apk`.
