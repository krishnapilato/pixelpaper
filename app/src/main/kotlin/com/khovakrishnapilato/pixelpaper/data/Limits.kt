package com.khovakrishnapilato.pixelpaper.data

private const val KIB = 1024L
private const val MIB = 1024L * KIB

/** Every budget of the app in one place: nothing it does grows without a ceiling. */
object Limits {
    /** Rows a page of the grid loads, and rows it keeps before dropping the far ones. */
    const val PAGE_SIZE = 60
    const val MAX_LOADED = 300

    const val MAX_IMAGE_BYTES = 128 * MIB
    const val MAX_PDF_BYTES = 512 * MIB
    const val MAX_PIXELS = 260_000_000L
    const val MAX_IMPORT_ITEMS = 100
    const val MAX_PAGES = 500

    /** Never fill the phone: an import or a PDF stops while this much is still free. */
    const val RESERVED_FREE_BYTES = 128 * MIB

    /** What a single shot may need while it is being written. */
    const val SHOT_BYTES = 32 * MIB

    /** Regenerable previews on disk, least recently used out first. */
    const val THUMBNAIL_CACHE_BYTES = 96 * MIB
    const val THUMBNAIL_PIXELS = 384

    /** Decoded bitmaps in memory, as a share of the heap the system grants. */
    const val MEMORY_CACHE_SHARE = 0.20

    /** Long side of the photograph an edit is made on; the edit itself has no size. */
    const val EDITOR_PIXELS = 2048

    /** Long side of a PDF page opened as a picture: an A4 sheet at 300 dpi. */
    const val PDF_PAGE_PIXELS = 3508

    /** Long side of a decoded photograph at rest, and when zoomed in. */
    const val VIEWER_PIXELS = 2048
    const val ZOOM_PIXELS = 4096

    /** Long side of a page that has to be recompressed: full size up to fifty megapixels. */
    const val EXPORT_PIXELS = 8192
    const val EXPORT_QUALITY = 98

    const val TRASH_DAYS = 30L
    const val TITLE_LENGTH = 80

    /** Making a PDF always shows the loading indicator for this long, so it never flickers past. */
    const val LOADING_MILLIS = 4_000L
}
