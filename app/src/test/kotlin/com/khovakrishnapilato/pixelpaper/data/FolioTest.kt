package com.khovakrishnapilato.pixelpaper.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolioTest {
    @Test
    fun `counts both sides of a leaf`() {
        val shown = generateSequence(Folio(0)) { it.next }.take(4).map { it.toString() }.toList()
        assertEquals(listOf("1r", "1v", "2r", "2v"), shown)
    }

    @Test
    fun `reads what it writes`() {
        repeat(20) { assertEquals(Folio(it), Folio.parse(Folio(it).toString())) }
        assertEquals(Folio(6), Folio.parse(" 4 "))
        assertNull(Folio.parse("0r"))
        assertNull(Folio.parse("recto"))
        assertEquals("Ms. 12, c. 4r", Folio(6).label("Ms. 12"))
    }
}
