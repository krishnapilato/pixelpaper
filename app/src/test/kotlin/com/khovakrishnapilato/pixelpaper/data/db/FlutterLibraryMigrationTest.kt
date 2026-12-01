package com.khovakrishnapilato.pixelpaper.data.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** What people already have must come along: the schema is the one the Flutter app shipped. */
class FlutterLibraryMigrationTest {
    private fun flutterDatabase(): SQLiteConnection = BundledSQLiteDriver().open(":memory:").apply {
        listOf(
            """CREATE TABLE documents (id INTEGER PRIMARY KEY AUTOINCREMENT, path TEXT NOT NULL UNIQUE,
               title TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
               page_count INTEGER NOT NULL DEFAULT 0, size_bytes INTEGER NOT NULL DEFAULT 0, thumbnail_path TEXT,
               folder_id INTEGER, deleted_at INTEGER, kind TEXT NOT NULL DEFAULT 'pdf')""",
            """CREATE TABLE captures (id INTEGER PRIMARY KEY AUTOINCREMENT, path TEXT NOT NULL UNIQUE,
               created_at INTEGER NOT NULL, size_bytes INTEGER NOT NULL DEFAULT 0,
               source TEXT NOT NULL DEFAULT 'camera', width INTEGER NOT NULL DEFAULT 0,
               height INTEGER NOT NULL DEFAULT 0, folder_id INTEGER, deleted_at INTEGER)""",
            """CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, kind TEXT NOT NULL,
               created_at INTEGER NOT NULL)""",
            """CREATE TABLE document_pages (id INTEGER PRIMARY KEY AUTOINCREMENT, document_id INTEGER NOT NULL,
               file_name TEXT NOT NULL, position INTEGER NOT NULL, created_at INTEGER NOT NULL, source_path TEXT)""",
            "INSERT INTO folders VALUES (1, 'Taxes', 'documents', 0)",
            """INSERT INTO documents(id, path, title, created_at, updated_at, page_count, size_bytes, folder_id, kind)
               VALUES (3, '/a/pdf/x.pdf', 'Invoice', 10, 11, 4, 400, 1, 'pdf'),
                      (7, '/a/albums/a1', 'Deed', 20, 21, 2, 600, NULL, 'album')""",
            "INSERT INTO document_pages VALUES (1, 7, 'p1.jpg', 5, 0, NULL), (2, 7, 'p2.jpg', 2, 0, NULL)",
            """INSERT INTO captures(id, path, created_at, size_bytes, deleted_at)
               VALUES (3, '/a/captures/c.jpg', 30, 90, 99)""",
        ).forEach { execSQL(it) }
    }

    private fun SQLiteConnection.rows(sql: String): List<List<String?>> = prepare(sql).use { statement ->
        buildList {
            while (statement.step()) {
                add(List(statement.getColumnCount()) { if (statement.isNull(it)) null else statement.getText(it) })
            }
        }
    }

    @Test
    fun `documents, albums and photographs become one table`() = runTest {
        flutterDatabase().use { database ->
            FlutterLibraryMigration.migrate(database)
            assertEquals(
                listOf(
                    listOf("3", "PDF", "/a/pdf/x.pdf", "Invoice", "Taxes", null),
                    listOf("7", "ALBUM", null, "Deed", "", null),
                    listOf("8", "PHOTO", "/a/captures/c.jpg", "", "", "99"),
                ),
                database.rows("SELECT id, kind, path, title, folder, deleted_at FROM items ORDER BY id"),
            )
        }
    }

    @Test
    fun `what was changed on a photograph becomes a recipe`() = runTest {
        flutterDatabase().use { database ->
            FlutterLibraryMigration.migrate(database)
            database.execSQL("UPDATE items SET rotation = 90, light = 10, contrast = -5 WHERE id = 8")
            RecipeMigration.migrate(database)
            assertEquals(
                listOf(listOf(""), listOf(""), listOf("rotation=90;light=22;contrast=-5")),
                database.rows("SELECT recipe FROM items ORDER BY id"),
            )
        }
    }

    @Test
    fun `pages keep their order and are counted from zero`() = runTest {
        flutterDatabase().use { database ->
            FlutterLibraryMigration.migrate(database)
            assertEquals(
                listOf(
                    listOf("7", "/a/albums/a1/p2.jpg", "0", "300"),
                    listOf("7", "/a/albums/a1/p1.jpg", "1", "300"),
                ),
                database.rows("SELECT item_id, path, position, size_bytes FROM pages ORDER BY position"),
            )
        }
    }
}
