package com.khovakrishnapilato.pixelpaper.data

import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.KindTotal

/** Where the space goes. Gatherings weigh nothing: they are lists of files already counted. */
data class StorageReport(
    val photos: Long = 0,
    val pdfs: Long = 0,
    val trash: Long = 0,
    val trashItems: Int = 0,
    val cache: Long = 0,
    val free: Long = 0,
) {
    val used: Long get() = photos + pdfs + trash + cache

    companion object {
        fun of(totals: List<KindTotal>, cache: Long, free: Long): StorageReport {
            fun bytes(kind: ItemKind) = totals.filter { it.kind == kind && !it.trashed }.sumOf { it.bytes }
            val trashed = totals.filter { it.trashed }
            return StorageReport(
                photos = bytes(ItemKind.PHOTO),
                pdfs = bytes(ItemKind.PDF),
                trash = trashed.filter { it.kind != ItemKind.ALBUM }.sumOf { it.bytes },
                trashItems = trashed.sumOf { it.items },
                cache = cache,
                free = free,
            )
        }
    }
}
