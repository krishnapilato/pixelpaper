package com.khovakrishnapilato.pixelpaper.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.media.Photo
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * A photograph to look closely at. It is decoded at the size of the screen, and again at a larger one only while
 * it is zoomed in, so a fifty megapixel shot never sits in memory whole.
 */
@Composable
fun ZoomableImage(
    path: String,
    recipe: Recipe,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    val away = remember(path) { Animatable(0f) }
    val zoom = remember(path) { ZoomState() }
    val scope = rememberCoroutineScope()
    val close by remember(zoom) { derivedStateOf { zoom.scale > CLOSE } }
    // What was shown last stays until the next one is ready.
    var shown by remember(path) { mutableStateOf<String?>(null) }
    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { zoom.size = it }
            .pointerInput(zoom) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { point -> scope.launch { zoom.toggle(point) } },
                )
            }
            .pointerInput(zoom) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var leaving = false
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.first()
                        val moved = change.position - down.position
                        // One finger on a photograph at rest: sideways belongs to the pager, up and down closes it.
                        if (!leaving && event.changes.size == 1 && zoom.scale == 1f &&
                            abs(moved.y) > viewConfiguration.touchSlop && abs(moved.y) > abs(moved.x) * 2
                        ) {
                            leaving = true
                        }
                        if (leaving) {
                            scope.launch { away.snapTo(moved.y) }
                            change.consume()
                        } else if (event.changes.size > 1 || zoom.scale > 1f) {
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val change = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (change != 1f || pan != Offset.Zero) {
                                zoom.transform(centroid, pan, change)
                                event.changes.forEach { if (it.pressed) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (leaving) {
                        if (abs(away.value) > size.height * LEAVE) {
                            onDismiss()
                        } else {
                            scope.launch { away.animateTo(0f) }
                        }
                    }
                }
            }
            .graphicsLayer {
                translationY = away.value
                val shrink = 1f - min(abs(away.value) / size.height.coerceAtLeast(1f), 1f) * SHRINK
                scaleX = shrink
                scaleY = shrink
            },
    ) {
        val photo = Photo(path, recipe, if (close) Limits.ZOOM_PIXELS else Limits.VIEWER_PIXELS)
        AsyncImage(
            model = rememberPhotoRequest(photo, shown),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            onSuccess = { shown = photo.key },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.offset.x
                    translationY = zoom.offset.y
                },
        )
    }
}

@Composable
private fun rememberPhotoRequest(photo: Photo, shown: String?): ImageRequest {
    val context = LocalContext.current
    return remember(photo, context) {
        ImageRequest.Builder(context)
            .data(photo)
            .size(photo.longSide)
            .memoryCacheKey(photo.key)
            .placeholderMemoryCacheKey(shown)
            .build()
    }
}

@Stable
class ZoomState {
    var scale by mutableStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    internal var size = IntSize.Zero

    fun transform(centroid: Offset, pan: Offset, zoom: Float) {
        val next = (scale * zoom).coerceIn(1f, MAX)
        val middle = Offset(size.width / 2f, size.height / 2f)
        val factor = next / scale
        offset = bounded((offset - (centroid - middle)) * factor + (centroid - middle) + pan, next)
        scale = next
    }

    suspend fun toggle(point: Offset) {
        val target = if (scale > 1f) 1f else DOUBLE
        val middle = Offset(size.width / 2f, size.height / 2f)
        val end = if (target == 1f) Offset.Zero else bounded((middle - point) * (target - 1f), target)
        val startScale = scale
        val startOffset = offset
        val progress = Animatable(0f, Float.VectorConverter)
        progress.animateTo(1f) {
            scale = startScale + (target - startScale) * value
            offset = startOffset + (end - startOffset) * value
        }
    }

    private fun bounded(offset: Offset, scale: Float): Offset {
        val x = size.width * (scale - 1f) / 2f
        val y = size.height * (scale - 1f) / 2f
        return Offset(offset.x.coerceIn(-x, x), offset.y.coerceIn(-y, y))
    }

    private companion object {
        const val MAX = 8f
        const val DOUBLE = 2.5f
    }
}

private const val CLOSE = 1.6f

/** Past this share of the height the photograph is let go. */
private const val LEAVE = 0.14f
private const val SHRINK = 0.3f
