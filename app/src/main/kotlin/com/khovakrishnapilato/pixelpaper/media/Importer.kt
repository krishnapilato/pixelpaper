package com.khovakrishnapilato.pixelpaper.media

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.khovakrishnapilato.pixelpaper.data.Library
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.data.files.FileStore
import com.khovakrishnapilato.pixelpaper.data.files.NotEnoughSpaceException
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

data class ImportResult(val imported: Int, val failed: Int)

/** Copies in what the user chose in the system picker, one file at a time. */
class Importer(
    private val resolver: ContentResolver,
    private val library: Library,
    private val files: FileStore,
    private val io: CoroutineDispatcher,
) {
    suspend fun import(uris: List<Uri>, report: (done: Int, total: Int) -> Unit): ImportResult {
        val chosen = uris.take(Limits.MAX_IMPORT_ITEMS)
        var imported = 0
        // Reversed, so that the first one picked ends up first on a table that shows the newest first.
        for ((index, uri) in chosen.asReversed().withIndex()) {
            report(index + 1, chosen.size)
            try {
                val (file, title) = receive(uri)
                library.add(file, title)
                imported++
            } catch (failure: NotEnoughSpaceException) {
                throw failure
            } catch (_: IOException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        return ImportResult(imported, uris.size - imported)
    }

    private suspend fun receive(uri: Uri): Pair<File, String> = withContext(io) {
        val pdf = resolver.getType(uri) == FileFormat.PDF.mimeType
        val limit = if (pdf) Limits.MAX_PDF_BYTES else Limits.MAX_IMAGE_BYTES
        val input = resolver.openInputStream(uri) ?: throw IOException("No content")
        val file = input.use { files.receive(it, RECEIVED, limit) }
        val format = FileFormat.of(file)
        val named = if (format == null) file else rename(file, format)
        named to if (format == FileFormat.PDF) displayName(uri) else ""
    }

    private fun rename(file: File, format: FileFormat): File {
        val target = File(file.parentFile, "${file.nameWithoutExtension}.${format.extension}")
        return if (file.renameTo(target)) target else file
    }

    private fun displayName(uri: Uri): String =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }.orEmpty().removeSuffix(".pdf").removeSuffix(".PDF")

    private companion object {
        const val RECEIVED = "bin"
    }
}
