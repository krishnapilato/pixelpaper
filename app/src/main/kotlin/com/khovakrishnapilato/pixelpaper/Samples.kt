package com.khovakrishnapilato.pixelpaper

import android.content.res.AssetManager
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.edit.Adjustment
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.state.Work
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Lays sample sheets on an empty table. Only the demo build has the pictures, and only it keeps this code. */
internal class Samples(private val container: AppContainer, private val assets: AssetManager) {
    suspend fun lay() {
        if (container.library.count().first() > 0) return
        try {
            layAll()
        } catch (failure: IOException) {
            container.messages.post(Work.describe(failure))
        }
    }

    private suspend fun layAll() {
        val library = container.library
        val photos = NAMES.mapIndexed { index, name -> library.add(copy("%02d.jpg".format(index + 1)), name) }

        val deed = library.gather(photos.slice(0..3), "Deed of sale")
        library.gather(photos.slice(listOf(8, 6, 7)), "Herbal and maps")
        library.setItemRecipe(photos[4], Recipe().with(Adjustment.LIGHT, 20).with(Adjustment.CONTRAST, 18))
        deed?.let { library.find(it) }?.let { item ->
            val written = container.exporter.export(item, "Deed, as sent")
            library.add(shelve(written), "Deed, as sent")
        }
        library.trash(listOf(photos.last()))
    }

    private suspend fun copy(name: String): File = withContext(Dispatchers.IO) {
        assets.open(name).use {
            container.files.receive(it, FileFormat.JPEG.extension, Limits.MAX_IMAGE_BYTES)
        }
    }

    private suspend fun shelve(file: File): File = withContext(Dispatchers.IO) {
        file.copyTo(container.files.newIncoming(FileFormat.PDF.extension))
    }

    private companion object {
        val NAMES = listOf(
            "Opening of the deed",
            "Deed, verso",
            "Two columns",
            "Folded letter",
            "Account book",
            "Chant",
            "Map of the coast",
            "Title page",
            "Herbal",
            "Rubric",
            "Close hand",
            "Letter with seal",
        )
    }
}
