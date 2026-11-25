# Backend Development Guidelines

> Architectural baseline, development standards, and package guidelines for the NotePad Android codebase.

---

## Overview

NotePad is an Android reference application structured around the classic **ContentProvider + Activity** paradigm, implemented in pure Android Platform SDK (Java) without external libraries or AndroidX / Support Library dependencies.

### Tech Stack Baseline

- **Gradle Version**: 8.13 (via Gradle Wrapper `gradlew`)
- **Android Gradle Plugin (AGP)**: 8.13.2 (`com.android.tools.build:gradle:8.13.2`)
- **JDK Runtime**: Java 21 LTS
- **Compile SDK**: 37 (Android 17 base SDK `android-37.0`)
- **Min SDK**: 23 (Android 6.0 Marshmallow)
- **Target SDK**: 36 (Android 16)
- **Dependencies**: Pure Android Platform SDK. Zero external dependencies declared in `app/build.gradle` (no AndroidX, no AppCompat, no Jetpack, no third-party libraries). JUnit 3 instrumentation compatibility on API 28+ is preserved via `useLibrary 'android.test.runner'`, `useLibrary 'android.test.base'`, and `useLibrary 'android.test.mock'`.
- **Core Architecture**: Data persistence and URI dispatching managed via `NotePadProvider` (`android.content.ContentProvider`) over an embedded SQLite database (`note_pad.db`), consumed by UI activities extending standard `android.app.Activity` and `android.app.ListActivity`.
- **Testing Toolchain**: JUnit 3 instrumentation framework (`android.test.InstrumentationTestRunner`, `ProviderTestCase2`, `ActivityInstrumentationTestCase2`).

---

## Guidelines Index

| Guide | Description | Status |
|-------|-------------|--------|
| [Directory Structure](./directory-structure.md) | Module organization, file layout, naming conventions, and responsibilities | Complete |
| [Database Guidelines](./database-guidelines.md) | ContentProvider patterns, SQLiteOpenHelper, URI routing, and schema changes | Complete |
| [Error Handling](./error-handling.md) | Provider exceptions, UI error states, null cursors, and fallback handling | Complete |
| [Logging Guidelines](./logging-guidelines.md) | `android.util.Log` standards, log levels, TAG conventions, and security rules | Complete |
| [Quality Guidelines](./quality-guidelines.md) | Forbidden/required patterns, code review checklist, and test practices | Complete |

---

## Pre-Development Checklist

Before modifying or adding code in this repository, verify:

1. **Pure Platform SDK Discipline**: Do not add dependencies in `app/build.gradle` (e.g., `androidx.*`, `com.google.*`) unless an explicit project migration is requested. Use platform standard APIs available in API 23+ (with `Build.VERSION.SDK_INT` branching via `util/UiInsetsHelper` for API 28/30/35+ screen & Edge-to-Edge APIs).
2. **Contract-First Data Access**: All table, column, and URI access must use constants defined in `app/src/main/java/com/example/android/notepad/NotePad.java`. Never hardcode raw SQL column strings or URI paths in Activities.
3. **Projection Mapping**: Any new column in `notes` must be mapped in `NotePadProvider.sNotesProjectionMap` and added to Activity `PROJECTION` arrays with corresponding static index constants.
4. **Change Notification**: Any database write operation (insert, update, delete) in `NotePadProvider` must invoke `getContext().getContentResolver().notifyChange(uri, null)`.
5. **Strings & Localization**: All user-visible strings must be defined in `app/src/main/res/values/strings.xml`. No hardcoded strings in Java code or XML layouts.

---

## Quality Check & Build Commands

Always run the following Gradle checks (on Windows use `.\gradlew.bat`; on Unix use `./gradlew`) to ensure build and test integrity. Note that all JUnit 3 tests reside in `app/src/androidTest/` (there is no `app/src/test/` JVM suite, so `test` executes 0 tests):

```powershell
# Verify Gradle wrapper and toolchain compatibility
.\gradlew.bat --version

# Offline build, instrumentation test compilation, and Lint gates (mandatory)
.\gradlew.bat assembleDebug compileDebugAndroidTestSources lintDebug

# Run JUnit 3 instrumentation tests when a device or AVD is connected (adb devices)
.\gradlew.bat connectedDebugAndroidTest
```

---

**Language & Comments**: Java source code (`app/src/main/java/**`) uses **Simplified Chinese (简体中文)** Javadoc and inline comments (UTF-8 without BOM), clearly explaining each class responsibility, method behavior, `@param` meaning, and `@return` value. Spec and architecture docs may use English or Chinese consistently.
