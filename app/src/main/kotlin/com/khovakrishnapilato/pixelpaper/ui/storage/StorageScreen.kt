package com.khovakrishnapilato.pixelpaper.ui.storage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.StorageReport
import com.khovakrishnapilato.pixelpaper.data.TableSort
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.ConfirmDialog
import com.khovakrishnapilato.pixelpaper.ui.components.Cover
import com.khovakrishnapilato.pixelpaper.ui.components.rowColors
import com.khovakrishnapilato.pixelpaper.ui.formatBytes
import com.khovakrishnapilato.pixelpaper.ui.formatDate

@Composable
fun StorageScreen(model: StorageViewModel, onGo: (Place) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val report by model.report.collectAsStateWithLifecycle()
    val largest by model.largest.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.storage_title)) },
                navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        report?.let { StorageContent(model, it, largest, padding, onGo) }
    }
}

@Composable
private fun StorageContent(
    model: StorageViewModel,
    report: StorageReport,
    largest: List<TableItem>,
    padding: PaddingValues,
    onGo: (Place) -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "overview") { Overview(report, Modifier.padding(bottom = 14.dp)) }
        item(key = "cache") {
            Cleanup(
                title = stringResource(R.string.storage_cache),
                bytes = report.cache,
                body = stringResource(R.string.storage_cache_body, formatBytes(Limits.THUMBNAIL_CACHE_BYTES)),
                action = stringResource(R.string.storage_cache_action),
                onAction = model::clearCache,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        item(key = "trash") {
            Cleanup(
                title = stringResource(R.string.trash_title),
                bytes = report.trash,
                enabled = report.trashItems > 0,
                body = stringResource(R.string.storage_trash_body),
                action = stringResource(R.string.trash_empty_action),
                onAction = { confirm = true },
            )
        }
        if (largest.isNotEmpty()) {
            item(key = "largest") {
                Text(
                    text = stringResource(R.string.storage_largest),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
                )
            }
        }
        itemsIndexed(largest, key = { _, item -> item.id }) { index, item ->
            LargeItem(item, index, largest.size) {
                onGo(
                    if (item.kind == ItemKind.PHOTO) {
                        Place.Photo(item.id, text = "", sort = TableSort.LARGEST)
                    } else {
                        Place.Document(item.id)
                    },
                )
            }
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(R.string.trash_confirm_title),
            text = stringResource(R.string.trash_confirm_body),
            confirm = stringResource(R.string.trash_empty_action),
            onConfirm = model::emptyTrash,
            onDismiss = { confirm = false },
        )
    }
}

private data class Slice(val label: Int, val bytes: Long, val color: Color)

@Composable
private fun Overview(report: StorageReport, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val slices = listOf(
        Slice(R.string.table_photos, report.photos, scheme.primary),
        Slice(R.string.table_import_pdf, report.pdfs, scheme.tertiary),
        Slice(R.string.trash_title, report.trash, scheme.error),
        Slice(R.string.storage_cache, report.cache, scheme.outline),
    )
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(formatBytes(report.used), style = MaterialTheme.typography.displaySmall)
            Text(
                stringResource(R.string.storage_used),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
            Bar(slices, report.used, Modifier.padding(vertical = 14.dp))
            slices.forEach { Legend(it) }
            Text(
                text = stringResource(R.string.storage_free, formatBytes(report.free)),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = stringResource(R.string.storage_shared_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Bar(slices: List<Slice>, total: Long, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        slices.forEach { slice ->
            val share = if (total == 0L) 0f else slice.bytes.toFloat() / total
            val weight by animateFloatAsState(
                share,
                MaterialTheme.motionScheme.slowSpatialSpec(),
                label = "slice",
            )
            if (weight > MIN_SHARE) {
                Box(Modifier.weight(weight).fillMaxSize().background(slice.color, RoundedCornerShape(4.dp)))
            }
        }
    }
}

@Composable
private fun Legend(slice: Slice) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Box(Modifier.size(12.dp).background(slice.color, CircleShape))
        Text(stringResource(slice.label), Modifier.padding(start = 12.dp).weight(1f))
        Text(formatBytes(slice.bytes), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Cleanup(
    title: String,
    bytes: Long,
    body: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = bytes > 0,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = formatBytes(bytes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(onClick = onAction, enabled = enabled) { Text(action) }
        }
    }
}

@Composable
private fun LargeItem(item: TableItem, index: Int, count: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = rowColors(),
        leadingContent = {
            Cover(item.cover, item.recipe, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
        },
        supportingContent = { Text(formatDate(item.createdAt)) },
        trailingContent = { Text(formatBytes(item.sizeBytes)) },
    ) {
        Text(item.title.ifEmpty { stringResource(R.string.untitled) }, maxLines = 1)
    }
}

private const val MIN_SHARE = 0.002f
