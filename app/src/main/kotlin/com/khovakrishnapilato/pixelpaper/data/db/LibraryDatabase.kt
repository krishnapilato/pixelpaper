package com.khovakrishnapilato.pixelpaper.data.db

import android.content.Context
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import com.khovakrishnapilato.pixelpaper.data.edit.RecipeConverter

@Database(entities = [ItemEntity::class, PageEntity::class], version = 6)
@ColumnTypeConverters(RecipeConverter::class)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun table(): TableDao

    companion object {
        /** The file the Flutter app has been writing since 1.0: same name, so an update finds it. */
        private const val FILE_NAME = "pixelpaper.db"

        fun open(context: Context): LibraryDatabase =
            Room.databaseBuilder(context, LibraryDatabase::class.java, FILE_NAME)
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(FlutterLibraryMigration, RecipeMigration)
                .addCallback(
                    object : Callback() {
                        override suspend fun onOpen(connection: SQLiteConnection) {
                            // A removed title must not be recoverable from the file.
                            connection.prepare("PRAGMA secure_delete = ON").use { it.step() }
                        }
                    },
                )
                .build()
    }
}

/**
 * The archive and the gallery of the Flutter app (schema 4) become one table.
 *
 * Nothing on disk moves: rows keep the absolute paths they had. Folders do not exist any more as places,
 * so their name stays on each item, where search finds it.
 */
internal object FlutterLibraryMigration : Migration(startVersion = 4, endVersion = 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        STATEMENTS.forEach { connection.execSQL(it) }
    }

    /** Album rows are numbered after the PDFs and photos through this offset-free mapping column. */
    private val STATEMENTS = listOf(
        """
        CREATE TABLE IF NOT EXISTS `items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `path` TEXT,
            `title` TEXT NOT NULL DEFAULT '', `folder` TEXT NOT NULL DEFAULT '', `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, `page_count` INTEGER NOT NULL,
            `size_bytes` INTEGER NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL,
            `rotation` INTEGER NOT NULL DEFAULT 0, `light` INTEGER NOT NULL DEFAULT 0,
            `contrast` INTEGER NOT NULL DEFAULT 0
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS `pages` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `item_id` INTEGER NOT NULL, `path` TEXT NOT NULL,
            `position` INTEGER NOT NULL, `size_bytes` INTEGER NOT NULL, `rotation` INTEGER NOT NULL DEFAULT 0,
            `light` INTEGER NOT NULL DEFAULT 0, `contrast` INTEGER NOT NULL DEFAULT 0,
            FOREIGN KEY(`item_id`) REFERENCES `items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
        )
        """,
        // Documents keep their id, so pages can follow them; photos take the ids after.
        """
        INSERT INTO items(id, kind, path, title, folder, created_at, updated_at, deleted_at, page_count, size_bytes,
            width, height)
        SELECT d.id, CASE d.kind WHEN 'album' THEN 'ALBUM' ELSE 'PDF' END,
            CASE d.kind WHEN 'album' THEN NULL ELSE d.path END, d.title, COALESCE(f.name, ''), d.created_at,
            d.updated_at, d.deleted_at, d.page_count, d.size_bytes, 0, 0
        FROM documents d LEFT JOIN folders f ON f.id = d.folder_id
        """,
        """
        INSERT INTO items(kind, path, title, folder, created_at, updated_at, deleted_at, page_count, size_bytes,
            width, height)
        SELECT 'PHOTO', c.path, '', COALESCE(f.name, ''), c.created_at, c.created_at, c.deleted_at, 1, c.size_bytes,
            c.width, c.height
        FROM captures c LEFT JOIN folders f ON f.id = c.folder_id ORDER BY c.id
        """,
        // The old app never stored the size of a page: the document's is shared out evenly.
        """
        INSERT INTO pages(item_id, path, position, size_bytes)
        SELECT d.id, d.path || '/' || p.file_name,
            ROW_NUMBER() OVER (PARTITION BY p.document_id ORDER BY p.position, p.id) - 1,
            d.size_bytes / MAX(1, d.page_count)
        FROM document_pages p JOIN documents d ON d.id = p.document_id AND d.kind = 'album'
        """,
        "DROP TABLE document_pages",
        "DROP TABLE documents",
        "DROP TABLE captures",
        "DROP TABLE folders",
        "CREATE INDEX IF NOT EXISTS `index_items_deleted_at_created_at` ON `items` (`deleted_at`, `created_at`)",
        "CREATE INDEX IF NOT EXISTS `index_items_deleted_at_kind_created_at` " +
            "ON `items` (`deleted_at`, `kind`, `created_at`)",
        "CREATE INDEX IF NOT EXISTS `index_items_path` ON `items` (`path`)",
        "CREATE INDEX IF NOT EXISTS `index_pages_item_id_position` ON `pages` (`item_id`, `position`)",
        "CREATE INDEX IF NOT EXISTS `index_pages_path` ON `pages` (`path`)",
    )
}

/** Three columns become one text, because a recipe can now hold much more than light, contrast and a turn. */
internal object RecipeMigration : Migration(startVersion = 5, endVersion = 6) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf("items", "pages").forEach { table ->
            connection.execSQL("ALTER TABLE $table ADD COLUMN `recipe` TEXT NOT NULL DEFAULT ''")
            connection.execSQL(
                "UPDATE $table SET recipe = 'rotation=' || rotation || ';light=' || (light * 22 / 10) || " +
                    "';contrast=' || contrast WHERE rotation != 0 OR light != 0 OR contrast != 0",
            )
            listOf("rotation", "light", "contrast").forEach {
                connection.execSQL("ALTER TABLE $table DROP COLUMN $it")
            }
        }
    }
}
