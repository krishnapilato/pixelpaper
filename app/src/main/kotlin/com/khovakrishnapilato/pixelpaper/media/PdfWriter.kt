package com.khovakrishnapilato.pixelpaper.media

import java.io.Closeable
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * Writes a PDF one page at a time, straight to [output]. A photograph's bytes go into the file as they are, a
 * little at a time: a hundred pages never sit in memory at once, and nothing is compressed again.
 */
class PdfWriter(private val output: OutputStream, private val title: String) : Closeable {
    private var position = 0L
    private val offsets = ArrayList<Long>()
    private val pages = ArrayList<Int>()

    init {
        write("%PDF-1.7\n")
        write(byteArrayOf('%'.code.toByte(), -30, -29, -49, -45, '\n'.code.toByte()))
        // 1 is the catalogue and 2 the page tree: both are written last, when the pages are known.
        repeat(RESERVED) { offsets.add(0L) }
    }

    /** [rotation] is clockwise, in quarter turns: the reader turns the page, the pixels stay as shot. */
    fun addJpeg(file: File, info: JpegInfo, rotation: Int) {
        val image = begin()
        write(
            "<< /Type /XObject /Subtype /Image /Width ${info.width} /Height ${info.height} " +
                "/ColorSpace ${info.colorSpace} /BitsPerComponent 8 /Filter /DCTDecode " +
                "/Length ${file.length()} >>\nstream\n",
        )
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                position += read
            }
        }
        write("\nendstream\nendobj\n")

        // The long side is that of an A4 sheet, so prints come out at a sensible size.
        val scale = A4_LONG_SIDE / maxOf(info.width, info.height)
        val width = (info.width * scale).roundToInt()
        val height = (info.height * scale).roundToInt()
        val drawing = "q $width 0 0 $height 0 0 cm /Im0 Do Q"
        val content = begin()
        write("<< /Length ${drawing.length} >>\nstream\n$drawing\nendstream\nendobj\n")

        val page = begin()
        write(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $width $height] /Rotate ${rotation.mod(FULL_TURN)} " +
                "/Resources << /XObject << /Im0 $image 0 R >> >> /Contents $content 0 R >>\nendobj\n",
        )
        pages.add(page)
    }

    override fun close() {
        val info = begin()
        write("<< /Title ${hexText(title)} /Producer ${hexText(PRODUCER)} >>\nendobj\n")
        reopen(CATALOG)
        write("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        reopen(PAGE_TREE)
        write("<< /Type /Pages /Count ${pages.size} /Kids [${pages.joinToString(" ") { "$it 0 R" }}] >>\nendobj\n")
        val table = position
        write("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { write("${it.toString().padStart(OFFSET_DIGITS, '0')} 00000 n \n") }
        write("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R /Info $info 0 R >>\nstartxref\n$table\n%%EOF\n")
        output.flush()
    }

    private fun begin(): Int {
        offsets.add(position)
        write("${offsets.size} 0 obj\n")
        return offsets.size
    }

    private fun reopen(number: Int) {
        offsets[number - 1] = position
        write("$number 0 obj\n")
    }

    private fun write(text: String) = write(text.toByteArray(Charsets.ISO_8859_1))

    private fun write(bytes: ByteArray) {
        output.write(bytes)
        position += bytes.size
    }

    /** UTF-16 with its byte order mark, so that any title survives. */
    private fun hexText(text: String): String =
        text.toByteArray(Charsets.UTF_16).joinToString("", "<", ">") { "%02X".format(it) }

    private companion object {
        const val RESERVED = 2
        const val CATALOG = 1
        const val PAGE_TREE = 2
        const val BUFFER_BYTES = 64 * 1024
        const val A4_LONG_SIDE = 842.0
        const val FULL_TURN = 360
        const val OFFSET_DIGITS = 10
        const val PRODUCER = "PixelPaper"
    }
}
