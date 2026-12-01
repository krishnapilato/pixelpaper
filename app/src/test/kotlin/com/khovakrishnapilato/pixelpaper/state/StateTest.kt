package com.khovakrishnapilato.pixelpaper.state

import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.files.NotEnoughSpaceException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StateTest {
    @Test
    fun `the order of picking is the order of the pages`() {
        val selection = Selection()
        listOf(5L, 9L, 2L).forEach(selection::toggle)
        assertEquals(2, selection.order(9))
        selection.toggle(5)
        assertEquals(listOf(9L, 2L), selection.ids)
        assertEquals(0, selection.order(5))
        selection.add(9)
        assertEquals(2, selection.size)
    }

    @Test
    fun `the loading indicator stays for its whole time`() = runTest {
        val work = Work(this, Messages())
        var finishedAt = -1L
        work.start(R.string.work_creating, minimumMillis = 4_000, onDone = { _: Unit -> finishedAt = currentTime }) {
            delay(100)
        }
        advanceTimeBy(3_900)
        assertNotNull(work.progress.value)
        advanceUntilIdle()
        assertEquals(4_000, finishedAt)
        assertNull(work.progress.value)
    }

    @Test
    fun `one job at a time, and a failure is said once`() = runTest {
        val messages = Messages()
        val work = Work(this, messages)
        assertTrue(work.start<Unit>(R.string.work_creating) { throw NotEnoughSpaceException() })
        assertFalse(work.start<Unit>(R.string.work_creating) { })
        advanceUntilIdle()
        assertNull(work.progress.value)
        val message = messages.pending.value.single()
        assertEquals(UiText.Plain(R.string.error_space), message.text)
        messages.shown(message)
        assertTrue(messages.pending.value.isEmpty())
    }
}
