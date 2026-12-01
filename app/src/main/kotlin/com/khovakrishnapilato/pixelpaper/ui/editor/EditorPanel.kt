package com.khovakrishnapilato.pixelpaper.ui.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.edit.Adjustment
import com.khovakrishnapilato.pixelpaper.data.edit.Corners
import com.khovakrishnapilato.pixelpaper.data.edit.Crop
import com.khovakrishnapilato.pixelpaper.data.edit.CropDrag
import com.khovakrishnapilato.pixelpaper.data.edit.Look
import com.khovakrishnapilato.pixelpaper.data.edit.MarkTool
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.edit.Stage
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import kotlin.math.roundToInt

@Composable
internal fun EditorPanel(model: EditorViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Box(Modifier.heightIn(min = 124.dp), contentAlignment = Alignment.Center) {
            when (model.tab) {
                EditorTab.CROP -> CropPanel(model)
                EditorTab.LIGHT -> SliderPanel(model, LIGHT)
                EditorTab.COLOR -> SliderPanel(model, COLOR)
                EditorTab.PAPER -> PaperPanel(model)
                EditorTab.DRAW -> DrawPanel(model)
            }
        }
        Tabs(model)
    }
}

@Composable
private fun Tabs(model: EditorViewModel) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
    ) {
        EditorTab.entries.forEachIndexed { index, tab ->
            ToggleButton(
                checked = model.tab == tab,
                onCheckedChange = { model.tab = tab },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    EditorTab.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(painterResource(tab.icon), stringResource(tab.label))
            }
        }
    }
}

private val EditorTab.icon: Int
    @DrawableRes get() = when (this) {
        EditorTab.CROP -> R.drawable.ic_crop
        EditorTab.LIGHT -> R.drawable.ic_light
        EditorTab.COLOR -> R.drawable.ic_palette
        EditorTab.PAPER -> R.drawable.ic_article
        EditorTab.DRAW -> R.drawable.ic_edit
    }

private val EditorTab.label: Int
    @StringRes get() = when (this) {
        EditorTab.CROP -> R.string.editor_crop
        EditorTab.LIGHT -> R.string.editor_light
        EditorTab.COLOR -> R.string.editor_color
        EditorTab.PAPER -> R.string.editor_paper
        EditorTab.DRAW -> R.string.editor_draw
    }

/** A row that scrolls when it does not fit. */
@Composable
private fun Strip(content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) { content() }
}

@Composable
private fun CropPanel(model: EditorViewModel) {
    Column {
        Strip {
            ActionIcon(R.drawable.ic_rotate, R.string.viewer_rotate, { model.apply(Recipe::turned) })
            ActionIcon(R.drawable.ic_flip, R.string.editor_flip, { model.apply(Recipe::flipped) })
            FilterChip(
                selected = model.perspective,
                onClick = {
                    model.perspective = !model.perspective
                    if (model.perspective && model.recipe.corners == null) {
                        model.apply { it.copy(corners = Corners.INSET, crop = Crop()) }
                    }
                },
                label = { Text(stringResource(R.string.editor_perspective)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_perspective), contentDescription = null) },
            )
            if (model.perspective) {
                FilterChip(
                    selected = false,
                    onClick = {
                        model.perspective = false
                        model.apply { it.copy(corners = null, crop = Crop()) }
                    },
                    label = { Text(stringResource(R.string.editor_perspective_off)) },
                )
            } else {
                RATIOS.forEach { (label, value) -> RatioChip(model, label, value) }
            }
        }
        if (!model.perspective) {
            ValueSlider(
                label = stringResource(R.string.editor_straighten),
                value = model.recipe.straighten,
                limit = Recipe.MAX_STRAIGHTEN,
                text = "%.1f°".format(model.recipe.straighten),
                onChange = { degrees ->
                    val snapped = (degrees * TENTHS).roundToInt() / TENTHS
                    model.preview { it.copy(straighten = snapped) }
                },
                onDone = model::keep,
            )
        }
    }
}

@Composable
private fun RatioChip(model: EditorViewModel, @StringRes label: Int, value: Float?) {
    FilterChip(
        selected = model.ratio == value,
        onClick = {
            model.chooseRatio(value)
            val photo = model.negative?.photo
            if (value != null && photo != null) {
                model.apply { recipe ->
                    val stage = Stage.framed(recipe, photo.width, photo.height)
                    // On a page that stands upright, 4:3 means 3:4.
                    val upright = stage.height > stage.width
                    val wanted = if (upright == value > 1f) 1f / value else value
                    model.chooseRatio(value)
                    recipe.copy(crop = CropDrag.largest((wanted * stage.height / stage.width).toFloat()))
                }
            }
        },
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun SliderPanel(model: EditorViewModel, choices: List<Pair<Adjustment, Int>>) {
    var chosen by rememberSaveable(choices) { mutableStateOf(choices.first().first) }
    val label = choices.first { it.first == chosen }.second
    Column {
        Strip {
            choices.forEach { (adjustment, name) ->
                val value = model.recipe[adjustment]
                FilterChip(
                    selected = adjustment == chosen,
                    onClick = { chosen = adjustment },
                    label = { Text(if (value == 0) stringResource(name) else "${stringResource(name)} $value") },
                )
            }
        }
        ValueSlider(
            label = stringResource(label),
            value = model.recipe[chosen].toFloat(),
            limit = Recipe.LIMIT.toFloat(),
            text = model.recipe[chosen].toString(),
            onChange = { value -> model.preview { it.with(chosen, value.roundToInt()) } },
            onDone = model::keep,
        )
    }
}

@Composable
private fun PaperPanel(model: EditorViewModel) {
    Strip {
        LOOKS.forEach { (look, label) ->
            FilterChip(
                selected = model.recipe.look == look,
                onClick = { model.apply { it.copy(look = look) } },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

@Composable
private fun DrawPanel(model: EditorViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Strip {
            TOOLS.forEach { (tool, label) ->
                FilterChip(
                    selected = model.tool == tool,
                    onClick = { model.tool = tool },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        if (model.tool == MarkTool.REDACT) {
            Text(
                text = stringResource(R.string.editor_redact_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        } else if (model.tool != null) {
            Strip {
                EditorViewModel.MARK_COLORS.forEach { Swatch(it, it == model.color) { model.color = it } }
            }
            ValueSlider(
                label = stringResource(R.string.details_size),
                value = model.thickness,
                limit = MAX_THICKNESS,
                from = MIN_THICKNESS,
                text = (model.thickness * THICKNESS_UNIT).roundToInt().toString(),
                onChange = { model.thickness = it },
            )
        }
    }
}

@Composable
private fun Swatch(color: Int, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(R.string.editor_color_swatch, EditorViewModel.MARK_COLORS.indexOf(color) + 1)
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = name },
    )
}

@Composable
private fun ValueSlider(
    label: String,
    value: Float,
    limit: Float,
    text: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    from: Float = -limit,
    onDone: () -> Unit = {},
) {
    val slider = remember(label) { SliderState(value = value, trackRange = from..limit) }
    // Undo and presets move the thumb too, but never under a finger.
    LaunchedEffect(value, slider) { if (!slider.isDragging) slider.value = value }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 76.dp))
        Slider(
            state = slider,
            onValueChange = {
                slider.value = it
                onChange(it)
            },
            onValueChangeFinished = onDone,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = 44.dp),
        )
    }
}

private val RATIOS = listOf(
    R.string.ratio_free to null,
    R.string.ratio_a4 to 1.4142f,
    R.string.ratio_square to 1f,
    R.string.ratio_43 to 4f / 3f,
    R.string.ratio_32 to 3f / 2f,
    R.string.ratio_169 to 16f / 9f,
)
private val LIGHT = listOf(
    Adjustment.LIGHT to R.string.editor_light,
    Adjustment.CONTRAST to R.string.editor_contrast,
    Adjustment.HIGHLIGHTS to R.string.editor_highlights,
    Adjustment.SHADOWS to R.string.editor_shadows,
    Adjustment.SHARPNESS to R.string.editor_sharpness,
)
private val COLOR = listOf(
    Adjustment.SATURATION to R.string.editor_saturation,
    Adjustment.TEMPERATURE to R.string.editor_temperature,
    Adjustment.TINT to R.string.editor_tint,
)
private val LOOKS = listOf(
    Look.NATURAL to R.string.look_natural,
    Look.CLEAN to R.string.look_clean,
    Look.GREY to R.string.look_grey,
    Look.INK to R.string.look_ink,
    Look.NEGATIVE to R.string.look_negative,
)
private val TOOLS = listOf(
    MarkTool.PEN to R.string.tool_pen,
    MarkTool.HIGHLIGHTER to R.string.tool_highlighter,
    MarkTool.TEXT to R.string.tool_text,
    MarkTool.ARROW to R.string.tool_arrow,
    MarkTool.LINE to R.string.tool_line,
    MarkTool.RECTANGLE to R.string.tool_rectangle,
    MarkTool.ELLIPSE to R.string.tool_ellipse,
    MarkTool.REDACT to R.string.tool_redact,
    null to R.string.tool_eraser,
)
private const val TENTHS = 10f
private const val MIN_THICKNESS = 0.002f
private const val MAX_THICKNESS = 0.02f
private const val THICKNESS_UNIT = 1_000
