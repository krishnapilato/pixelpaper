package com.khovakrishnapilato.pixelpaper.media

import java.io.DataInputStream
import java.io.EOFException
import java.io.File

/** What a PDF needs to know about a JPEG to carry its bytes untouched. */
data class JpegInfo(val width: Int, val height: Int, val components: Int) {
    /** Grey and colour pass through. Anything else (CMYK, mostly) is recompressed. */
    val embeddable: Boolean get() = components == GREY || components == COLOUR
    val colorSpace: String get() = if (components == GREY) "/DeviceGray" else "/DeviceRGB"

    companion object {
        private const val GREY = 1
        private const val COLOUR = 3
        private const val MARKER = 0xFF
        private const val START_OF_IMAGE = 0xFFD8
        private const val START_OF_SCAN = 0xDA
        private const val FIRST_FRAME = 0xC0
        private const val LAST_FRAME = 0xCF
        private const val PRECISION = 8

        /** Huffman tables, arithmetic coding: in the range of the frame markers, but not frames. */
        private val NOT_FRAMES = setOf(0xC4, 0xC8, 0xCC)

        /** Frames a PDF reader is required to decode: baseline, extended and progressive. */
        private val SUPPORTED_FRAMES = setOf(0xC0, 0xC1, 0xC2)

        /** Walks the headers only; null when the file is not a JPEG a PDF may embed. */
        fun read(file: File): JpegInfo? = DataInputStream(file.inputStream().buffered()).use { input ->
            try {
                if (input.readUnsignedShort() == START_OF_IMAGE) findFrame(input) else null
            } catch (_: EOFException) {
                null
            }
        }

        private fun findFrame(input: DataInputStream): JpegInfo? {
            while (true) {
                if (input.readUnsignedByte() != MARKER) return null
                var marker = input.readUnsignedByte()
                while (marker == MARKER) marker = input.readUnsignedByte()
                if (marker == START_OF_SCAN) return null
                val length = input.readUnsignedShort() - Short.SIZE_BYTES
                if (marker in FIRST_FRAME..LAST_FRAME && marker !in NOT_FRAMES) {
                    return if (marker in SUPPORTED_FRAMES) readFrame(input) else null
                }
                input.skipNBytes(length.toLong())
            }
        }

        private fun readFrame(input: DataInputStream): JpegInfo? {
            if (input.readUnsignedByte() != PRECISION) return null
            val height = input.readUnsignedShort()
            val width = input.readUnsignedShort()
            val components = input.readUnsignedByte()
            return if (width > 0 && height > 0) JpegInfo(width, height, components) else null
        }
    }
}
