package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.asImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.Options
import coil3.request.crossfade
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.UnreadableException
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.data.files.FileStore
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** A small preview of a photograph with its recipe, or of the first page of a PDF, kept on disk. */
data class Thumbnail(val path: String, val recipe: Recipe = Recipe())

/** A photograph with its recipe, at the size it is needed. */
data class Photo(val path: String, val recipe: Recipe, val longSide: Int) {
    val key: String = "photo:$path:$longSide:${recipe.encode()}"
}

/** A page of a PDF, drawn at the size it is needed. */
data class PdfPage(val path: String, val index: Int, val longSide: Int)

/** Makes previews at most a few at a time and remembers them on disk, within a budget. */
class Thumbnails(private val files: FileStore, private val renderer: Renderer, private val io: CoroutineDispatcher) {
    private val workers = Semaphore(min(MAX_WORKERS, max(1, Runtime.getRuntime().availableProcessors() / 2)))

    suspend fun get(thumbnail: Thumbnail): File = withContext(io) {
        val target = File(files.thumbnails, "${key(thumbnail)}.webp")
        if (target.isFile) {
            touch(target)
        } else {
            workers.withPermit { if (!target.isFile) make(thumbnail, target) }
        }
        target
    }

    private suspend fun make(thumbnail: Thumbnail, target: File) {
        val source = File(thumbnail.path)
        files.thumbnails.mkdirs()
        val bitmap = when (FileFormat.of(source)) {
            null -> throw UnreadableException()

            FileFormat.PDF -> PdfPages.render(source, 0, Limits.THUMBNAIL_PIXELS)

            else -> if (thumbnail.recipe.isIdentity) {
                decode(source)
            } else {
                renderer.render(source, thumbnail.recipe, EDITED_LONG_SIDE)
            }
        }
        // Written aside and renamed, so a half-written preview is never shown.
        val part = File(files.thumbnails, "${UUID.randomUUID()}.part")
        try {
            part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
            if (!part.renameTo(target)) throw IOException("Cannot store preview")
        } finally {
            bitmap.recycle()
            part.delete()
        }
    }

    private fun decode(source: File): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // The short side fills the tile; a very long strip is still bounded.
            val shortSide = min(info.size.width, info.size.height)
            val longSide = max(info.size.width, info.size.height)
            val scale = min(
                Limits.THUMBNAIL_PIXELS.toFloat() / shortSide,
                MAX_LONG_SIDE / longSide,
            )
            if (scale < 1f) {
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
            }
        }

    /** App storage does not record reads, so the modification time is the record of use. */
    private fun touch(file: File) {
        val now = System.currentTimeMillis()
        if (now - file.lastModified() > TOUCH_MILLIS) file.setLastModified(now)
    }

    private fun key(thumbnail: Thumbnail): String =
        UUID.nameUUIDFromBytes("${thumbnail.path}:${thumbnail.recipe.encode()}".toByteArray()).toString()

    private companion object {
        const val MAX_WORKERS = 4
        const val QUALITY = 82
        const val MAX_LONG_SIDE = Limits.THUMBNAIL_PIXELS * 4f
        const val EDITED_LONG_SIDE = Limits.THUMBNAIL_PIXELS * 3 / 2
        const val TOUCH_MILLIS = 3_600_000L
    }
}

private class ThumbnailFetcher(private val data: Thumbnail, private val thumbnails: Thumbnails) : Fetcher {
    override suspend fun fetch(): FetchResult = SourceFetchResult(
        source = ImageSource(thumbnails.get(data).toOkioPath(), FileSystem.SYSTEM),
        mimeType = FileFormat.WEBP.mimeType,
        dataSource = DataSource.DISK,
    )

    class Factory(private val thumbnails: Thumbnails) : Fetcher.Factory<Thumbnail> {
        override fun create(data: Thumbnail, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbnailFetcher(data, thumbnails)
    }
}

private class PdfPageFetcher(private val data: PdfPage, private val io: CoroutineDispatcher) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(io) {
        ImageFetchResult(
            image = PdfPages.render(File(data.path), data.index, data.longSide).asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val io: CoroutineDispatcher) : Fetcher.Factory<PdfPage> {
        override fun create(data: PdfPage, options: Options, imageLoader: ImageLoader): Fetcher =
            PdfPageFetcher(data, io)
    }
}

private class PhotoFetcher(private val data: Photo, private val renderer: Renderer) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val file = File(data.path)
        if (data.recipe.isIdentity) {
            return SourceFetchResult(ImageSource(file.toOkioPath(), FileSystem.SYSTEM), null, DataSource.DISK)
        }
        return ImageFetchResult(
            image = renderer.render(file, data.recipe, data.longSide).asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val renderer: Renderer) : Fetcher.Factory<Photo> {
        override fun create(data: Photo, options: Options, imageLoader: ImageLoader): Fetcher =
            PhotoFetcher(data, renderer)
    }
}

/** One loader for the whole app: no network, no second disk cache, and a ceiling on decoded bitmaps. */
fun pictureLoader(
    context: PlatformContext,
    thumbnails: Thumbnails,
    renderer: Renderer,
    io: CoroutineDispatcher,
): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(Keyer<Thumbnail> { data, _ -> "thumbnail:${data.path}:${data.recipe.encode()}" })
        add(Keyer<PdfPage> { data, _ -> "pdf:${data.path}:${data.index}:${data.longSide}" })
        add(Keyer<Photo> { data, _ -> data.key })
        add(ThumbnailFetcher.Factory(thumbnails))
        add(PhotoFetcher.Factory(renderer))
        add(PdfPageFetcher.Factory(io))
    }
    .memoryCache { MemoryCache.Builder().maxSizePercent(context, Limits.MEMORY_CACHE_SHARE).build() }
    .diskCache(null)
    .crossfade(true)
    .build()
