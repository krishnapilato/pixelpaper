package com.khovakrishnapilato.pixelpaper.ui.document

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.db.ItemEntity
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.PageEntity
import com.khovakrishnapilato.pixelpaper.media.PdfPage
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.ConfirmDialog
import com.khovakrishnapilato.pixelpaper.ui.components.Cover
import com.khovakrishnapilato.pixelpaper.ui.components.DetailsSheet
import com.khovakrishnapilato.pixelpaper.ui.components.LocalOpenedItem
import com.khovakrishnapilato.pixelpaper.ui.components.OpenedItem
import com.khovakrishnapilato.pixelpaper.ui.components.RenameDialog

@Composable
fun DocumentScreen(
    model: DocumentViewModel,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val opened = LocalOpenedItem.current
    LaunchedEffect(state) { if (state == DocumentState.Gone) onBack() }
    SideEffect { opened.id = OpenedItem.NONE }
    (state as? DocumentState.Open)?.let { OpenDocument(model, it, onGo, onBack, modifier) }
}

@Composable
private fun OpenDocument(
    model: DocumentViewModel,
    state: DocumentState.Open,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var renaming by remember { mutableStateOf(false) }
    val item = state.item
    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { DocumentTitle(item, Modifier.clickable { renaming = true }) },
                navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
                actions = { ActionIcon(R.drawable.ic_edit, R.string.action_rename, { renaming = true }) },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        val inner = PaddingValues(
            start = 12.dp,
            top = padding.calculateTopPadding() + 4.dp,
            end = 12.dp,
            bottom = padding.calculateBottomPadding() + 112.dp,
        )
        Box(Modifier.fillMaxSize()) {
            if (item.kind == ItemKind.PDF) {
                PdfReader(item, inner)
            } else {
                Pages(
                    pages = state.pages,
                    padding = inner,
                    onOpen = { onGo(Place.Page(item.id, it)) },
                    onMoved = model::reorder,
                )
            }
            DocumentActions(model, item, onGo, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (renaming) {
        RenameDialog(
            title = stringResource(R.string.document_rename_title),
            initial = item.title,
            onRename = model::rename,
            onDismiss = { renaming = false },
        )
    }
}

@Composable
private fun DocumentTitle(item: ItemEntity, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = item.title.ifEmpty { stringResource(R.string.untitled) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = pluralStringResource(R.plurals.pages, item.pageCount, item.pageCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DocumentActions(
    model: DocumentViewModel,
    item: ItemEntity,
    onGo: (Place) -> Unit,
    modifier: Modifier = Modifier,
) {
    var details by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    HorizontalFloatingToolbar(expanded = true, modifier = modifier.navigationBarsPadding().padding(16.dp)) {
        if (item.kind == ItemKind.PDF) ActionIcon(R.drawable.ic_edit, R.string.document_edit_pages, { opening = true })
        ActionIcon(R.drawable.ic_share, R.string.action_share, { model.share(item) })
        ActionIcon(R.drawable.ic_save, R.string.action_save, { model.save(item) })
        ActionIcon(R.drawable.ic_print, R.string.action_print, { model.print(item) })
        ActionIcon(R.drawable.ic_info, R.string.action_details, { details = true })
        ActionIcon(R.drawable.ic_delete, R.string.action_trash, model::trash)
    }
    if (details) DetailsSheet(item, onRename = model::rename, onDismiss = { details = false })
    if (opening) {
        ConfirmDialog(
            title = stringResource(R.string.document_edit_pages),
            text = stringResource(R.string.document_edit_pages_body),
            confirm = stringResource(R.string.document_edit_pages_go),
            onConfirm = { model.openPages(item) { onGo(Place.Document(it)) } },
            onDismiss = { opening = false },
        )
    }
}

/** Sealed PDFs: only the pages near the screen are drawn. */
@Composable
private fun PdfReader(item: ItemEntity, padding: PaddingValues) {
    val path = item.path ?: return
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(count = item.pageCount, key = { it }) { index ->
            val page = remember(path, index) { PdfPage(path, index, Limits.VIEWER_PIXELS) }
            var ratio by remember { mutableStateOf(A4) }
            AsyncImage(
                model = page,
                contentDescription = stringResource(R.string.document_page, index + 1),
                contentScale = ContentScale.Fit,
                onSuccess = { ratio = it.result.image.width.toFloat() / it.result.image.height },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
    }
}

@Composable
private fun Pages(
    pages: List<PageEntity>,
    padding: PaddingValues,
    onOpen: (Long) -> Unit,
    onMoved: (List<Long>) -> Unit,
) {
    val grid = rememberLazyGridState()
    val reorder = rememberReorderState(grid)
    LaunchedEffect(pages) { reorder.sync(pages.map { it.id }) }
    val byId = remember(pages) { pages.associateBy { it.id } }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = grid,
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().reorderable(reorder, onMoved),
    ) {
        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = stringResource(R.string.document_reorder_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        items(reorder.order, key = { it }) { id ->
            val page = byId[id] ?: return@items
            val moving = reorder.dragged == id
            PageCard(
                page = page,
                number = reorder.order.indexOf(id) + 1,
                modifier = (if (moving) Modifier.zIndex(1f) else Modifier.animateItem())
                    .graphicsLayer {
                        val offset = reorder.offsetOf(id)
                        translationX = offset.x
                        translationY = offset.y
                        val scale = if (moving) LIFTED else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpen(id) },
            )
        }
    }
}

@Composable
private fun PageCard(page: PageEntity, number: Int, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(A4)) {
        Cover(page.path, page.recipe, Modifier.fillMaxSize())
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private const val A4 = 0.7071f
private const val LIFTED = 1.06f
