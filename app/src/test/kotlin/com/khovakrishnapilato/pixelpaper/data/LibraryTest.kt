package com.khovakrishnapilato.pixelpaper.data

import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.KindTotal
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.ui.daysLeft
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    @Test
    fun `four turns bring a page back`() {
        val turned = generateSequence(Recipe()) { it.turned() }.take(5).map { it.rotation }.toList()
        assertEquals(listOf(0, 90, 180, 270, 0), turned)
        assertFalse(Recipe(rotation = 90).isIdentity)
        assertTrue(Recipe(rotation = 90).onlyTurns)
        assertTrue(Recipe().isIdentity)
    }

    @Test
    fun `names are cleaned and bounded`() {
        assertEquals("a b", Library.cleanTitle("  a \n b "))
        assertEquals(Limits.TITLE_LENGTH, Library.cleanTitle("x".repeat(400)).length)
    }

    @Test
    fun `what is typed is searched as it is`() {
        assertEquals("100\\% \\_a\\\\", TableQuery.escapeLike("100% _a\\"))
    }

    @Test
    fun `gatherings take no space of their own`() {
        val report = StorageReport.of(
            listOf(
                KindTotal(ItemKind.PHOTO, trashed = false, items = 2, bytes = 100),
                KindTotal(ItemKind.ALBUM, trashed = false, items = 1, bytes = 100),
                KindTotal(ItemKind.PDF, trashed = true, items = 1, bytes = 30),
            ),
            cache = 5,
            free = 1_000,
        )
        assertEquals(135, report.used)
        assertEquals(1, report.trashItems)
    }

    @Test
    fun `the trash counts down to zero`() {
        val day = Duration.ofDays(1).toMillis()
        assertEquals(30, daysLeft(deletedAt = 0, now = 0))
        assertEquals(1, daysLeft(deletedAt = 0, now = 29 * day))
        assertEquals(0, daysLeft(deletedAt = 0, now = 90 * day))
    }
}
