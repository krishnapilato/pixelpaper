package com.khovakrishnapilato.pixelpaper.data.edit

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Stored by name. */
enum class MarkTool { PEN, HIGHLIGHTER, LINE, ARROW, RECTANGLE, ELLIPSE, TEXT, REDACT }

data class MarkPoint(val x: Float, val y: Float, val pressure: Float = 1f)

/**
 * Something drawn on a photograph. Places are shares of the photograph as shot, so a mark stays on the word it was
 * drawn on whatever happens to the frame afterwards.
 *
 * - strokes keep every point; lines and arrows two; boxes their four corners;
 * - text keeps where it starts and, one letter height to the right, which way it runs.
 */
data class Mark(
    val tool: MarkTool,
    val color: Int,
    /** Thickness as a share of the long side of the photograph. */
    val width: Float,
    val points: List<MarkPoint>,
    val text: String = "",
)

/** Marks in a file of their own: rows stay small, and a grid never reads a drawing it does not show. */
object MarkCodec {
    private const val VERSION = 1
    private const val MAX_MARKS = 2_000
    private const val MAX_POINTS = 20_000

    fun write(marks: List<Mark>, output: OutputStream) = DataOutputStream(output).run {
        writeByte(VERSION)
        writeInt(marks.size)
        marks.forEach { mark ->
            writeUTF(mark.tool.name)
            writeInt(mark.color)
            writeFloat(mark.width)
            writeUTF(mark.text)
            writeInt(mark.points.size)
            mark.points.forEach {
                writeFloat(it.x)
                writeFloat(it.y)
                writeFloat(it.pressure)
            }
        }
        flush()
    }

    @Throws(IOException::class)
    fun read(input: InputStream): List<Mark> = DataInputStream(input).run {
        if (readUnsignedByte() != VERSION) throw IOException("Unknown marks")
        List(count(MAX_MARKS)) {
            val tool = readUTF()
            val color = readInt()
            val width = readFloat()
            val text = readUTF()
            val points = List(count(MAX_POINTS)) { MarkPoint(readFloat(), readFloat(), readFloat()) }
            MarkTool.entries.find { it.name == tool }?.let { Mark(it, color, width, points, text) }
        }.filterNotNull()
    }

    private fun DataInputStream.count(limit: Int): Int {
        val count = readInt()
        if (count !in 0..limit) throw IOException("Damaged marks")
        return count
    }
}

/** Files that are written once and never changed: the name is that of the content. */
class MarkStore(private val directory: File) {
    /** Null when there is nothing to keep. */
    @Throws(IOException::class)
    fun save(marks: List<Mark>): String? {
        if (marks.isEmpty()) return null
        val bytes = java.io.ByteArrayOutputStream().also { MarkCodec.write(marks, it) }.toByteArray()
        val name = UUID.nameUUIDFromBytes(bytes).toString()
        val target = File(directory, name)
        if (!target.isFile) {
            directory.mkdirs()
            val part = File(directory, "${UUID.randomUUID()}.part")
            part.writeBytes(bytes)
            if (!part.renameTo(target)) throw IOException("Cannot store marks")
        }
        return name
    }

    /** A redaction that can not be read must stop the page from leaving, not be skipped. */
    @Throws(IOException::class)
    fun load(name: String?): List<Mark> =
        if (name == null) emptyList() else File(directory, name).inputStream().buffered().use(MarkCodec::read)

    fun deleteUnused(known: Set<String>, olderThan: Long) {
        directory.listFiles().orEmpty()
            .filter { it.name !in known && it.lastModified() < olderThan }
            .forEach { it.delete() }
    }
}
