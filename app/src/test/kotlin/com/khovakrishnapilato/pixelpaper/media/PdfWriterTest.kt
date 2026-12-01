package com.khovakrishnapilato.pixelpaper.media

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfWriterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun jpeg(name: String, width: Int, height: Int): File = folder.newFile(name).also {
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpg", it)
    }

    @Test
    fun `reads the size of a jpeg from its headers`() {
        assertEquals(JpegInfo(640, 480, 3), JpegInfo.read(jpeg("a.jpg", 640, 480)))
        assertNull(JpegInfo.read(folder.newFile("b.jpg").apply { writeText("not a photograph") }))
    }

    @Test
    fun `carries the bytes of the photograph untouched`() {
        val photo = jpeg("a.jpg", 64, 48)
        val output = ByteArrayOutputStream()
        PdfWriter(output, "Name (1)").use { it.addJpeg(photo, checkNotNull(JpegInfo.read(photo)), rotation = 90) }

        val pdf = output.toString(Charsets.ISO_8859_1)
        assertTrue(photo.readBytes().toString(Charsets.ISO_8859_1) in pdf)
        assertTrue("/Rotate 90" in pdf)
        assertTrue("/MediaBox [0 0 842 632]" in pdf)
    }

    @Test
    fun `thirty large photographs are written within the budget`() {
        val photo = jpeg("large.jpg", 4_000, 3_000)
        photo.appendBytes(ByteArray(PHOTO_BYTES - photo.length().toInt()))
        val info = checkNotNull(JpegInfo.read(photo))
        val target = folder.newFile("large.pdf")
        val started = System.nanoTime()
        PdfWriter(target.outputStream().buffered(), "Large").use { writer ->
            repeat(PHOTOS) { writer.addJpeg(photo, info, rotation = 0) }
        }
        val millis = (System.nanoTime() - started) / NANOS_PER_MILLI
        println("$PHOTOS photographs, ${target.length()} bytes: $millis ms")
        assertTrue("took $millis ms", millis < BUDGET_MILLIS)
        assertTrue(target.length() > PHOTOS.toLong() * PHOTO_BYTES)
    }

    private companion object {
        const val PHOTOS = 30
        const val PHOTO_BYTES = 8 * 1024 * 1024
        const val NANOS_PER_MILLI = 1_000_000L
        const val BUDGET_MILLIS = 4_000L
    }

    @Test
    fun `every offset of the table points to its object`() {
        val photos = List(3) { jpeg("$it.jpg", 32, 32) }
        val output = ByteArrayOutputStream()
        PdfWriter(output, "Title").use { writer ->
            photos.forEach { writer.addJpeg(it, checkNotNull(JpegInfo.read(it)), rotation = 0) }
        }
        val pdf = output.toString(Charsets.ISO_8859_1)
        val table = pdf.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        val rows = pdf.substring(table).lines().drop(3).takeWhile { it.endsWith("n ") }
        assertEquals(2 + 3 * photos.size + 1, rows.size)
        rows.forEachIndexed { index, row ->
            assertTrue(pdf.startsWith("${index + 1} 0 obj", row.substringBefore(" ").toInt()))
        }
        assertTrue("/Count 3" in pdf)
    }
}
