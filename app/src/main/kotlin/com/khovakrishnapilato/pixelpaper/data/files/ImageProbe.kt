package com.khovakrishnapilato.pixelpaper.data.files

import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

/** Which kind of file it is, read from its first bytes and never from its name. */
enum class FileFormat(val extension: String, val mimeType: String) {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp"),
    HEIF("heic", "image/heic"),
    PDF("pdf", "application/pdf"),
    ;

    companion object {
        private const val HEADER_BYTES = 12
        private const val BRAND_OFFSET = 4
        private const val BRAND_NAME_OFFSET = 8
        private val HEIF_BRANDS = setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "mif1", "msf1", "avif")

        fun of(file: File): FileFormat? {
            val header = ByteArray(HEADER_BYTES)
            val read = file.inputStream().use { it.readNBytes(header, 0, HEADER_BYTES) }
            return if (read < HEADER_BYTES) null else of(header)
        }

        fun of(header: ByteArray): FileFormat? {
            val text = String(header, Charsets.ISO_8859_1)
            return when {
                text.startsWith("ÿØÿ") -> JPEG
                text.startsWith("\u0089PNG\r\n") -> PNG
                text.startsWith("RIFF") && text.startsWith("WEBP", BRAND_NAME_OFFSET) -> WEBP
                text.startsWith("%PDF-") -> PDF
                text.startsWith("ftyp", BRAND_OFFSET) && text.drop(BRAND_NAME_OFFSET) in HEIF_BRANDS -> HEIF
                else -> null
            }
        }
    }
}

data class ImageSize(val width: Int, val height: Int)

/** Reads the size of an image without decoding it, as it will be shown: EXIF orientation applied. */
fun interface ImageProbe {
    @Throws(IOException::class)
    fun sizeOf(file: File): ImageSize?
}

object AndroidImageProbe : ImageProbe {
    override fun sizeOf(file: File): ImageSize? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        val sideways = ExifInterface(file).rotationDegrees % HALF_TURN != 0
        return if (sideways) {
            ImageSize(options.outHeight, options.outWidth)
        } else {
            ImageSize(options.outWidth, options.outHeight)
        }
    }

    private const val HALF_TURN = 180
}
