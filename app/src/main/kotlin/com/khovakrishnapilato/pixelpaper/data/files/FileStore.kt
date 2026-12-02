package com.khovakrishnapilato.pixelpaper.data.files

import com.khovakrishnapilato.pixelpaper.data.Limits
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The phone is too full to write without leaving it unusable. */
class NotEnoughSpaceException : IOException("Not enough free space")

/** The file is larger than the app accepts. */
class TooLargeException : IOException("File too large")

/**
 * Every path in the app is built here and every file is removed here.
 *
 *     files/originals/   photographs and PDFs, never written over
 *     cache/thumbnails/  previews, regenerable
 *     cache/outgoing/    what is being shared, removed at the next start
 *     cache/incoming/    what is being received, removed at the next start
 *
 * Nothing outside [ownedRoots] is ever deleted, whatever a database row says.
 */
class FileStore(
    filesDir: File,
    cacheDir: File,
    legacyDir: File,
    private val io: CoroutineDispatcher,
    private val freeSpace: () -> Long,
) {
    val originals = File(filesDir, "originals")
    val marks = File(filesDir, "marks")
    val drafts = File(filesDir, "drafts")
    val thumbnails = File(cacheDir, "thumbnails")
    val outgoing = File(cacheDir, "outgoing")
    val incoming = File(cacheDir, "incoming")
    private val ownedRoots = listOf(filesDir, cacheDir, legacyDir).map { it.canonicalFile }

    fun owns(file: File): Boolean {
        val target = file.canonicalFile
        return ownedRoots.any { target != it && target.startsWith(it) }
    }

    suspend fun free(): Long = withContext(io) { freeSpace() }

    /** Throws before anything is written when [bytes] would eat into the reserve. */
    fun requireSpace(bytes: Long) {
        if (freeSpace() - bytes < Limits.RESERVED_FREE_BYTES) throw NotEnoughSpaceException()
    }

    /** Where the camera writes, once there is room for a shot. */
    suspend fun newShot(): File = withContext(io) {
        requireSpace(Limits.SHOT_BYTES)
        newIncoming(FileFormat.JPEG.extension)
    }

    fun newIncoming(extension: String): File = File(ensure(incoming), "${UUID.randomUUID()}.$extension")

    fun newOutgoing(name: String, extension: String): File {
        val folder = ensure(File(outgoing, UUID.randomUUID().toString()))
        return File(folder, "${safeName(name)}.$extension")
    }

    /** Streams [input] to a new file in the cache, giving up past [maxBytes] or when the phone fills. */
    suspend fun receive(input: InputStream, extension: String, maxBytes: Long): File = withContext(io) {
        val target = newIncoming(extension)
        try {
            target.outputStream().use { copy(input, it, maxBytes) }
            target
        } catch (failure: IOException) {
            target.delete()
            throw failure
        }
    }

    /** Moves a complete file into the originals; the name is opaque and can not clash. */
    suspend fun adopt(file: File): File = withContext(io) {
        val target = File(ensure(originals), "${UUID.randomUUID()}.${file.extension.lowercase()}")
        if (!file.renameTo(target)) {
            file.copyTo(target)
            file.delete()
        }
        target
    }

    suspend fun delete(paths: Collection<String>) = withContext(io) {
        paths.forEach { path ->
            val file = File(path)
            if (owns(file)) file.delete()
        }
    }

    suspend fun size(directory: File): Long = withContext(io) { sizeOf(directory) }

    suspend fun clearThumbnails() = withContext(io) { thumbnails.deleteRecursively() }

    /** What an earlier run left half way. */
    suspend fun clearTransient() = withContext(io) {
        outgoing.deleteRecursively()
        incoming.deleteRecursively()
    }

    /** Trims the previews to their budget, least recently used first. */
    suspend fun pruneThumbnails(budget: Long = Limits.THUMBNAIL_CACHE_BYTES) = withContext(io) {
        val files = thumbnails.listFiles().orEmpty().map { Triple(it, it.length(), it.lastModified()) }
        var total = files.sumOf { it.second }
        if (total <= budget) return@withContext
        for ((file, length) in files.sortedBy { it.third }) {
            if (total <= budget) break
            if (file.delete()) total -= length
        }
    }

    /** Removes originals no row points to: what a crash between a file and its row can leave behind. */
    suspend fun deleteOrphans(known: Set<String>, olderThan: Long) = withContext(io) {
        originals.listFiles().orEmpty()
            .filter { it.path !in known && it.lastModified() < olderThan }
            .forEach { it.delete() }
    }

    private suspend fun copy(input: InputStream, output: OutputStream, maxBytes: Long) {
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) throw TooLargeException()
            if (total % SPACE_CHECK_BYTES < read) requireSpace(SPACE_CHECK_BYTES)
            output.write(buffer, 0, read)
        }
    }

    private fun ensure(directory: File): File = directory.apply {
        if (!isDirectory && !mkdirs() && !isDirectory) throw IOException("Cannot create $name")
    }

    private fun sizeOf(directory: File): Long = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val SPACE_CHECK_BYTES = 4L * 1024 * 1024
        private const val MAX_NAME = 80
        private val UNSAFE = Regex("""[\\/:*?"<>|\p{Cntrl}]+""")

        /** A name every file system accepts, never empty and never hidden. */
        fun safeName(name: String): String =
            name.replace(UNSAFE, " ").trim().trimStart('.').take(MAX_NAME).trim().ifEmpty { "PixelPaper" }
    }
}
