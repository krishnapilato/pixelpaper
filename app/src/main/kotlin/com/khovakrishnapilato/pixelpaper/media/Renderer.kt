package com.khovakrishnapilato.pixelpaper.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareBufferRenderer
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.hardware.SyncFence
import androidx.core.graphics.createBitmap
import com.khovakrishnapilato.pixelpaper.data.UnreadableException
import com.khovakrishnapilato.pixelpaper.data.edit.Homography
import com.khovakrishnapilato.pixelpaper.data.edit.Mark
import com.khovakrishnapilato.pixelpaper.data.edit.MarkStore
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.edit.Stage
import com.khovakrishnapilato.pixelpaper.data.files.ImageProbe
import com.khovakrishnapilato.pixelpaper.data.files.ImageSize
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Photographs with their recipe, as bitmaps. The GPU does the work a strip at a time, and the size is bounded by the
 * memory that is really there: a page comes out smaller before the phone runs out.
 */
class Renderer(
    private val probe: ImageProbe,
    private val marks: MarkStore,
    private val io: CoroutineDispatcher,
    private val freeMemory: () -> Long,
) {
    private val workers = Semaphore(WORKERS)

    suspend fun render(source: File, recipe: Recipe, longSide: Int): Bitmap = workers.withPermit {
        withContext(io) {
            val full = probe.sizeOf(source) ?: throw UnreadableException()
            val drawn = marks.load(recipe.marks)
            val photo = decode(source, scaleFor(full, recipe, longSide))
            val paper = PaperMap.of(photo)
            try {
                draw(photo, paper, recipe, drawn)
            } finally {
                photo.recycle()
                paper.recycle()
            }
        }
    }

    private fun scaleFor(full: ImageSize, recipe: Recipe, longSide: Int): Double {
        val finished = Stage.finished(recipe, full.width, full.height)
        val wanted = min(1.0, longSide / finished.longSide)
        val bytes = BYTES * wanted * wanted *
            (full.width.toDouble() * full.height + COPIES * finished.width * finished.height)
        return wanted * min(1.0, sqrt(freeMemory() * MEMORY_SHARE / bytes))
    }

    private fun decode(source: File, scale: Double): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
            if (scale < 1.0) {
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).roundToInt()),
                    max(1, (info.size.height * scale).roundToInt()),
                )
            }
        }

    private suspend fun draw(photo: Bitmap, paper: Bitmap, recipe: Recipe, drawn: List<Mark>): Bitmap {
        val stage = Stage.finished(recipe, photo.width, photo.height)
        val width = max(1, stage.width.roundToInt())
        val height = max(1, stage.height.roundToInt())
        val fit = Homography.scale(width / stage.width, height / stage.height) * stage.matrix
        val shader = RecipeShader(photo, paper)
        val painter = MarkPainter()
        val result = createBitmap(width, height)
        result.setHasAlpha(false)
        val target = Canvas(result)
        for (top in 0 until height step STRIP) {
            kotlin.coroutines.coroutineContext.ensureActive()
            val strip = renderStrip(width, min(STRIP, height - top)) { canvas ->
                canvas.translate(0f, -top.toFloat())
                shader.draw(
                    canvas,
                    recipe,
                    fit,
                    RectF(0f, 0f, width.toFloat(), height.toFloat()),
                    max(width, height).toFloat(),
                )
                painter.draw(canvas, drawn, fit, photo.width, photo.height)
            }
            target.drawBitmap(strip, 0f, top.toFloat(), null)
            strip.recycle()
        }
        return result
    }

    private suspend fun renderStrip(width: Int, height: Int, block: (Canvas) -> Unit): Bitmap {
        val node = RenderNode("strip").apply { setPosition(0, 0, width, height) }
        block(node.beginRecording())
        node.endRecording()
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        HardwareBuffer.create(width, height, HardwareBuffer.RGBA_8888, 1, USAGE).use { buffer ->
            HardwareBufferRenderer(buffer).use { renderer ->
                renderer.setContentRoot(node)
                val fence = suspendCancellableCoroutine<SyncFence> { waiting ->
                    renderer.obtainRenderRequest().setColorSpace(srgb).draw(io.asExecutor()) { result ->
                        if (result.status == HardwareBufferRenderer.RenderResult.SUCCESS) {
                            waiting.resume(result.fence)
                        } else {
                            waiting.resumeWithException(IOException("Cannot draw"))
                        }
                    }
                }
                fence.use { it.awaitForever() }
            }
            node.discardDisplayList()
            val wrapped = Bitmap.wrapHardwareBuffer(buffer, srgb) ?: throw IOException("Cannot read back")
            return wrapped.copy(Bitmap.Config.ARGB_8888, false).also { wrapped.recycle() }
        }
    }

    private companion object {
        const val WORKERS = 2
        const val STRIP = 1_024
        const val BYTES = 4.0
        const val COPIES = 1.5
        const val MEMORY_SHARE = 0.4
        const val USAGE = HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE
    }
}
