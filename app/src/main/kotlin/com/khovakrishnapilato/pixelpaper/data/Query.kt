package com.khovakrishnapilato.pixelpaper.data

import androidx.room3.RoomRawQuery

enum class TableFilter { ALL, PHOTOS, DOCUMENTS }

enum class TableSort { NEWEST, OLDEST, NAME, LARGEST }

/** Everything that decides which items the table shows, and in which order. */
data class TableQuery(
    val text: String = "",
    val filter: TableFilter = TableFilter.ALL,
    val sort: TableSort = TableSort.NEWEST,
    val trashed: Boolean = false,
) {
    internal fun feed(): RoomRawQuery = build(FEED_COLUMNS, FEED_SOURCE)

    /** Photographs only, in the order of the table: what the viewer swipes through. */
    internal fun photoIds(): RoomRawQuery = copy(filter = TableFilter.PHOTOS).build("i.id", "items i")

    private fun build(columns: String, source: String): RoomRawQuery {
        val needle = text.trim()
        val where = buildList {
            add(if (trashed) "i.deleted_at IS NOT NULL" else "i.deleted_at IS NULL")
            when (filter) {
                TableFilter.ALL -> Unit
                TableFilter.PHOTOS -> add("i.kind = 'PHOTO'")
                TableFilter.DOCUMENTS -> add("i.kind != 'PHOTO'")
            }
            if (needle.isNotEmpty()) add("(i.title LIKE ? ESCAPE '\\' OR i.folder LIKE ? ESCAPE '\\')")
        }
        // The id breaks every tie, so equal keys never change place between two loads.
        val order = when {
            trashed -> "i.deleted_at DESC, i.id DESC"
            sort == TableSort.NEWEST -> "i.created_at DESC, i.id DESC"
            sort == TableSort.OLDEST -> "i.created_at ASC, i.id ASC"
            sort == TableSort.NAME -> "i.title = '', i.title COLLATE NOCASE, i.id DESC"
            else -> "i.size_bytes DESC, i.id DESC"
        }
        val sql = "SELECT $columns FROM $source WHERE ${where.joinToString(" AND ")} ORDER BY $order"
        return RoomRawQuery(sql) { statement ->
            if (needle.isNotEmpty()) {
                val pattern = "%${escapeLike(needle)}%"
                statement.bindText(1, pattern)
                statement.bindText(2, pattern)
            }
        }
    }

    internal companion object {
        private const val FEED_COLUMNS =
            "i.id, i.kind, i.title, COALESCE(p.path, i.path) AS cover, i.created_at, i.deleted_at, i.page_count, " +
                "i.size_bytes, COALESCE(p.recipe, i.recipe) AS recipe"
        private const val FEED_SOURCE = "items i LEFT JOIN pages p ON p.item_id = i.id AND p.position = 0"

        fun escapeLike(text: String): String = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    }
}
