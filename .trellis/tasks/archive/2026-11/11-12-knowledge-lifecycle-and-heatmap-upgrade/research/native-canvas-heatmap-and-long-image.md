# Native Canvas Heatmap and Long-Image Card Rendering Technical Research

> **Task**: `11-12-knowledge-lifecycle-and-heatmap-upgrade`  
> **Environment**: Pure Android Platform SDK (API 11–23, `compileSdkVersion 23`, `minSdkVersion 11`, `targetSdkVersion 23`, zero external dependencies)  
> **Status**: Completed  
> **Reference Specs**: `.trellis/spec/backend/*.md` (`quality-guidelines`, `error-handling`, `logging-guidelines`)

---

## Executive Summary

This report establishes the technical architecture for:
1. A pure platform SDK custom `HeatmapView` (GitHub-style contribution grid) that operates without third-party chart libraries, adhering strictly to zero-allocation `onDraw` discipline.
2. A high-fidelity offscreen long-image card renderer (`NoteCardRenderer`) inspired by Smartisan Notes (锤子便签), utilizing `android.text.StaticLayout` for complex multi-line spanned text layout, with safe OOM safeguards and zero-dependency `ContentProvider` URI image sharing.
3. A Flomo-style "Random Walk" (随机漫步) serendipitous review dialog and an editor quick-insert keyboard accessory bar.

All components run strictly on Android API 11–23 without AndroidX, Support Library, or any third-party artifacts.

---

## 1. Native Canvas `HeatmapView` Design (API 11–23)

```
        GitHub-style Contribution Heatmap (16 Weeks x 7 Days)
        +-----------------------------------------------------------+
        | Sun [ ][ ][ ][■][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ]     |
        | Mon [ ][ ][■][■][ ][ ][ ][ ][ ][■][ ][ ][ ][ ][ ][ ]     |
        | Tue [ ][■][■][■][■][ ][ ][ ][■][■][■][ ][ ][ ][ ][ ]     |
        | Wed [ ][ ][■][■][ ][ ][ ][ ][ ][■][ ][ ][ ][ ][ ][ ]     |
        | Thu [ ][ ][ ][■][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ]     |
        | Fri [ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ]     |
        | Sat [ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ][ ]     |
        +-----------------------------------------------------------+
          Less ■ ■ ■ ■ ■ More     [Streak: 12d | 184 notes | 92% todo]
```

### 1.1 Object Allocation & Memory Discipline

Per `quality-guidelines.md` section 4, memory allocation inside drawing loops leads to frequent garbage collection pauses, causing noticeable stutter during scrolling or touch events.

#### Pre-Allocation Invariants:
1. **Never allocate in `onDraw(Canvas canvas)`**:
   - Pre-allocate `Paint mCellPaint`, `Paint mTextPaint`, `Paint mSelectionStrokePaint`, `Paint mMonthLabelPaint` in the constructor or `init()`.
   - Pre-allocate a single reusable `RectF mCellRect = new RectF()`.
   - Pre-allocate color array:
     ```java
     private static final int[] EMERALD_RAMP = new int[] {
         0xFFEBEDF0, // Level 0: 0 notes (light gray)
         0xFF9BE9A8, // Level 1: 1 note / edit (light emerald)
         0xFF40C463, // Level 2: 2–3 notes (medium emerald)
         0xFF30A14E, // Level 3: 4–6 notes (rich emerald)
         0xFF216E39  // Level 4: 7+ notes (deep emerald)
     };
     ```
2. **Dimension Calculations in `onMeasure()` and `onSizeChanged()`**:
   - Grid size: 16 columns (weeks) x 7 rows (days per week).
   - Cell sizing:
     ```java
     int availableWidth = getWidth() - getPaddingLeft() - getPaddingRight();
     float cellSpacing = 3f * mDensity;
     float cornerRadius = 2f * mDensity;
     float cellSize = (availableWidth - (15 * cellSpacing) - mDayLabelWidth) / 16f;
     ```

### 1.2 Timezone-Safe Local Day Bucketing

To prevent timezone skew when mapping timestamps to calendar days:
1. Normalize note timestamps (`created` / `modified`) using `java.util.Calendar`:
   ```java
   Calendar cal = Calendar.getInstance(Locale.getDefault());
   cal.setTimeInMillis(timestamp);
   int year = cal.get(Calendar.YEAR);
   int month = cal.get(Calendar.MONTH); // 0-based
   int day = cal.get(Calendar.DAY_OF_MONTH);
   String dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
   ```
2. Build an efficient lookup map `Map<String, Integer> mDayCounts = new HashMap<String, Integer>()`.
3. Anchor the grid to the current date:
   - Week 16, Day `N` represents today.
   - Trace backwards 112 days (`16 weeks * 7 days`) using `cal.add(Calendar.DAY_OF_YEAR, -1)`.
   - Pre-populate an array of 112 `DayCell` structs storing `dateKey`, `count`, and `level` (0–4).

### 1.3 Interactive Touch Hit-Testing (`onTouchEvent`)

When the user taps a heatmap cell:
1. In `onTouchEvent(MotionEvent event)`:
   - Detect `ACTION_UP` (accounting for touch slop).
   - Calculate column: `int col = (int) ((x - leftOffset) / (cellSize + cellSpacing));`
   - Calculate row: `int row = (int) ((y - topOffset) / (cellSize + cellSpacing));`
   - Check boundaries: `0 <= col < 16 && 0 <= row < 7`.
   - Resolve corresponding `dateKey`.
2. Toggle Selection State:
   - If `dateKey.equals(mSelectedDate)`: Deselect (`mSelectedDate = null`), triggering list refresh to show all notes.
   - Else: Select `mSelectedDate = dateKey`.
   - Re-draw with cell selection highlight ring (`mSelectionStrokePaint`).
   - Notify listener `OnHeatmapDayClickListener.onDayClicked(String dateKey, int noteCount)`.
3. UI Action:
   - `NotesList` receives `dateKey` (`yyyy-MM-dd`) and filters notes created/modified on that date:
     ```sql
     created >= ? AND created <= ?
     ```
     Where start and end timestamps represent the local day boundary `00:00:00.000` to `23:59:59.999`.

### 1.4 Knowledge Lifecycle Summary Metrics

Integrated directly below the grid or via an embedded summary bar:
1. **Total Active Notes**: `COUNT(*) WHERE status = 0`.
2. **Total Archived Notes**: `COUNT(*) WHERE status = 1`.
3. **Total Word / Character Count**: Aggregated across all non-trashed notes.
4. **Current & Longest Streak**:
   - Traverse consecutive past days with `count > 0` to compute current streak.
   - Traverse entire 16-week window to compute max streak.
5. **Todo Completion Rate**:
   - `(totalChecked / totalTodos) * 100%`.

---

## 2. Smartisan Notes-Style Offscreen Long-Image Card Renderer

```
+---------------------------------------------------+
|               【 深入理解 Android 架构 】            |
|                   # 技术研究 · 极客蓝                |
|  -----------------------------------------------  |
|  本文深入探讨 Android ContentProvider 的底层实现机制， |
|  特别是跨进程 AssetFileDescriptor 与 PipeDataWriter...|
|                                                   |
|  ☑ 梳理 SQLiteOpenHelper 升级路径                   |
|  ☑ 验证 sNotesProjectionMap 映射完整性             |
|  ☐ 编写 Native Canvas offscreen 绘制引擎           |
|                                                   |
|  ───────── 核心架构图解 ─────────                  |
|  UI Layer -> ContentResolver -> NotePadProvider   |
|                                                   |
|  -----------------------------------------------  |
|  NotePad · 2026.11.12 16:45 · 842 字              |
+---------------------------------------------------+
```

### 2.1 Offscreen Measurement & Multi-line Spanned Text (`StaticLayout`)

Standard `Canvas.drawText()` only renders single lines and completely ignores newline characters (`\n`) and formatting spans (`StrikethroughSpan`, `StyleSpan`, `ForegroundColorSpan`).

To render a publication-grade Smartisan Notes card on pure API 11–23:
1. **Use `android.text.StaticLayout`**:
   ```java
   TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
   titlePaint.setTextSize(22f * density);
   titlePaint.setColor(0xFF1D2129);
   titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

   StaticLayout titleLayout = new StaticLayout(
       titleText,
       titlePaint,
       cardContentWidth,
       Layout.Alignment.ALIGN_NORMAL,
       1.15f,
       0f,
       false
   );
   ```
2. **Todo Strikethrough & Format Span Processing**:
   Parse the note body line-by-line:
   - For completed todos starting with `☑ `: Apply `StrikethroughSpan()` and subtle gray `ForegroundColorSpan(0xFF86909C)`.
   - For category tags starting with `#`: Apply royal blue `ForegroundColorSpan(0xFF2563EB)`.
   - Feed the styled `SpannableStringBuilder` directly into `StaticLayout` for the body text:
     ```java
     StaticLayout bodyLayout = new StaticLayout(
         bodySpannable,
         bodyPaint,
         cardContentWidth,
         Layout.Alignment.ALIGN_NORMAL,
         1.35f,
         4f * density,
         false
     );
     ```
3. **Dynamic Height Computation**:
   Compute exact card height before creating the bitmap:
   ```java
   int totalHeight = cardPaddingTop
       + titleLayout.getHeight()
       + metaSectionHeight
       + dividerSpacing
       + bodyLayout.getHeight()
       + footerHeight
       + cardPaddingBottom;
   ```

### 2.2 Memory Safety and Out-Of-Memory (OOM) Safeguard

#### Hardware Texture Limit vs Software Bitmap
- When drawing to a view attached to the window, the GPU limits single texture dimensions (often 2048x2048 or 4096x4096).
- An offscreen export, however, uses `Bitmap.createBitmap(...)` backed by software memory and draws via `new Canvas(bitmap)`. Software `Canvas` is **not** restricted by OpenGL texture sizes.
- However, it **is** constrained by Dalvik/ART heap memory:
  - 1080px width x 6000px height x 4 bytes (`ARGB_8888`) = **25.9 MB RAM**.
  - A massive note reaching 20,000px would require ~86 MB, triggering an `OutOfMemoryError` on low-end devices.

#### Production OOM Safeguard Algorithm:
1. **Standard Width**: Target fixed 720px width (optimal balance between crisp typography and memory efficiency: 720px x 4000px = **11.5 MB**).
2. **Max Height Cap**: Set `MAX_CARD_HEIGHT = 8000` pixels.
   - If computed `totalHeight > 8000`:
     - Option A: Fall back to `Bitmap.Config.RGB_565` (halves memory consumption to 2 bytes per pixel).
     - Option B: Truncate body with an elegant `... (剩余内容请在 NotePad 中查看)` summary footer.
3. **Graceful Try-Catch**:
   Wrap `Bitmap.createBitmap` in a `try-catch (OutOfMemoryError oom)` block, cleanly informing the user and falling back to plain text sharing if heap allocation fails.

### 2.3 Zero-Dependency Image Sharing Without `FileProvider`

#### The Problem:
`androidx.core.content.FileProvider` is strictly forbidden by repository guidelines (`quality-guidelines.md` section 1.1). However, modern Android platforms restrict raw `file://` URIs.

#### Solution Architecture: Native `NotePadProvider` File Streaming Route
`AndroidManifest.xml:34-38` already grants URI permissions across the provider authority:
```xml
<provider android:name="NotePadProvider"
    android:authorities="com.google.provider.NotePad"
    android:exported="true">
    <grant-uri-permission android:pathPattern=".*" />
</provider>
```

We leverage standard `ContentProvider.openFile(Uri uri, String mode)` inside `NotePadProvider`:
1. **URI Pattern Registration**:
   ```java
   // In NotePadProvider.java static initializer
   private static final int SHARE_IMAGE = 4;
   sUriMatcher.addURI(NotePad.AUTHORITY, "share_image/#", SHARE_IMAGE);
   ```
2. **Offscreen Render and Cache Persistence**:
   - When the user taps "Export Long Image Card", `NoteCardRenderer` renders the `Bitmap` and compresses it to PNG in the application's private cache directory:
     `new File(context.getCacheDir(), "shared_note_" + noteId + ".png")`.
3. **Provider `openFile` Implementation**:
   ```java
   @Override
   public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
       if (sUriMatcher.match(uri) == SHARE_IMAGE) {
           String noteId = uri.getPathSegments().get(1);
           File imageFile = new File(getContext().getCacheDir(), "shared_note_" + noteId + ".png");
           if (imageFile.exists()) {
               return ParcelFileDescriptor.open(imageFile, ParcelFileDescriptor.MODE_READ_ONLY);
           }
           throw new FileNotFoundException("Shared image not found: " + uri);
       }
       return super.openFile(uri, mode);
   }
   ```
4. **System Share Intent**:
   ```java
   Uri imageContentUri = Uri.parse("content://" + NotePad.AUTHORITY + "/share_image/" + noteId);
   Intent shareIntent = new Intent(Intent.ACTION_SEND);
   shareIntent.setType("image/png");
   shareIntent.putExtra(Intent.EXTRA_STREAM, imageContentUri);
   shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   context.startActivity(Intent.createChooser(shareIntent, "分享长图便签"));
   ```

#### Dual-Action Export:
- **Share to Apps**: Delivers the `content://com.google.provider.NotePad/share_image/<id>` stream directly into target apps.
- **Save to Gallery**: Saves directly to `Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)` or triggers `MediaScannerConnection.scanFile(...)`, providing immediate gallery access.

---

## 3. Flomo-Style "Random Walk" & Editor Accessory Toolbar

### 3.1 "Random Walk" (随机漫步) Review Card UX

```
+---------------------------------------------------+
|               🎲 知识漫步 · 历史回顾                 |
+---------------------------------------------------+
|  42 天前 · 2026年9月30日                           |
|                                                   |
|  【 架构重构备忘 】                                |
|  - 模块边界一定要清晰                              |
|  - 避免 Activity 膨胀到 1000 行以上               |
|                                                   |
|  [ 📌 置顶 ]    [ 🏷️ 整理分类 ]   [ 🎨 便签色卡 ]   |
+---------------------------------------------------+
|  [ 换一篇 🎲 ]       [ 编辑便签 ✏️ ]      [ 完成 ✕ ]  |
+---------------------------------------------------+
```

#### Random Selection Strategy
1. **Query**:
   ```sql
   SELECT _id, title, note, created, modified, category, color, is_pinned
   FROM notes
   WHERE status = 0
   ORDER BY RANDOM()
   LIMIT 1;
   ```
2. **Weighted Review Fallback**:
   To encourage true spaced review, prioritize notes older than 7 days that have not been modified recently:
   ```sql
   SELECT _id FROM notes
   WHERE status = 0 AND modified < (System.currentTimeMillis() - 7 * 86400000L)
   ```
3. **Card Presentation**:
   Rendered in an elegant dialog (`RandomWalkDialog`) featuring:
   - Relative creation stamp ("42 days ago").
   - Pinned / Category / Color actions.
   - "Next Note" (🎲 换一篇) button that queries another random entry with smooth fade animation.

### 3.2 Editor Quick-Insert Accessory Toolbar

Located between the note title/metadata bar and the lined editing canvas in `note_editor.xml` (or docked directly above the virtual keyboard):

```
[ ☐ 待办 ]  [ # 标签 ]  [ 📅 时间戳 ]  [ ── 分割线 ]  [ 🖼️ 长图 ]
```

#### Insertion Actions (API 11–23):
1. **`☐ ` Checkbox Toggle**:
   - If the cursor is on an empty line: inserts `☐ `.
   - If the cursor is on a line without todo: prepends `☐ ` to the line.
   - If already a todo: toggles between `☐ ` and `☑ `.
2. **`#` Tag Insertion**:
   - Inserts ` #` at the current cursor position, prompting the user with existing category tags or allowing inline input.
3. **`📅` Timestamp Stamp**:
   - Formats current system time as `yyyy-MM-dd HH:mm` and inserts it at cursor:
     ```java
     int start = Math.max(mText.getSelectionStart(), 0);
     int end = Math.max(mText.getSelectionEnd(), 0);
     mText.getText().replace(Math.min(start, end), Math.max(start, end), timestamp);
     ```
4. **`───` Divider**:
   - Inserts `\n──────────\n` with line breaks.
5. **`🖼️` Export Long Image Card**:
   - Immediately captures editor contents, invokes `NoteCardRenderer.renderBitmap(...)`, and shows the card preview / share dialog.
