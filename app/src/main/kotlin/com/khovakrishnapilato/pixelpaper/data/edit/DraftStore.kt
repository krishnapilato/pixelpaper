package com.khovakrishnapilato.pixelpaper.data.edit

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Edits that were not saved yet, one file per photograph or page. Written every time a finger lifts, so neither a call
 * nor Android closing the app in the background loses them; removed when the edit is saved or discarded.
 */
class DraftStore(private val directory: File) {
    @Throws(IOException::class)
    fun write(key: String, edit: Edit) {
        directory.mkdirs()
        val part = File(directory, "${UUID.randomUUID()}.part")
        try {
            DataOutputStream(part.outputStream().buffered()).use { output ->
                output.writeByte(VERSION)
                output.writeUTF(edit.recipe.encode())
                MarkCodec.write(edit.marks, output)
            }
            // Renamed over the last one: a draft is always whole.
            if (!part.renameTo(fileOf(key))) throw IOException("Cannot keep the draft")
        } finally {
            part.delete()
        }
    }

    /** Null when there is none, or when it can not be read: a broken draft must not stop the editor from opening. */
    fun read(key: String): Edit? {
        val file = fileOf(key)
        if (!file.isFile) return null
        return try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                if (input.readUnsignedByte() != VERSION) return null
                Edit(Recipe.decode(input.readUTF()), MarkCodec.read(input))
            }
        } catch (_: IOException) {
            null
        }
    }

    fun delete(key: String) {
        fileOf(key).delete()
    }

    /** Drafts nobody came back to. */
    fun deleteOlderThan(time: Long) {
        directory.listFiles().orEmpty().filter { it.lastModified() < time }.forEach { it.delete() }
    }

    private fun fileOf(key: String): File {
        require(KEY.matches(key)) { "Not a draft key: $key" }
        return File(directory, key)
    }

    companion object {
        private const val VERSION = 1
        private val KEY = Regex("(photo|page)-[0-9]+")

        fun photo(id: Long) = "photo-$id"

        fun page(id: Long) = "page-$id"
    }
}
