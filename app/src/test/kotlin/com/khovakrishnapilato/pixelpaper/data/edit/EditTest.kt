package com.khovakrishnapilato.pixelpaper.data.edit

import com.khovakrishnapilato.pixelpaper.media.PaperMap
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EditTest {
    private val full = Recipe(
        rotation = 270,
        mirrored = true,
        straighten = -3.5f,
        crop = Crop(0.1f, 0.2f, 0.9f, 0.8f),
        corners = Corners.INSET,
        adjustments = mapOf(Adjustment.LIGHT to 12, Adjustment.TINT to -100),
        look = Look.INK,
        marks = "123e4567-e89b-12d3-a456-426614174000",
    )

    @Test
    fun `a recipe survives being stored, and a damaged one is the photograph as shot`() {
        assertEquals(full, Recipe.decode(full.encode()))
        assertEquals("", Recipe().encode())
        assertTrue(Recipe.decode("rotation=x;crop=1,2;corners=0,0,0,0,0,0,0,0;look=?;marks=../../x").isIdentity)
        assertEquals(Recipe(rotation = 90), Recipe.decode("rotation=90;light=0;contrast=0;later=9"))
    }

    @Test
    fun `four turns and two flips bring everything back`() {
        assertEquals(full.crop, generateSequence(full) { it.turned() }.elementAt(4).crop.rounded())
        assertEquals(full, full.flipped().flipped().let { it.copy(crop = it.crop.rounded()) })
    }

    private fun Crop.rounded(): Crop {
        fun round(value: Float) = Math.round(value * 1000) / 1000f
        return Crop(round(left), round(top), round(right), round(bottom))
    }

    @Test
    fun `corners of a page are laid on the corners of the frame`() {
        val stage = Stage.framed(Recipe(corners = Corners.INSET), 1_000, 500)
        assertNear(Spot(0.0, 0.0), stage.matrix.map(100.0, 50.0))
        assertNear(Spot(stage.width, stage.height), stage.matrix.map(900.0, 450.0))
        val back = stage.matrix.inverse()
        assertNear(Spot(900.0, 50.0), back.map(stage.width, 0.0))
    }

    @Test
    fun `a turned page has its sides swapped and its corners inside`() {
        val stage = Stage.finished(Recipe(rotation = 90), 400, 300)
        assertEquals(300.0, stage.width, 0.001)
        assertNear(Spot(300.0, 0.0), stage.matrix.map(0.0, 0.0))
        val straightened = Stage.framed(Recipe(straighten = 20f), 400, 300).matrix.inverse()
        listOf(Spot(0.0, 0.0), Spot(400.0, 0.0), Spot(400.0, 300.0), Spot(0.0, 300.0)).map(straightened::map).forEach {
            assertTrue(it.x in -0.01..400.01 && it.y in -0.01..300.01)
        }
    }

    private fun assertNear(expected: Spot, actual: Spot) {
        assertEquals(expected.x, actual.x, 0.01)
        assertEquals(expected.y, actual.y, 0.01)
    }

    @Test
    fun `a crop never leaves the frame nor loses its shape`() {
        val whole = Crop()
        assertEquals(whole, CropDrag.drag(whole, CropHandle.BOTTOM_RIGHT, 3f, 3f, null))
        val small = CropDrag.drag(whole, CropHandle.TOP_LEFT, 5f, 5f, null)
        assertEquals(CropDrag.MIN_SIDE, small.width, 0.001f)
        val locked = CropDrag.drag(CropDrag.largest(0.5f), CropHandle.BOTTOM_RIGHT, -0.2f, -0.2f, 0.5f)
        assertEquals(0.5f, locked.width / locked.height, 0.001f)
        val moved = CropDrag.drag(Crop(0.2f, 0.2f, 0.6f, 0.6f), CropHandle.INSIDE, 9f, -9f, null)
        assertEquals(1f, moved.right, 0.001f)
        assertEquals(0f, moved.top, 0.001f)
        assertFalse(Corners.INSET.with(0, Point(0.95f, 0.95f)).isConvex)
    }

    @Test
    fun `marks come back as they were and damage is not skipped`() {
        val marks = listOf(
            Mark(MarkTool.PEN, -1, 0.01f, listOf(MarkPoint(0.1f, 0.2f, 0.5f), MarkPoint(0.3f, 0.4f))),
            Mark(MarkTool.TEXT, 7, 0.02f, listOf(MarkPoint(0f, 0f), MarkPoint(1f, 0f)), "πάντα ῥεῖ"),
        )
        val bytes = ByteArrayOutputStream().also { MarkCodec.write(marks, it) }.toByteArray()
        assertEquals(marks, MarkCodec.read(bytes.inputStream()))
        assertThrows(IOException::class.java) { MarkCodec.read(bytes.copyOf(bytes.size - 3).inputStream()) }
    }

    @get:org.junit.Rule
    val folder = org.junit.rules.TemporaryFolder()

    @Test
    fun `an unsaved edit outlives the app, and a broken one is ignored`() {
        val drafts = DraftStore(folder.newFolder("drafts"))
        val edit = Edit(full, listOf(Mark(MarkTool.PEN, 1, 0.01f, listOf(MarkPoint(0.1f, 0.1f)))))
        drafts.write(DraftStore.page(7), edit)
        assertEquals(edit, drafts.read(DraftStore.page(7)))
        assertEquals(null, drafts.read(DraftStore.photo(7)))
        java.io.File(folder.root, "drafts/page-7").writeText("broken")
        assertEquals(null, drafts.read(DraftStore.page(7)))
        drafts.delete(DraftStore.page(7))
        assertThrows(IllegalArgumentException::class.java) { drafts.read("../photo-1") }
    }

    @Test
    fun `undo reaches back to the start`() {
        val steps = (1..5).map { Edit(Recipe(rotation = it * 90 % 360, straighten = it.toFloat())) }
        val history = steps.fold(EditHistory.of(Edit())) { all, step -> all.push(step) }
        val start = generateSequence(history) { it.undo() }.elementAt(9)
        assertEquals(Edit(), start.current)
        assertFalse(start.isChanged)
        assertEquals(steps[0], start.redo().current)
        assertFalse(start.redo().push(steps[3]).canRedo)
    }

    @Test
    fun `the paper is what is bright, not what is written on it`() {
        val columns = 2
        val rows = 2
        val pixels = IntArray(columns * 12 * rows * 12) { if (it % 4 == 0) 0xFF000000.toInt() else 0xFFE0D0B0.toInt() }
        assertTrue(PaperMap.blocks(pixels, columns, rows).all { it == 0xFFE0D0B0.toInt() })
    }
}
