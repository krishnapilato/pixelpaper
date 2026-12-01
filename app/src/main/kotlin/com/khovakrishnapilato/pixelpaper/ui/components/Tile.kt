package com.khovakrishnapilato.pixelpaper.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.media.Thumbnail
import com.khovakrishnapilato.pixelpaper.state.Selection
import com.khovakrishnapilato.pixelpaper.ui.formatDate

/** One thing on the table. Reads only its own place in the selection, so picking another leaves it alone. */
@Composable
fun Tile(
    item: TableItem,
    selection: Selection,
    onOpen: (TableItem) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    val order by remember(item.id, selection) { derivedStateOf { selection.order(item.id) } }
    val selecting by remember(selection) { derivedStateOf { selection.isActive } }
    val opened = LocalOpenedItem.current
    val shared by remember(item.id, opened) { derivedStateOf { opened.id == item.id } }
    val scale by animateFloatAsState(
        targetValue = if (order > 0) PICKED_SCALE else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "tile",
    )
    val description = describe(item)
    val picked = if (order > 0) stringResource(R.string.picked_as, order) else null
    val selectLabel = stringResource(R.string.action_select)

    Box(
        modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(TileShape)
            .clickable {
                if (selecting) {
                    selection.toggle(item.id)
                } else {
                    opened.id = item.id
                    onOpen(item)
                }
            }
            .semantics {
                contentDescription = description
                picked?.let { stateDescription = it }
                onLongClick(selectLabel) {
                    selection.toggle(item.id)
                    true
                }
            },
    ) {
        val content = if (shared) Modifier.sharedItem(item.id) else Modifier
        if (item.kind == ItemKind.PHOTO) {
            Cover(item.cover, item.recipe, content.fillMaxSize())
        } else {
            Gathering(item, content)
        }
        if (note != null) Note(note, Modifier.align(Alignment.BottomStart))
        if (selecting) Badge(order, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun describe(item: TableItem): String = if (item.kind == ItemKind.PHOTO) {
    stringResource(R.string.photo_description, item.title.ifEmpty { formatDate(item.createdAt) })
} else {
    stringResource(
        R.string.document_description,
        item.title.ifEmpty { stringResource(R.string.untitled) },
        pluralStringResource(R.plurals.pages, item.pageCount, item.pageCount),
    )
}

@Composable
fun Cover(path: String?, recipe: Recipe, modifier: Modifier = Modifier) {
    val model = remember(path, recipe) { path?.let { Thumbnail(it, recipe) } }
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** Sheets squared up and closed with a band, with the name written on it. */
@Composable
private fun Gathering(item: TableItem, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxSize()
            .background(scheme.surfaceContainer),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = 10.dp, top = 10.dp, end = 10.dp)
                .drawBehind { drawSheets(scheme.surfaceBright, scheme.outlineVariant) },
        ) {
            Cover(
                path = item.cover,
                recipe = item.recipe,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(scheme.primary)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = item.title.ifEmpty { stringResource(R.string.untitled) },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(R.plurals.pages, item.pageCount, item.pageCount),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onPrimary,
                maxLines = 1,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSheets(near: Color, far: Color) {
    val corner = CornerRadius(8.dp.toPx())
    rotate(FAR_ANGLE) { drawRoundRect(far, cornerRadius = corner) }
    rotate(NEAR_ANGLE) { drawRoundRect(near, topLeft = Offset(0f, 0f), cornerRadius = corner) }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .padding(6.dp)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = NOTE_ALPHA), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun Badge(order: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(6.dp)
            .size(26.dp)
            .background(if (order > 0) scheme.primary else scheme.surface.copy(alpha = BADGE_ALPHA), CircleShape),
    ) {
        if (order > 0) {
            Text(
                text = order.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
            )
        }
    }
}

private val TileShape = RoundedCornerShape(16.dp)
private const val PICKED_SCALE = 0.88f
private const val FAR_ANGLE = -4f
private const val NEAR_ANGLE = 2.5f
private const val NOTE_ALPHA = 0.8f
private const val BADGE_ALPHA = 0.55f
