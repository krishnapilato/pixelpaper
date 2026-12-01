package com.khovakrishnapilato.pixelpaper.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * Which items are picked up, in the order they were picked: the order is that of the pages.
 *
 * It lives outside the list's data on purpose. Picking one sheet changes the number on that tile and on the ones
 * after it; the list itself is not rebuilt and no row is read again.
 */
@Stable
class Selection(initial: List<Long> = emptyList()) {
    private val picked: SnapshotStateList<Long> = mutableStateListOf<Long>().apply { addAll(initial) }

    val ids: List<Long> get() = picked.toList()
    val size: Int get() = picked.size
    val isActive: Boolean get() = picked.isNotEmpty()

    /** Place in the order, from 1; zero when not picked. */
    fun order(id: Long): Int = picked.indexOf(id) + 1

    operator fun contains(id: Long): Boolean = id in picked

    fun toggle(id: Long) {
        if (!picked.remove(id)) picked.add(id)
    }

    fun add(id: Long) {
        if (id !in picked) picked.add(id)
    }

    fun remove(ids: Collection<Long>) {
        picked.removeAll(ids)
    }

    fun clear() = picked.clear()
}
