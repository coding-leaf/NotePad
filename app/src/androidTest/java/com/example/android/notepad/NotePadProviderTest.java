/*
 * Copyright (C) 2010 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.test.ProviderTestCase2;
import android.test.mock.MockContentResolver;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.UnderlineSpan;
import android.widget.EditText;

import com.example.android.notepad.data.BackupRestoreHelper;
import com.example.android.notepad.util.RichTextSpanHelper;
import com.example.android.notepad.util.TagHelper;
import com.example.android.notepad.util.TodoHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.util.Arrays;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;

/**
 * This class tests the content provider for the Note Pad sample application.
 */
public class NotePadProviderTest extends ProviderTestCase2<NotePadProvider> {

    // A URI that the provider does not offer, for testing error handling.
    private static final Uri INVALID_URI =
        Uri.withAppendedPath(NotePad.Notes.CONTENT_URI, "invalid");

    // Contains a reference to the mocked content resolver for the provider under test.
    private MockContentResolver mMockResolver;

    // Contains an SQLite database, used as test data
    private SQLiteDatabase mDb;

    // Contains the test data, as an array of NoteInfo instances.
    private final NoteInfo[] TEST_NOTES = {
        new NoteInfo("Note0", "This is note 0"),
        new NoteInfo("Note1", "This is note 1"),
        new NoteInfo("Note2", "This is note 2"),
        new NoteInfo("Note3", "This is note 3"),
        new NoteInfo("Note4", "This is note 4"),
        new NoteInfo("Note5", "This is note 5"),
        new NoteInfo("Note6", "This is note 6"),
        new NoteInfo("Note7", "This is note 7"),
        new NoteInfo("Note8", "This is note 8"),
        new NoteInfo("Note9", "This is note 9") };

    // Number of milliseconds in one day (milliseconds * seconds * minutes * hours)
    private static final long ONE_DAY_MILLIS = 1000 * 60 * 60 * 24;

    // Number of milliseconds in one week
    private static final long ONE_WEEK_MILLIS = ONE_DAY_MILLIS * 7;

    // Creates a calendar object equal to January 1, 2010 at 12 midnight
    private static final GregorianCalendar TEST_CALENDAR =
        new GregorianCalendar(2010, Calendar.JANUARY, 1, 0, 0, 0);

    // Stores a timestamp value, set to an arbitrary starting point
    private final static long START_DATE = TEST_CALENDAR.getTimeInMillis();

    // Sets a MIME type filter, used to test provider methods that return more than one MIME type
    // for a particular note.
    private final static String MIME_TYPES_ALL = "*/*";

    // Sets a MIME type filter that is nonsense, so it will not retrieve any MIME types.
    private final static String MIME_TYPES_NONE = "qwer/qwer";

    // Sets a MIME type filter for plain text.
    private final static String MIME_TYPE_TEXT = "text/plain";

    public NotePadProviderTest() {
        super(NotePadProvider.class, NotePad.AUTHORITY);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        mMockResolver = getMockContentResolver();
        mDb = getProvider().getOpenHelperForTest().getWritableDatabase();
        mDb.delete(NotePad.Notes.TABLE_NAME, null, null);
        try {
            mDb.execSQL("DELETE FROM sqlite_sequence WHERE name='" + NotePad.Notes.TABLE_NAME + "'");
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void tearDown() throws Exception {
        super.tearDown();
    }

    private void insertData() {
        for (int index = 0; index < TEST_NOTES.length; index++) {
            TEST_NOTES[index].setCreationDate(START_DATE + (index * ONE_DAY_MILLIS));
            TEST_NOTES[index].setModificationDate(START_DATE + (index * ONE_WEEK_MILLIS));
            mDb.insertOrThrow(
                NotePad.Notes.TABLE_NAME,
                NotePad.Notes.COLUMN_NAME_TITLE,
                TEST_NOTES[index].getContentValues()
            );
        }
    }

    public void testUriAndGetType() {
        String mimeType = mMockResolver.getType(NotePad.Notes.CONTENT_URI);
        assertEquals(NotePad.Notes.CONTENT_TYPE, mimeType);

        mimeType = mMockResolver.getType(NotePad.Notes.LIVE_FOLDER_URI);
        assertEquals(NotePad.Notes.CONTENT_TYPE, mimeType);

        Uri noteIdUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, 1);
        mimeType = mMockResolver.getType(noteIdUri);
        assertEquals(NotePad.Notes.CONTENT_ITEM_TYPE, mimeType);

        // Tests an invalid URI. ContentResolver catches IllegalArgumentException and returns null.
        mimeType = mMockResolver.getType(INVALID_URI);
        assertNull(mimeType);
    }

    public void testGetStreamTypes() {
        assertNull(mMockResolver.getStreamTypes(NotePad.Notes.CONTENT_URI, MIME_TYPES_ALL));
        assertNull(mMockResolver.getStreamTypes(NotePad.Notes.LIVE_FOLDER_URI, MIME_TYPES_ALL));

        Uri testUri = Uri.withAppendedPath(NotePad.Notes.CONTENT_ID_URI_BASE, "1");
        String mimeType[] = mMockResolver.getStreamTypes(testUri, MIME_TYPES_ALL);
        assertNotNull(mimeType);
        assertEquals(mimeType[0], "text/plain");
        assertEquals(mimeType.length, 1);

        mimeType = mMockResolver.getStreamTypes(testUri, MIME_TYPES_NONE);
        assertNull(mimeType);

        mimeType = mMockResolver.getStreamTypes(NotePad.Notes.CONTENT_URI, MIME_TYPES_ALL);
        assertNull(mimeType);
    }

    public void testOpenTypedAssetFile() throws FileNotFoundException, IOException {
        Uri testNoteIdUri;
        AssetFileDescriptor testAssetDescriptor;

        insertData();

        testNoteIdUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, 1);

        testAssetDescriptor = mMockResolver.openTypedAssetFileDescriptor(
                testNoteIdUri,
                MIME_TYPE_TEXT,
                null
        );

        ParcelFileDescriptor testParcelDescriptor = testAssetDescriptor.getParcelFileDescriptor();
        FileDescriptor testDescriptor = testAssetDescriptor.getFileDescriptor();

        assertNotNull(testAssetDescriptor);
        assertNotNull(testParcelDescriptor);
        assertNotNull(testDescriptor);
        assertTrue(testDescriptor.valid());

        testParcelDescriptor.close();
        testAssetDescriptor.close();

        try {
            mMockResolver.openTypedAssetFileDescriptor(
                    NotePad.Notes.CONTENT_URI,
                    MIME_TYPE_TEXT,
                    null
            );
            fail();
        } catch (FileNotFoundException e) {
            // continue
        }

        try {
            mMockResolver.openTypedAssetFileDescriptor(
                    testNoteIdUri,
                    MIME_TYPES_NONE,
                    null
            );
            fail();
        } catch (FileNotFoundException e) {
            // continue
        }
    }

    public void testWriteDataToPipe() throws FileNotFoundException {
        String[] inputData = {"", "", ""};
        Uri noteIdUri;
        Cursor noteIdCursor;
        AssetFileDescriptor noteIdAssetDescriptor;
        ParcelFileDescriptor noteIdParcelDescriptor;

        insertData();

        noteIdUri = ContentUris.withAppendedId(
                NotePad.Notes.CONTENT_ID_URI_BASE,
                1
        );

        noteIdCursor = mMockResolver.query(
                noteIdUri,
                null,
                null,
                null,
                null
        );

        assertNotNull(noteIdCursor);
        assertEquals(1, noteIdCursor.getCount());

        noteIdAssetDescriptor = mMockResolver.openTypedAssetFileDescriptor(
                noteIdUri,
                MIME_TYPE_TEXT,
                null
        );

        assertNotNull(noteIdAssetDescriptor);
        noteIdParcelDescriptor = noteIdAssetDescriptor.getParcelFileDescriptor();
        assertNotNull(noteIdParcelDescriptor);

        FileReader fIn = new FileReader(noteIdParcelDescriptor.getFileDescriptor());
        BufferedReader bIn = new BufferedReader(fIn);

        for (int index = 0; index < inputData.length; index++) {
            try {
                inputData[index] = bIn.readLine();
            } catch (IOException e) {
                e.printStackTrace();
                fail();
            }
        }

        assertEquals(TEST_NOTES[0].title, inputData[0]);
        assertEquals(TEST_NOTES[0].note, inputData[2]);
    }

    public void testQueriesOnNotesUri() {
        final String[] TEST_PROJECTION = {
            NotePad.Notes.COLUMN_NAME_TITLE,
            NotePad.Notes.COLUMN_NAME_NOTE,
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE
        };

        final String TITLE_SELECTION = NotePad.Notes.COLUMN_NAME_TITLE + " = " + "?";
        final String SELECTION_COLUMNS =
            TITLE_SELECTION + " OR " + TITLE_SELECTION + " OR " + TITLE_SELECTION;
        final String[] SELECTION_ARGS = { "Note0", "Note1", "Note5" };
        final String SORT_ORDER = NotePad.Notes.COLUMN_NAME_TITLE + " ASC";

        Cursor cursor = mMockResolver.query(
            NotePad.Notes.CONTENT_URI,
            null,
            null,
            null,
            null
        );
        assertEquals(0, cursor.getCount());

        insertData();

        cursor = mMockResolver.query(
            NotePad.Notes.CONTENT_URI,
            null,
            null,
            null,
            null
        );
        assertEquals(TEST_NOTES.length, cursor.getCount());

        Cursor projectionCursor = mMockResolver.query(
              NotePad.Notes.CONTENT_URI,
              TEST_PROJECTION,
              null,
              null,
              null
        );
        assertEquals(TEST_PROJECTION.length, projectionCursor.getColumnCount());
        assertEquals(TEST_PROJECTION[0], projectionCursor.getColumnName(0));
        assertEquals(TEST_PROJECTION[1], projectionCursor.getColumnName(1));
        assertEquals(TEST_PROJECTION[2], projectionCursor.getColumnName(2));

        projectionCursor = mMockResolver.query(
            NotePad.Notes.CONTENT_URI,
            TEST_PROJECTION,
            SELECTION_COLUMNS,
            SELECTION_ARGS,
            SORT_ORDER
        );
        assertEquals(SELECTION_ARGS.length, projectionCursor.getCount());

        int index = 0;
        while (projectionCursor.moveToNext()) {
            assertEquals(SELECTION_ARGS[index], projectionCursor.getString(0));
            index++;
        }
        assertEquals(SELECTION_ARGS.length, index);
    }

    public void testQueriesOnNoteIdUri() {
        final String SELECTION_COLUMNS = NotePad.Notes.COLUMN_NAME_TITLE + " = " + "?";
        final String[] SELECTION_ARGS = { "Note1" };
        final String SORT_ORDER = NotePad.Notes.COLUMN_NAME_TITLE + " ASC";
        final String[] NOTE_ID_PROJECTION = {
             NotePad.Notes._ID,
             NotePad.Notes.COLUMN_NAME_TITLE};

        Uri noteIdUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, 1);

        Cursor cursor = mMockResolver.query(
            noteIdUri,
            null,
            null,
            null,
            null
        );
        assertEquals(0, cursor.getCount());

        insertData();

        cursor = mMockResolver.query(
            NotePad.Notes.CONTENT_URI,
            NOTE_ID_PROJECTION,
            SELECTION_COLUMNS,
            SELECTION_ARGS,
            SORT_ORDER
        );
        assertEquals(1, cursor.getCount());
        assertTrue(cursor.moveToFirst());

        int inputNoteId = cursor.getInt(0);
        noteIdUri = ContentUris.withAppendedId(NotePad.Notes.CONTENT_ID_URI_BASE, inputNoteId);

        cursor = mMockResolver.query(noteIdUri,
            NOTE_ID_PROJECTION,
            SELECTION_COLUMNS,
            SELECTION_ARGS,
            SORT_ORDER
        );
        assertEquals(1, cursor.getCount());
        assertTrue(cursor.moveToFirst());
        assertEquals(inputNoteId, cursor.getInt(0));
    }

    public void testInserts() {
        NoteInfo note = new NoteInfo(
            "Note30",
            "Test inserting a note"
        );
        note.setCreationDate(START_DATE + (10 * ONE_DAY_MILLIS));
        note.setModificationDate(START_DATE + (2 * ONE_WEEK_MILLIS));

        Uri rowUri = mMockResolver.insert(
            NotePad.Notes.CONTENT_URI,
            note.getContentValues()
        );
        long noteId = ContentUris.parseId(rowUri);

        Cursor cursor = mMockResolver.query(
            NotePad.Notes.CONTENT_URI,
            null,
            null,
            null,
            null
        );
        assertEquals(1, cursor.getCount());
        assertTrue(cursor.moveToFirst());

        int titleIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_TITLE);
        int noteIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_NOTE);
        int crdateIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_CREATE_DATE);
        int moddateIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE);

        assertEquals(note.title, cursor.getString(titleIndex));
        assertEquals(note.note, cursor.getString(noteIndex));
        assertEquals(note.createDate, cursor.getLong(crdateIndex));
        assertEquals(note.modDate, cursor.getLong(moddateIndex));

        int catIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_CATEGORY);
        assertTrue("Category column should be present", catIndex >= 0);
        assertEquals("Default category should be empty string", "", cursor.getString(catIndex));

        int colorIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_COLOR);
        assertTrue("Color column should be present", colorIndex >= 0);
        assertEquals("Default color should be COLOR_DEFAULT_WHITE",
                NotePad.Notes.COLOR_DEFAULT_WHITE, cursor.getInt(colorIndex));

        int pinIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_IS_PINNED);
        assertTrue("Pinned column should be present", pinIndex >= 0);
        assertEquals("Default pinned state should be 0", 0, cursor.getInt(pinIndex));

        ContentValues values = note.getContentValues();
        values.put(NotePad.Notes._ID, (int) noteId);

        try {
            mMockResolver.insert(NotePad.Notes.CONTENT_URI, values);
            fail("Expected insert failure for existing record but insert succeeded.");
        } catch (Exception e) {
            // succeeded
        }
    }

    public void testDeletes() {
        final String SELECTION_COLUMNS = NotePad.Notes.COLUMN_NAME_TITLE + " = " + "?";
        final String[] SELECTION_ARGS = { "Note0" };

        int rowsDeleted = mMockResolver.delete(
            NotePad.Notes.CONTENT_URI,
            SELECTION_COLUMNS,
            SELECTION_ARGS
        );
        assertEquals(0, rowsDeleted);

        insertData();

        rowsDeleted = mMockResolver.delete(
            NotePad.Notes.CONTENT_URI,
            SELECTION_COLUMNS,
            SELECTION_ARGS
        );
        assertEquals(1, rowsDeleted);

        Cursor cursor = mMockResolver.query(
            NotePad.Notes.CONTENT_URI,
            null,
            SELECTION_COLUMNS,
            SELECTION_ARGS,
            null
        );
        assertEquals(0, cursor.getCount());
    }

    public void testUpdates() {
        final String SELECTION_COLUMNS = NotePad.Notes.COLUMN_NAME_TITLE + " = " + "?";
        final String[] selectionArgs = { "Note1" };
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "Testing an update with this string");

        int rowsUpdated = mMockResolver.update(
            NotePad.Notes.CONTENT_URI,
            values,
            SELECTION_COLUMNS,
            selectionArgs
        );
        assertEquals(0, rowsUpdated);

        insertData();

        rowsUpdated = mMockResolver.update(
            NotePad.Notes.CONTENT_URI,
            values,
            SELECTION_COLUMNS,
            selectionArgs
        );
        assertEquals(1, rowsUpdated);
    }

    public void testCategoryPersistenceAndQuery() {
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "CategoryNote");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "Category test body");
        values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "Work");

        Uri rowUri = mMockResolver.insert(NotePad.Notes.CONTENT_URI, values);
        assertNotNull(rowUri);

        Cursor cursor = mMockResolver.query(
                rowUri,
                new String[] { NotePad.Notes.COLUMN_NAME_TITLE, NotePad.Notes.COLUMN_NAME_CATEGORY },
                null, null, null
        );
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals("Work", cursor.getString(1));
        } finally {
            cursor.close();
        }

        ContentValues updateValues = new ContentValues();
        updateValues.put(NotePad.Notes.COLUMN_NAME_CATEGORY, "Personal");
        int count = mMockResolver.update(rowUri, updateValues, null, null);
        assertEquals(1, count);

        Cursor updatedCursor = mMockResolver.query(
                rowUri,
                new String[] { NotePad.Notes.COLUMN_NAME_CATEGORY },
                null, null, null
        );
        assertNotNull(updatedCursor);
        try {
            assertTrue(updatedCursor.moveToFirst());
            assertEquals("Personal", updatedCursor.getString(0));
        } finally {
            updatedCursor.close();
        }
    }

    /**
     * Tests upgrading SQLite schema from v2 to v4 preserves existing data and adds
     * category, color, and is_pinned columns with safe defaults.
     */
    public void testDatabaseUpgradePreservesData() {
        mDb.execSQL("DROP TABLE IF EXISTS " + NotePad.Notes.TABLE_NAME);
        mDb.execSQL("CREATE TABLE " + NotePad.Notes.TABLE_NAME + " ("
                + NotePad.Notes._ID + " INTEGER PRIMARY KEY,"
                + NotePad.Notes.COLUMN_NAME_TITLE + " TEXT,"
                + NotePad.Notes.COLUMN_NAME_NOTE + " TEXT,"
                + NotePad.Notes.COLUMN_NAME_CREATE_DATE + " INTEGER,"
                + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " INTEGER"
                + ");");

        mDb.execSQL("INSERT INTO " + NotePad.Notes.TABLE_NAME + " ("
                + NotePad.Notes.COLUMN_NAME_TITLE + ", "
                + NotePad.Notes.COLUMN_NAME_NOTE + ", "
                + NotePad.Notes.COLUMN_NAME_CREATE_DATE + ", "
                + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + ") VALUES ("
                + "'LegacyTitle', 'LegacyNoteContent', 1000, 2000);");

        getProvider().getOpenHelperForTest().onUpgrade(mDb, 2, 4);

        Cursor cursor = mDb.rawQuery("SELECT "
                + NotePad.Notes.COLUMN_NAME_TITLE + ", "
                + NotePad.Notes.COLUMN_NAME_CATEGORY + ", "
                + NotePad.Notes.COLUMN_NAME_COLOR + ", "
                + NotePad.Notes.COLUMN_NAME_IS_PINNED
                + " FROM " + NotePad.Notes.TABLE_NAME, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("LegacyTitle", cursor.getString(0));
            assertEquals("", cursor.getString(1));
            assertEquals(NotePad.Notes.COLOR_DEFAULT_WHITE, cursor.getInt(2));
            assertEquals(0, cursor.getInt(3));
        } finally {
            cursor.close();
        }
    }

    /**
     * Tests per-note color persistence and pinned priority ordering in queries.
     */
    public void testColorAndPinnedPersistenceAndSortOrder() {
        ContentValues vUnpinned = new ContentValues();
        vUnpinned.put(NotePad.Notes.COLUMN_NAME_TITLE, "RecentUnpinned");
        vUnpinned.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body 1");
        vUnpinned.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, 5000L);
        vUnpinned.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_WARM_YELLOW);
        vUnpinned.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 0);
        mMockResolver.insert(NotePad.Notes.CONTENT_URI, vUnpinned);

        ContentValues vPinned = new ContentValues();
        vPinned.put(NotePad.Notes.COLUMN_NAME_TITLE, "OlderButPinned");
        vPinned.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body 2");
        vPinned.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, 1000L);
        vPinned.put(NotePad.Notes.COLUMN_NAME_COLOR, NotePad.Notes.COLOR_EYE_GREEN);
        vPinned.put(NotePad.Notes.COLUMN_NAME_IS_PINNED, 1);
        mMockResolver.insert(NotePad.Notes.CONTENT_URI, vPinned);

        Cursor cursor = mMockResolver.query(
                NotePad.Notes.CONTENT_URI,
                new String[] {
                        NotePad.Notes.COLUMN_NAME_TITLE,
                        NotePad.Notes.COLUMN_NAME_COLOR,
                        NotePad.Notes.COLUMN_NAME_IS_PINNED
                },
                null, null, null
        );
        assertNotNull(cursor);
        try {
            assertEquals(2, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("OlderButPinned", cursor.getString(0));
            assertEquals(NotePad.Notes.COLOR_EYE_GREEN, cursor.getInt(1));
            assertEquals(1, cursor.getInt(2));

            assertTrue(cursor.moveToNext());
            assertEquals("RecentUnpinned", cursor.getString(0));
            assertEquals(NotePad.Notes.COLOR_WARM_YELLOW, cursor.getInt(1));
            assertEquals(0, cursor.getInt(2));
        } finally {
            cursor.close();
        }
    }

    /**
     * Tests upgrading SQLite schema to v5 adds status column without data loss and defaults to STATUS_ACTIVE.
     */
    public void testDatabaseUpgradeV5PreservesDataAndDefaultsStatus() {
        mDb.execSQL("DROP TABLE IF EXISTS " + NotePad.Notes.TABLE_NAME);
        mDb.execSQL("CREATE TABLE " + NotePad.Notes.TABLE_NAME + " ("
                + NotePad.Notes._ID + " INTEGER PRIMARY KEY,"
                + NotePad.Notes.COLUMN_NAME_TITLE + " TEXT,"
                + NotePad.Notes.COLUMN_NAME_NOTE + " TEXT,"
                + NotePad.Notes.COLUMN_NAME_CREATE_DATE + " INTEGER,"
                + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " INTEGER,"
                + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '',"
                + NotePad.Notes.COLUMN_NAME_COLOR + " INTEGER DEFAULT -1,"
                + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0"
                + ");");

        mDb.execSQL("INSERT INTO " + NotePad.Notes.TABLE_NAME + " ("
                + NotePad.Notes.COLUMN_NAME_TITLE + ", "
                + NotePad.Notes.COLUMN_NAME_NOTE + ", "
                + NotePad.Notes.COLUMN_NAME_CREATE_DATE + ", "
                + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + ") VALUES ("
                + "'SchemaV4Note', 'Existing data', 1000, 2000);");

        getProvider().getOpenHelperForTest().onUpgrade(mDb, 4, 5);

        Cursor cursor = mDb.rawQuery("SELECT "
                + NotePad.Notes.COLUMN_NAME_TITLE + ", "
                + NotePad.Notes.COLUMN_NAME_STATUS
                + " FROM " + NotePad.Notes.TABLE_NAME, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("SchemaV4Note", cursor.getString(0));
            assertEquals(NotePad.Notes.STATUS_ACTIVE, cursor.getInt(1));
        } finally {
            cursor.close();
        }
    }

    /**
     * Tests note status transitions (ACTIVE -> ARCHIVED -> TRASHED -> ACTIVE) via ContentProvider.
     */
    public void testStatusColumnLifecycleAndTransitions() {
        ContentValues values = new ContentValues();
        values.put(NotePad.Notes.COLUMN_NAME_TITLE, "LifecycleNote");
        values.put(NotePad.Notes.COLUMN_NAME_NOTE, "Lifecycle content");

        Uri noteUri = mMockResolver.insert(NotePad.Notes.CONTENT_URI, values);
        assertNotNull(noteUri);

        // 1. Initial insert defaults to STATUS_ACTIVE (0)
        Cursor cursor = mMockResolver.query(noteUri,
                new String[] { NotePad.Notes.COLUMN_NAME_STATUS }, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals(NotePad.Notes.STATUS_ACTIVE, cursor.getInt(0));
        } finally {
            cursor.close();
        }

        // 2. Transition to STATUS_ARCHIVED (1)
        ContentValues archiveValues = new ContentValues();
        archiveValues.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ARCHIVED);
        mMockResolver.update(noteUri, archiveValues, null, null);

        cursor = mMockResolver.query(noteUri,
                new String[] { NotePad.Notes.COLUMN_NAME_STATUS }, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals(NotePad.Notes.STATUS_ARCHIVED, cursor.getInt(0));
        } finally {
            cursor.close();
        }

        // 3. Transition to STATUS_TRASHED (2)
        ContentValues trashValues = new ContentValues();
        trashValues.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_TRASHED);
        mMockResolver.update(noteUri, trashValues, null, null);

        cursor = mMockResolver.query(noteUri,
                new String[] { NotePad.Notes.COLUMN_NAME_STATUS }, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals(NotePad.Notes.STATUS_TRASHED, cursor.getInt(0));
        } finally {
            cursor.close();
        }

        // 4. Restore back to STATUS_ACTIVE (0)
        ContentValues restoreValues = new ContentValues();
        restoreValues.put(NotePad.Notes.COLUMN_NAME_STATUS, NotePad.Notes.STATUS_ACTIVE);
        mMockResolver.update(noteUri, restoreValues, null, null);

        cursor = mMockResolver.query(noteUri,
                new String[] { NotePad.Notes.COLUMN_NAME_STATUS }, null, null, null);
        assertNotNull(cursor);
        try {
            assertTrue(cursor.moveToFirst());
            assertEquals(NotePad.Notes.STATUS_ACTIVE, cursor.getInt(0));
        } finally {
            cursor.close();
        }
    }

    /**
     * Tests MIME type resolution for share image URI route.
     */
    public void testShareImageUriMatcherAndMimeType() {
        Uri shareUri = Uri.parse("content://" + NotePad.AUTHORITY + "/share_image/123");
        String mimeType = mMockResolver.getType(shareUri);
        assertEquals("image/png", mimeType);
    }

    /**
     * Tests openFile streaming route for shared note card PNGs.
     */
    public void testShareImageOpenFileStreaming() throws Exception {
        java.io.File cacheDir = getProvider().getContext().getCacheDir();
        if (cacheDir != null && !cacheDir.exists()) {
            cacheDir.mkdirs();
        }
        java.io.File testImage = new java.io.File(cacheDir, "shared_note_888.png");
        java.io.FileOutputStream fos = new java.io.FileOutputStream(testImage);
        try {
            fos.write("MOCK_PNG_DATA".getBytes("UTF-8"));
            fos.flush();
        } finally {
            fos.close();
        }

        try {
            Uri validUri = Uri.parse("content://" + NotePad.AUTHORITY + "/share_image/888");
            ParcelFileDescriptor pfd = getProvider().openFile(validUri, "r");
            assertNotNull(pfd);
            pfd.close();

            // Missing file throws FileNotFoundException
            Uri missingUri = Uri.parse("content://" + NotePad.AUTHORITY + "/share_image/99999");
            try {
                getProvider().openFile(missingUri, "r");
                fail("Expected FileNotFoundException for non-existent image");
            } catch (java.io.FileNotFoundException expected) {
                // Expected
            }
        } finally {
            testImage.delete();
        }
    }

    /**
     * Tests upgrading SQLite schema from v5 to v6 adds tags and style_spans columns
     * without data loss and defaults both to empty string "".
     */
    public void testDatabaseUpgradeV5ToV6PreservesDataAndDefaultsColumns() {
        mDb.execSQL("DROP TABLE IF EXISTS " + NotePad.Notes.TABLE_NAME);
        mDb.execSQL("CREATE TABLE " + NotePad.Notes.TABLE_NAME + " ("
                + NotePad.Notes._ID + " INTEGER PRIMARY KEY,"
                + NotePad.Notes.COLUMN_NAME_TITLE + " TEXT,"
                + NotePad.Notes.COLUMN_NAME_NOTE + " TEXT,"
                + NotePad.Notes.COLUMN_NAME_CREATE_DATE + " INTEGER,"
                + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + " INTEGER,"
                + NotePad.Notes.COLUMN_NAME_CATEGORY + " TEXT DEFAULT '',"
                + NotePad.Notes.COLUMN_NAME_COLOR + " INTEGER DEFAULT -1,"
                + NotePad.Notes.COLUMN_NAME_IS_PINNED + " INTEGER DEFAULT 0,"
                + NotePad.Notes.COLUMN_NAME_STATUS + " INTEGER DEFAULT 0"
                + ");");

        mDb.execSQL("INSERT INTO " + NotePad.Notes.TABLE_NAME + " ("
                + NotePad.Notes.COLUMN_NAME_TITLE + ", "
                + NotePad.Notes.COLUMN_NAME_NOTE + ", "
                + NotePad.Notes.COLUMN_NAME_CREATE_DATE + ", "
                + NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE + ") VALUES ("
                + "'SchemaV5Note', 'V5 body', 1000, 2000);");

        getProvider().getOpenHelperForTest().onUpgrade(mDb, 5, 6);

        Cursor cursor = mDb.rawQuery("SELECT "
                + NotePad.Notes.COLUMN_NAME_TITLE + ", "
                + NotePad.Notes.COLUMN_NAME_TAGS + ", "
                + NotePad.Notes.COLUMN_NAME_STYLE_SPANS
                + " FROM " + NotePad.Notes.TABLE_NAME, null);
        assertNotNull(cursor);
        try {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals("SchemaV5Note", cursor.getString(0));
            assertEquals("", cursor.getString(1));
            assertEquals("", cursor.getString(2));
        } finally {
            cursor.close();
        }
    }

    /**
     * Tests tags and style_spans defaults on insert and round-trip update via ContentProvider.
     */
    public void testTagsAndStyleSpansCrudAndDefaults() {
        ContentValues initial = new ContentValues();
        initial.put(NotePad.Notes.COLUMN_NAME_TITLE, "RichNote");
        initial.put(NotePad.Notes.COLUMN_NAME_NOTE, "Hello world");
        Uri uri = mMockResolver.insert(NotePad.Notes.CONTENT_URI, initial);
        assertNotNull(uri);

        Cursor c = mMockResolver.query(uri, new String[] {
                NotePad.Notes.COLUMN_NAME_TAGS,
                NotePad.Notes.COLUMN_NAME_STYLE_SPANS
        }, null, null, null);
        assertNotNull(c);
        try {
            assertTrue(c.moveToFirst());
            assertEquals("", c.getString(0));
            assertEquals("", c.getString(1));
        } finally {
            c.close();
        }

        ContentValues update = new ContentValues();
        update.put(NotePad.Notes.COLUMN_NAME_TAGS, "work,ideas");
        update.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS, "[{\"s\":0,\"e\":5,\"t\":\"B\"}]");
        assertEquals(1, mMockResolver.update(uri, update, null, null));

        c = mMockResolver.query(uri, new String[] {
                NotePad.Notes.COLUMN_NAME_TAGS,
                NotePad.Notes.COLUMN_NAME_STYLE_SPANS
        }, null, null, null);
        assertNotNull(c);
        try {
            assertTrue(c.moveToFirst());
            assertEquals("work,ideas", c.getString(0));
            assertEquals("[{\"s\":0,\"e\":5,\"t\":\"B\"}]", c.getString(1));
        } finally {
            c.close();
        }
    }

    /**
     * Tests TagHelper normalization, formatting, distinct query, and exact SQL boundary matching.
     */
    public void testTagHelperNormalizationAndExactBoundaryFilter() {
        List<String> normalized = TagHelper.normalizeTags(
                Arrays.asList(" #工作 ", "工作\n计划，#灵感", "工作", "  #  "));
        assertEquals(3, normalized.size());
        assertEquals("工作", normalized.get(0));
        assertEquals("工作 计划", normalized.get(1));
        assertEquals("灵感", normalized.get(2));
        assertEquals("工作,工作 计划,灵感", TagHelper.serializeTags(normalized));
        assertEquals("#工作  #工作 计划 +1",
                TagHelper.formatTagsForDisplay("工作,工作 计划,灵感", 2));

        ContentValues vExact = new ContentValues();
        vExact.put(NotePad.Notes.COLUMN_NAME_TITLE, "ExactTagNote");
        vExact.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body 1");
        vExact.put(NotePad.Notes.COLUMN_NAME_TAGS, "工作,生活");
        mMockResolver.insert(NotePad.Notes.CONTENT_URI, vExact);

        ContentValues vPrefix = new ContentValues();
        vPrefix.put(NotePad.Notes.COLUMN_NAME_TITLE, "PrefixTagNote");
        vPrefix.put(NotePad.Notes.COLUMN_NAME_NOTE, "Body 2");
        vPrefix.put(NotePad.Notes.COLUMN_NAME_TAGS, "工作计划");
        mMockResolver.insert(NotePad.Notes.CONTENT_URI, vPrefix);

        Cursor filtered = mMockResolver.query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_TITLE },
                TagHelper.buildExactTagSelection(),
                new String[] { TagHelper.buildExactTagSelectionArg("工作") },
                null
        );
        assertNotNull(filtered);
        try {
            assertEquals(1, filtered.getCount());
            assertTrue(filtered.moveToFirst());
            assertEquals("ExactTagNote", filtered.getString(0));
        } finally {
            filtered.close();
        }

        List<String> distinct = TagHelper.queryDistinctTags(mMockResolver);
        assertTrue(distinct.contains("工作"));
        assertTrue(distinct.contains("生活"));
        assertTrue(distinct.contains("工作计划"));
    }

    /**
     * Tests RichTextSpanHelper serialization, splitting, clamping, and IME UnderlineSpan exclusion.
     */
    public void testRichTextSpanHelperRoundTripSplittingAndImeExclusion() {
        SpannableStringBuilder ssb = new SpannableStringBuilder("Hello Rich World");
        RichTextSpanHelper.toggleInlineStyle(ssb, 0, 10, RichTextSpanHelper.TYPE_BOLD);
        assertTrue(RichTextSpanHelper.isStyleActive(ssb, 0, 10, RichTextSpanHelper.TYPE_BOLD));

        // Un-toggle middle sub-range [5, 6) -> splits into [0, 5) and [6, 10)
        RichTextSpanHelper.toggleInlineStyle(ssb, 5, 6, RichTextSpanHelper.TYPE_BOLD);
        assertTrue(RichTextSpanHelper.isStyleActive(ssb, 0, 5, RichTextSpanHelper.TYPE_BOLD));
        assertFalse(RichTextSpanHelper.isStyleActive(ssb, 5, 6, RichTextSpanHelper.TYPE_BOLD));
        assertTrue(RichTextSpanHelper.isStyleActive(ssb, 6, 10, RichTextSpanHelper.TYPE_BOLD));

        // Attach raw IME composing UnderlineSpan -> must NOT be serialized
        ssb.setSpan(new UnderlineSpan(), 11, 16,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE | Spanned.SPAN_COMPOSING);
        // Attach user RichUnderlineSpan -> MUST be serialized
        RichTextSpanHelper.toggleInlineStyle(ssb, 6, 10, RichTextSpanHelper.TYPE_UNDERLINE);

        String json = RichTextSpanHelper.serializeSpans(ssb);
        assertTrue(json.contains("\"t\":\"B\""));
        assertTrue(json.contains("\"t\":\"U\""));
        assertFalse(json.contains("\"s\":11"));

        // Round-trip into a fresh SpannableStringBuilder
        SpannableStringBuilder restored = new SpannableStringBuilder("Hello Rich World");
        RichTextSpanHelper.applySpans(restored, json);
        assertTrue(RichTextSpanHelper.isStyleActive(restored, 0, 5, RichTextSpanHelper.TYPE_BOLD));
        assertFalse(RichTextSpanHelper.isStyleActive(restored, 5, 6, RichTextSpanHelper.TYPE_BOLD));
        assertTrue(RichTextSpanHelper.isStyleActive(restored, 6, 10, RichTextSpanHelper.TYPE_BOLD));
        assertTrue(RichTextSpanHelper.isStyleActive(restored, 6, 10, RichTextSpanHelper.TYPE_UNDERLINE));

        // Malformed JSON and out-of-bounds clamping never crash
        RichTextSpanHelper.applySpans(restored, "not-valid-json");
        RichTextSpanHelper.applySpans(restored, "[{\"s\":-5,\"e\":999,\"t\":\"HL\"}]");
        assertTrue(RichTextSpanHelper.isStyleActive(restored, 0, restored.length(),
                RichTextSpanHelper.TYPE_HIGHLIGHT));
    }

    /**
     * Tests TodoHelper bullet/numbered list toggling, Enter continuation, and span isolation.
     */
    public void testTodoHelperListsContinuationAndSpanIsolation() {
        EditText editText = new EditText(getContext());
        editText.setText("First item");
        editText.setSelection(0);

        TodoHelper.toggleCurrentLineBullet(editText);
        assertEquals("• First item", editText.getText().toString());

        // Mutual exclusion: switching bullet -> numbered replaces prefix cleanly
        TodoHelper.toggleCurrentLineNumbered(editText);
        assertEquals("1. First item", editText.getText().toString());

        // Enter continuation increments 1. -> 2.
        editText.getText().append("\n");
        int nlPos = editText.getText().toString().indexOf('\n');
        TodoHelper.handleTodoAutoContinuationOnNewline(editText, editText.getText(), nlPos);
        assertEquals("1. First item\n2. ", editText.getText().toString());

        // Enter on empty "2. " exits numbered list
        editText.getText().append("\n");
        int secondNl = editText.getText().toString().lastIndexOf('\n');
        TodoHelper.handleTodoAutoContinuationOnNewline(editText, editText.getText(), secondNl);
        assertEquals("1. First item\n", editText.getText().toString());

        // Verify TodoHelper.applyTodoCompletedSpans preserves user RichBoldSpan
        SpannableStringBuilder mixed = new SpannableStringBuilder("☑ Done bold task");
        RichTextSpanHelper.toggleInlineStyle(mixed, 7, 11, RichTextSpanHelper.TYPE_BOLD);
        TodoHelper.applyTodoCompletedSpans(mixed);
        assertTrue(RichTextSpanHelper.isStyleActive(mixed, 7, 11, RichTextSpanHelper.TYPE_BOLD));
        assertEquals(1, mixed.getSpans(0, mixed.length(),
                TodoHelper.TodoStrikethroughSpan.class).length);
    }

    /**
     * Tests BackupRestoreHelper v6 JSON export/import and legacy v5 JSON compatibility.
     */
    public void testBackupRestoreHelperV6AndLegacyCompatibility() throws Exception {
        ContentValues v = new ContentValues();
        v.put(NotePad.Notes.COLUMN_NAME_TITLE, "BackupV6");
        v.put(NotePad.Notes.COLUMN_NAME_NOTE, "Formatted body");
        v.put(NotePad.Notes.COLUMN_NAME_TAGS, "tagA,tagB");
        v.put(NotePad.Notes.COLUMN_NAME_STYLE_SPANS, "[{\"s\":0,\"e\":9,\"t\":\"B\"}]");
        mMockResolver.insert(NotePad.Notes.CONTENT_URI, v);

        String exported = BackupRestoreHelper.exportNotesToJsonString(mMockResolver);
        JSONObject root = new JSONObject(exported);
        assertEquals(6, root.getInt("version"));
        JSONArray arr = root.getJSONArray("notes");
        assertEquals(1, arr.length());
        assertEquals("tagA,tagB", arr.getJSONObject(0).getString(NotePad.Notes.COLUMN_NAME_TAGS));

        // Clear DB and restore v6 + legacy v5 JSON
        mMockResolver.delete(NotePad.Notes.CONTENT_URI, null, null);
        assertEquals(1, BackupRestoreHelper.restoreNotesFromJsonString(mMockResolver, exported));

        String legacyV5Json = "{\"version\":5,\"notes\":[{\"title\":\"LegacyV5\",\"note\":\"Plain\"}]}";
        assertEquals(1, BackupRestoreHelper.restoreNotesFromJsonString(mMockResolver, legacyV5Json));

        Cursor c = mMockResolver.query(NotePad.Notes.CONTENT_URI, new String[] {
                NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_TAGS,
                NotePad.Notes.COLUMN_NAME_STYLE_SPANS
        }, NotePad.Notes.COLUMN_NAME_TITLE + " = ?", new String[] { "LegacyV5" }, null);
        assertNotNull(c);
        try {
            assertTrue(c.moveToFirst());
            assertEquals("", c.getString(1));
            assertEquals("", c.getString(2));
        } finally {
            c.close();
        }
    }

    private static class NoteInfo {
        String title;
        String note;
        long createDate;
        long modDate;

        public NoteInfo(String t, String n) {
            title = t;
            note = n;
            createDate = 0;
            modDate = 0;
        }

        public void setCreationDate(long c) {
            createDate = c;
        }

        public void setModificationDate(long m) {
            modDate = m;
        }

        public ContentValues getContentValues() {
            ContentValues v = new ContentValues();
            v.put(NotePad.Notes.COLUMN_NAME_TITLE, title);
            v.put(NotePad.Notes.COLUMN_NAME_NOTE, note);
            v.put(NotePad.Notes.COLUMN_NAME_CREATE_DATE, createDate);
            v.put(NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, modDate);
            return v;
        }
    }
}
