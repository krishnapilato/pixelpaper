package com.khovakrishnapilato.pixelpaper.ui.tutorial

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.khovakrishnapilato.pixelpaper.R

/** Each drawing settles once when its page is reached, then costs nothing: no animation runs forever. */
@Composable
private fun settle(active: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (active) 1f else 0f,
    animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
    label = "settle",
)

@Composable
private fun Stage(shape: androidx.compose.ui.graphics.Shape, draw: DrawScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer, shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) { draw() }
    }
}

private fun DrawScope.sheet(center: Offset, width: Float, angle: Float, paper: Color, ink: Color) {
    val page = Size(width, width * RATIO)
    val corner = Offset(center.x - page.width / 2, center.y - page.height / 2)
    rotate(angle, center) {
        drawRoundRect(paper, corner, page, CornerRadius(width * CORNER))
        repeat(LINES) { line ->
            val y = corner.y + page.height * (FIRST_LINE + line * LINE_GAP)
            val end = if (line == LINES - 1) SHORT_LINE else LONG_LINE
            drawLine(
                color = ink,
                start = Offset(corner.x + page.width * MARGIN, y),
                end = Offset(corner.x + page.width * end, y),
                strokeWidth = width * INK_WIDTH,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
internal fun TableArt(active: Boolean) {
    val progress = settle(active)
    val scheme = MaterialTheme.colorScheme
    Stage(MaterialShapes.Cookie12Sided.toShape()) {
        val spread = progress.value
        sheet(at(0.32f, 0.42f), size.width * 0.26f, -16f * spread, scheme.onPrimaryContainer, scheme.primaryContainer)
        sheet(at(0.68f, 0.38f), size.width * 0.26f, 12f * spread, scheme.tertiary, scheme.tertiaryContainer)
        sheet(at(0.5f, 0.6f), size.width * 0.3f, -3f * spread, scheme.primary, scheme.onPrimary)
    }
}

@Composable
internal fun CameraArt(active: Boolean) {
    val progress = settle(active)
    val scheme = MaterialTheme.colorScheme
    Stage(MaterialShapes.Sunny.toShape()) {
        sheet(at(0.5f, 0.5f), size.width * 0.32f, 8f * (1f - progress.value), scheme.onPrimaryContainer, scheme.primary)
        val reach = size.width * (0.36f - 0.08f * progress.value)
        val arm = size.width * 0.08f
        val stroke = size.width * 0.016f
        for (x in listOf(-1f, 1f)) {
            for (y in listOf(-1f, 1f)) {
                val corner = Offset(center.x + x * reach, center.y + y * reach)
                drawLine(scheme.primary, corner, corner - Offset(x * arm, 0f), stroke, StrokeCap.Round)
                drawLine(scheme.primary, corner, corner - Offset(0f, y * arm), stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun GatherArt(active: Boolean) {
    val progress = settle(active)
    val scheme = MaterialTheme.colorScheme
    Stage(MaterialShapes.Clover8Leaf.toShape()) {
        val apart = 1f - progress.value
        val width = size.width * 0.34f
        sheet(at(0.5f - 0.24f * apart, 0.5f), width, -18f * apart - 5f, scheme.outline, scheme.surfaceVariant)
        sheet(at(0.5f + 0.24f * apart, 0.5f), width, 18f * apart + 4f, scheme.secondary, scheme.onSecondary)
        sheet(at(0.5f, 0.5f), width, 0f, scheme.onPrimaryContainer, scheme.primary)
        val band = Size(width * 1.12f, size.width * 0.1f)
        drawRoundRect(
            color = scheme.primary,
            topLeft = Offset(center.x - band.width / 2, center.y - band.height / 2),
            size = band,
            cornerRadius = CornerRadius(band.height / 4),
            alpha = progress.value.coerceIn(0f, 1f),
        )
    }
}

@Composable
internal fun RecipeArt(active: Boolean) {
    val progress = settle(active)
    val scheme = MaterialTheme.colorScheme
    Stage(MaterialShapes.Cookie6Sided.toShape()) {
        sheet(at(0.4f, 0.5f), size.width * 0.3f, -8f, scheme.outline, scheme.surfaceVariant)
        sheet(at(0.58f, 0.46f), size.width * 0.32f, 6f, scheme.onPrimaryContainer, scheme.primary)
        val y = size.height * 0.76f
        val from = size.width * 0.28f
        val to = size.width * 0.72f
        val knob = from + (to - from) * (0.2f + 0.5f * progress.value)
        val stroke = size.width * 0.03f
        drawLine(scheme.outline, Offset(from, y), Offset(to, y), stroke, StrokeCap.Round)
        drawLine(scheme.primary, Offset(from, y), Offset(knob, y), stroke, StrokeCap.Round)
        drawCircle(scheme.primary, size.width * 0.04f, Offset(knob, y))
    }
}

@Composable
internal fun PrivateArt(active: Boolean) {
    val progress = settle(active)
    val scheme = MaterialTheme.colorScheme
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Stage(MaterialShapes.SoftBurst.toShape()) {
            drawCircle(scheme.primary, size.width * 0.24f * progress.value)
            drawCircle(
                color = scheme.primary,
                radius = size.width * 0.3f,
                style = Stroke(size.width * 0.012f),
                alpha = progress.value.coerceIn(0f, 1f),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_lock),
            contentDescription = null,
            tint = scheme.onPrimary,
            modifier = Modifier.size(72.dp),
        )
    }
}

private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)

private const val RATIO = 1.36f
private const val CORNER = 0.08f
private const val LINES = 5
private const val FIRST_LINE = 0.2f
private const val LINE_GAP = 0.14f
private const val MARGIN = 0.16f
private const val LONG_LINE = 0.84f
private const val SHORT_LINE = 0.56f
private const val INK_WIDTH = 0.045f
