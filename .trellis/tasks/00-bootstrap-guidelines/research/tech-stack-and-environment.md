# Tech Stack and Environment Research

This document captures the configuration baseline, toolchain environment, build status, and authoritative facts of the NotePad Android repository.

---

## 1. Build System & Toolchain Configuration

### 1.1 Root Configuration (`build.gradle` & `settings.gradle`)
- **Gradle Version**: 8.13 (defined in `gradle/wrapper/gradle-wrapper.properties`: `https://services.gradle.org/distributions/gradle-8.13-bin.zip`).
- **Android Gradle Plugin (AGP)**: `com.android.tools.build:gradle:8.12.2`.
- **JDK Runtime**: Java 21 (`21.0.8+12-LTS-250`, Oracle Corporation).
- **Repositories**: Configured in both `buildscript.repositories` and `allprojects.repositories`:
  - `google()`
  - `jcenter()`
- **Subprojects**: `settings.gradle` specifies `include ':app'`.
- **SDK Path (`local.properties`)**: Not tracked in Git; local Android SDK path is discovered through environment variables (`ANDROID_HOME`, `ANDROID_SDK_ROOT`) or local developer tooling.

### 1.2 Module Configuration (`app/build.gradle`)
- **Plugin**: `apply plugin: 'com.android.application'`.
- **Namespace**: `com.example.android.notepad`.
- **Application ID**: `com.example.android.notepad`.
- **Compile SDK Version**: `23` (Android 6.0 Marshmallow).
- **Build Tools Version**: `"23.0.1"` (Note: AGP 8.12.2 prints a build warning: *The specified Android SDK Build Tools version (23.0.1) is ignored, as it is below the minimum supported version (35.0.0) for Android Gradle Plugin 8.12.2*).
- **Min SDK Version**: `11` (Android 3.0 Honeycomb).
- **Target SDK Version**: `23`.
- **Test Application ID**: `com.example.android.notepad.tests`.
- **Test Instrumentation Runner**: `android.test.InstrumentationTestRunner` (legacy JUnit 3 instrumentation test runner).
- **Build Types**:
  - `release`: `minifyEnabled false`, ProGuard files: `getDefaultProguardFile('proguard-android.txt')`, `'proguard-rules.txt'`.
- **Dependencies**:
  - **No external dependencies declared**. The `dependencies` block is absent in `app/build.gradle`.
  - The project relies strictly on pure Android Platform SDK (API 11–23).
  - No AndroidX (`androidx.*`), no legacy Support Library (`android.support.v4.*`, `android.support.v7.*`), and no third-party libraries (no RxJava, Retrofit, Room, Dagger, etc.).
  - UI classes derive directly from standard platform classes: `android.app.Activity`, `android.app.ListActivity`, `android.view.Menu`, `android.widget.SimpleCursorAdapter`, and platform themes `Theme.Holo.*`.

---

## 2. Android Manifest Architecture (`app/src/main/AndroidManifest.xml`)

- **Package**: `com.example.android.notepad`.
- **Application Attributes**:
  - `android:icon="@drawable/app_notes"`
  - `android:label="@string/app_name"`

### 2.1 Content Provider
- **Class**: `NotePadProvider`
- **Authority**: `com.google.provider.NotePad`
- **Exported**: `android:exported="true"`
- **Permissions**: `<grant-uri-permission android:pathPattern=".*" />` allows granting temporary access.

### 2.2 Activities & Intent Filters
1. **`NotesList`**
   - **Label**: `@string/title_notes_list` ("Notes")
   - **Filter 1 (Launcher)**:
     - Action: `android.intent.action.MAIN`
     - Category: `android.intent.category.LAUNCHER`
   - **Filter 2 (Dir Operations)**:
     - Actions: `android.intent.action.VIEW`, `android.intent.action.EDIT`, `android.intent.action.PICK`
     - Category: `android.intent.category.DEFAULT`
     - MIME Type: `vnd.android.cursor.dir/vnd.google.note`
   - **Filter 3 (Item Operations)**:
     - Action: `android.intent.action.GET_CONTENT`
     - Category: `android.intent.category.DEFAULT`
     - MIME Type: `vnd.android.cursor.item/vnd.google.note`

2. **`NoteEditor`**
   - **Theme**: `@android:style/Theme.Holo.Light`
   - **Screen Orientation**: `sensor`
   - **Config Changes**: `keyboardHidden|orientation`
   - **Filter 1 (Single Note View/Edit)**:
     - Actions: `android.intent.action.VIEW`, `android.intent.action.EDIT`, `com.android.notepad.action.EDIT_NOTE`
     - Category: `android.intent.category.DEFAULT`
     - MIME Type: `vnd.android.cursor.item/vnd.google.note`
   - **Filter 2 (Insert/Paste into Dir)**:
     - Actions: `android.intent.action.INSERT`, `android.intent.action.PASTE`
     - Category: `android.intent.category.DEFAULT`
     - MIME Type: `vnd.android.cursor.dir/vnd.google.note`

3. **`TitleEditor`**
   - **Label**: `@string/title_edit_title` ("Note title:")
   - **Icon**: `@drawable/ic_menu_edit`
   - **Theme**: `@android:style/Theme.Holo.Dialog`
   - **Soft Input Mode**: `stateVisible`
   - **Filter (Edit Title Action)**:
     - Action: `com.android.notepad.action.EDIT_TITLE`
     - Categories: `android.intent.category.DEFAULT`, `android.intent.category.ALTERNATIVE`, `android.intent.category.SELECTED_ALTERNATIVE`
     - MIME Type: `vnd.android.cursor.item/vnd.google.note`

4. **`NotesLiveFolder`**
   - **Label**: `@string/live_folder_name` ("Notes")
   - **Icon**: `@drawable/live_folder_notes`
   - **Filter**:
     - Action: `android.intent.action.CREATE_LIVE_FOLDER`
     - Category: `android.intent.category.DEFAULT`

### 2.3 Custom MIME Types & Intent Actions Contract
- **MIME Types**:
  - Directory: `vnd.android.cursor.dir/vnd.google.note`
  - Single Item: `vnd.android.cursor.item/vnd.google.note`
- **Custom Intent Actions**:
  - `com.android.notepad.action.EDIT_NOTE`
  - `com.android.notepad.action.EDIT_TITLE`

---

## 3. XML Resources Inventory

### 3.1 Layouts (`app/src/main/res/layout/`)
- `note_editor.xml`: Custom view element `<view class="com.example.android.notepad.NoteEditor$LinedEditText" ... android:id="@+id/note" />`.
- `noteslist_item.xml`: Single `TextView` (`@android:id/text1`, `?android:attr/listPreferredItemHeight`, `singleLine="true"`).
- `title_editor.xml`: Vertical `LinearLayout` containing `EditText` (`@+id/title`) and `Button` (`@+id/ok`, `android:onClick="onClickOk"`).

### 3.2 Menus (`app/src/main/res/menu/`)
- `editor_options_menu.xml`:
  - `menu_save`: `showAsAction="ifRoom|withText"`, shortcut `'s'`
  - `menu_revert`: Revert note changes
  - `menu_delete`: `showAsAction="ifRoom|withText"`
- `list_options_menu.xml`:
  - `menu_add`: New note, `showAsAction="always"`, shortcut `'a'`
  - `menu_paste`: Paste note from clipboard, shortcut `'p'`
- `list_context_menu.xml`:
  - `context_open`: Open selected note
  - `context_copy`: Copy note URI to clipboard
  - `context_delete`: Delete selected note

### 3.3 Strings (`app/src/main/res/values/strings.xml`)
- Core keys: `app_name`, `live_folder_name`, `title_edit_title`, `title_create`, `title_edit`, `title_notes_list`, `menu_add`, `menu_save`, `menu_delete`, `menu_open`, `menu_revert`, `menu_copy`, `menu_paste`, `button_ok`, `text_title`, `resolve_edit`, `resolve_title`, `error_title`, `error_message`, `nothing_to_save`.

### 3.4 Drawables
- Density buckets: `res/drawable/`, `res/drawable-hdpi/`, `res/drawable-ldpi/`.
- Assets: `app_notes.png`, `ic_menu_compose.png`, `ic_menu_delete.png`, `ic_menu_edit.png`, `ic_menu_revert.png`, `ic_menu_save.png`, `live_folder_notes.png`.

---

## 4. Verification & Build Command Status

| Command | Status | Notes |
|---------|--------|-------|
| `./gradlew --version` | **SUCCESS** | Gradle 8.13, Kotlin 2.0.21, Groovy 3.0.22, Ant 1.10.15, JVM 21.0.8 |
| `./gradlew assembleDebug` | **SUCCESS** | Builds `app-debug.apk` in ~4s (warns on buildToolsVersion 23.0.1 being overridden) |
| `./gradlew test` | **SUCCESS** | Runs unit test tasks |
| `./gradlew compileDebugAndroidTestSources` | **SUCCESS** | Instrumentation test classes compile clean |
