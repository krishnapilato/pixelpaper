package com.khovakrishnapilato.pixelpaper.stress

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import androidx.core.graphics.createBitmap
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.edit.Adjustment
import com.khovakrishnapilato.pixelpaper.data.edit.Crop
import com.khovakrishnapilato.pixelpaper.data.edit.Look
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.media.Thumbnail
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the test does, in order. */
enum class Phase { PREPARE, IMPORT, PREVIEW, EDIT, GATHER, WRITE, DONE }

/** How many pages of one kind, and how long they took altogether. */
data class PageTimes(val pages: Int = 0, val millis: Long = 0) {
    val eachMillis: Long get() = if (pages == 0) 0 else millis / pages
}

data class Reading(val atMillis: Long, val pssMb: Int)

/** Everything the screen shows; one value, replaced as the test goes. */
data class StressState(
    val running: Boolean = false,
    val phase: Phase? = null,
    val done: Int = 0,
    val total: Int = 0,
    val startedAt: Long = 0,
    val elapsedMillis: Long = 0,
    val memory: List<Reading> = emptyList(),
    val limitMb: Int = 0,
    val peakPssMb: Int = 0,
    val peakJavaMb: Int = 0,
    val javaLimitMb: Int = 0,
    val phaseMillis: Map<Phase, Long> = emptyMap(),
    val pdfBytes: Long = 0,
    /** Time spent on the pages copied byte for byte, and on those drawn again. */
    val copied: PageTimes = PageTimes(),
    val redrawn: PageTimes = PageTimes(),
    val photoBytes: Long = 0,
    val error: String? = null,
    val leftover: Boolean = false,
) {
    val finished: Boolean get() = phase == Phase.DONE
}

/**
 * What a scholar does after an afternoon in a reading room, in two minutes: 20 photographs of 50 megapixels come in,
 * get their previews, a few are edited, all of them become a document, and the PDF is written. The same code as the
 * app: the importer, the library, the previews and the exporter. Only the photographs are made up: drawn on the
 * phone from the sample sheets, with grain, so that they weigh what a camera's do.
 *
 * The app works on one page at a time, so the peak of memory depends on the size of a photograph, not on how many
 * there are: twenty large ones find it as well as three hundred would.
 */
class StressTest(private val container: AppContainer, private val assets: AssetManager) {
    private val state = MutableStateFlow(StressState(leftover = folder.isDirectory))
    val progress: StateFlow<StressState> = state.asStateFlow()
    private var job: Job? = null
    private val made = mutableListOf<Long>()

    private val folder get() = File(container.files.incoming.parentFile, "stress")

    fun start() {
        if (job?.isCompleted == false) return
        job = container.scope.launch { run() }
    }

    fun cancel() {
        job?.cancel()
    }

    /** What a stopped test left behind goes: photographs, document and files. */
    fun clean() {
        if (job?.isCompleted == false) return
        container.scope.launch {
            removeAll()
            state.update { StressState() }
        }
    }

    private suspend fun removeAll() {
        container.library.purge(made.toList())
        made.clear()
        withContext(Dispatchers.IO) { folder.deleteRecursively() }
    }

    private suspend fun run() {
        val memory = container.memory
        state.value = StressState(
            running = true,
            startedAt = SystemClock.elapsedRealtime(),
            limitMb = (memory.totalMem / MIB).toInt(),
            javaLimitMb = (Runtime.getRuntime().maxMemory() / MIB).toInt(),
        )
        val sampler = container.scope.launch(Dispatchers.Default) { sample() }
        try {
            container.files.requireSpace(PHOTOS * EXPECTED_PHOTO_BYTES)
            val sources = phase(Phase.PREPARE, PHOTOS) { report -> prepare(report) }
            val ids = phase(Phase.IMPORT, PHOTOS) { report -> import(sources, report) }
            phase(Phase.PREVIEW, ids.size) { report -> previews(ids, report) }
            phase(Phase.EDIT, EDITED) { report -> edit(ids, report) }
            val document = phase(Phase.GATHER, 1) { gather(ids) }
            phase(Phase.WRITE, ids.size) { report -> write(document, report) }
            // The result stays on screen; what made it does not.
            removeAll()
            state.update { it.copy(phase = Phase.DONE, running = false) }
        } catch (failure: CancellationException) {
            state.update { it.copy(running = false, error = "Stopped during ${it.phase?.name?.lowercase()}") }
            throw failure
        } catch (failure: IOException) {
            state.update { it.copy(running = false, error = "${it.phase?.name?.lowercase()}: ${failure.message}") }
        } catch (failure: OutOfMemoryError) {
            state.update { it.copy(running = false, error = "Out of memory during ${it.phase?.name?.lowercase()}") }
        } finally {
            sampler.cancel()
            state.update {
                it.copy(elapsedMillis = SystemClock.elapsedRealtime() - it.startedAt, leftover = folder.isDirectory)
            }
        }
    }

    private suspend fun <T> phase(phase: Phase, total: Int, block: suspend (report: (Int) -> Unit) -> T): T {
        val began = SystemClock.elapsedRealtime()
        state.update { it.copy(phase = phase, done = 0, total = total) }
        val result = block { done -> state.update { it.copy(done = done) } }
        state.update { it.copy(phaseMillis = it.phaseMillis + (phase to SystemClock.elapsedRealtime() - began)) }
        return result
    }

    /** The whole process, as Android counts it, every half second. The photographs are made before it counts. */
    private suspend fun sample() {
        val info = Debug.MemoryInfo()
        val runtime = Runtime.getRuntime()
        while (true) {
            Debug.getMemoryInfo(info)
            val pss = info.totalPss / KIB
            val java = ((runtime.totalMemory() - runtime.freeMemory()) / MIB).toInt()
            state.update { now ->
                val counts = now.phase != null && now.phase != Phase.PREPARE
                now.copy(
                    elapsedMillis = SystemClock.elapsedRealtime() - now.startedAt,
                    memory = (now.memory + Reading(SystemClock.elapsedRealtime() - now.startedAt, pss))
                        .takeLast(MAX_READINGS),
                    peakPssMb = if (counts) maxOf(now.peakPssMb, pss) else now.peakPssMb,
                    peakJavaMb = if (counts) maxOf(now.peakJavaMb, java) else now.peakJavaMb,
                )
            }
            delay(SAMPLE_MILLIS)
        }
    }

    /** A few different photographs, copied to make twenty: drawing one costs as much memory as importing it. */
    private suspend fun prepare(report: (Int) -> Unit): List<File> = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val drawn = List(DISTINCT) { index -> draw(index) }
        List(PHOTOS) { index ->
            val copy = File(folder, "shot-%02d.jpg".format(index))
            drawn[index % DISTINCT].copyTo(copy, overwrite = true)
            report(index + 1)
            copy
        }.also { drawn.forEach(File::delete) }
    }

    private fun draw(index: Int): File {
        val target = File(folder, "source-$index.jpg")
        val sheet = assets.open("%02d.jpg".format(index + 1)).use(BitmapFactory::decodeStream)
            ?: throw IOException("No sample sheet")
        val photo = createBitmap(WIDTH, HEIGHT)
        try {
            val canvas = Canvas(photo)
            canvas.drawBitmap(sheet, null, Rect(0, 0, WIDTH, HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), grain(index))
            target.outputStream().buffered().use { photo.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        } finally {
            photo.recycle()
            sheet.recycle()
        }
        return target
    }

    /** The noise of a sensor: without it a drawn page compresses ten times better than a photograph. */
    private fun grain(seed: Int): Paint {
        val random = Random(seed)
        val noise = createBitmap(GRAIN, GRAIN)
        noise.setPixels(
            IntArray(GRAIN * GRAIN) {
                (random.nextInt(GRAIN_ALPHA) shl ALPHA_SHIFT) or random.nextInt(GREY) * GREY_STEP
            },
            0,
            GRAIN,
            0,
            0,
            GRAIN,
            GRAIN,
        )
        return Paint().apply { shader = BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    }

    private suspend fun import(files: List<File>, report: (Int) -> Unit): List<Long> {
        val before = container.library.newestIds(PHOTOS)
        var done = 0
        for (chunk in files.chunked(Limits.MAX_IMPORT_ITEMS)) {
            val before = done
            container.importer.import(chunk.map(Uri::fromFile)) { step, _ -> report(before + step) }
            done += chunk.size
        }
        val ids = container.library.newestIds(PHOTOS).filter { it !in before }
        made += ids
        state.update { now -> now.copy(photoBytes = files.sumOf { it.length() }) }
        withContext(Dispatchers.IO) { files.forEach(File::delete) }
        if (ids.size != PHOTOS) throw IOException("${PHOTOS - ids.size} photographs did not come in")
        return ids
    }

    private suspend fun previews(ids: List<Long>, report: (Int) -> Unit) {
        ids.forEachIndexed { index, id ->
            val item = container.library.find(id) ?: return@forEachIndexed
            item.path?.let { container.preview(Thumbnail(it, item.recipe)) }
            report(index + 1)
        }
    }

    /** Some pages as a scholar leaves them: cropped, lighter, cleaned. Those are drawn again in the PDF. */
    private suspend fun edit(ids: List<Long>, report: (Int) -> Unit) {
        ids.take(EDITED).forEachIndexed { index, id ->
            val recipe = Recipe(crop = Crop(0.04f, 0.03f, 0.96f, 0.97f), look = Look.CLEAN)
                .with(Adjustment.LIGHT, LIGHTER)
                .with(Adjustment.CONTRAST, LIGHTER)
            container.library.setItemRecipe(id, recipe)
            container.library.find(id)?.path?.let { container.preview(Thumbnail(it, recipe)) }
            report(index + 1)
        }
    }

    private suspend fun gather(ids: List<Long>): Long {
        val id = container.library.gather(ids, "Stress test") ?: throw IOException("Nothing to gather")
        made += id
        return id
    }

    private suspend fun write(document: Long, report: (Int) -> Unit) {
        val item = container.library.find(document) ?: throw IOException("The document is gone")
        // The exporter says when it begins each page: the time between two is what that page cost.
        val redrawn = container.library.pagesOf(document).map { !it.recipe.onlyTurns }
        val starts = LongArray(redrawn.size + 1)
        val pdf = container.exporter.export(item, "Stress test") { done, _ ->
            if (done in 1..redrawn.size) starts[done - 1] = SystemClock.elapsedRealtime()
            report(done)
        }
        starts[redrawn.size] = SystemClock.elapsedRealtime()
        fun times(drawn: Boolean) = redrawn.indices.filter { redrawn[it] == drawn }.let { pages ->
            PageTimes(pages.size, pages.sumOf { starts[it + 1] - starts[it] })
        }
        state.update { it.copy(pdfBytes = pdf.length(), copied = times(false), redrawn = times(true)) }
        withContext(Dispatchers.IO) { pdf.parentFile?.deleteRecursively() }
    }

    /** A card to paste anywhere. */
    fun summary(value: StressState): String = buildString {
        appendLine("PixelPaper stress test")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appendLine(
            "$PHOTOS photographs of ${WIDTH * HEIGHT / MEGA} MP, ${value.photoBytes / MIB} MB; PDF of $PHOTOS pages",
        )
        appendLine("Peak memory: ${value.peakPssMb} MB of ${value.limitMb} MB on the phone")
        appendLine("Peak Java heap: ${value.peakJavaMb} MB of ${value.javaLimitMb} MB allowed")
        Phase.entries.forEach { phase ->
            value.phaseMillis[phase]?.let { appendLine("${phase.name.lowercase()}: ${it / MILLIS} s") }
        }
        appendLine("PDF: ${value.pdfBytes / MIB} MB")
        with(value.copied) { appendLine("Pages copied as they are: $pages, ${millis / MILLIS} s, $eachMillis ms each") }
        with(value.redrawn) { appendLine("Pages drawn again: $pages, ${millis / MILLIS} s, $eachMillis ms each") }
        appendLine("Total: ${value.elapsedMillis / MILLIS} s")
        append(value.error?.let { "Stopped: $it" } ?: "No errors")
    }

    companion object {
        const val PHOTOS = 20
        private const val EDITED = 4
        private const val DISTINCT = 4
        private const val WIDTH = 6_144
        private const val HEIGHT = 8_160
        private const val QUALITY = 95
        private const val EXPECTED_PHOTO_BYTES = 24L * 1024 * 1024
        private const val GRAIN = 256
        private const val GRAIN_ALPHA = 48
        private const val ALPHA_SHIFT = 24
        private const val GREY = 256
        private const val GREY_STEP = 0x010101
        private const val LIGHTER = 12
        private const val SAMPLE_MILLIS = 500L
        private const val MAX_READINGS = 600
        private const val KIB = 1024
        private const val MIB = 1024L * 1024
        private const val MEGA = 1_000_000
        private const val MILLIS = 1000
    }
}
