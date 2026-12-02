package com.khovakrishnapilato.pixelpaper.ui.table

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.TableFilter
import com.khovakrishnapilato.pixelpaper.data.TableSort
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.EmptyState
import com.khovakrishnapilato.pixelpaper.ui.components.Halo
import com.khovakrishnapilato.pixelpaper.ui.components.ItemGrid

/** The main screen, and the only one: photographs and documents together. */
@Composable
fun TableScreen(model: TableViewModel, onGo: (Place) -> Unit, modifier: Modifier = Modifier) {
    val items = model.items.collectAsLazyPagingItems()
    // Scrolling down hides the header and the camera; scrolling up, even a little, brings them back.
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    val reading = remember { ReadingDirection() }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val selecting by remember { derivedStateOf { model.selection.isActive } }

    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = selecting) {
        model.selection.clear()
    }
    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection).nestedScroll(reading),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Brand() },
                actions = { ActionIcon(R.drawable.ic_settings, R.string.settings_title, { onGo(Place.Settings) }) },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            CameraButton(visible = !selecting && !typing && !reading.down, onClick = { onGo(Place.Camera) })
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            TableContent(model, items, padding, onGo)
            SelectionBar(model, selecting, onGo, Modifier.align(Alignment.BottomCenter).padding(padding))
        }
    }
}

/** Which way the table was last scrolled, past a few pixels: down hides the camera. */
@Stable
private class ReadingDirection : NestedScrollConnection {
    var down by mutableStateOf(false)
        private set

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < -SETTLE) {
            down = true
        } else if (available.y > SETTLE) {
            down = false
        }
        return Offset.Zero
    }

    private companion object {
        const val SETTLE = 4f
    }
}

@Composable
private fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.app_name))
    }
}

@Composable
private fun CameraButton(visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        // Below the edge of the screen, and back.
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it * 2 } + fadeIn(),
        exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it * 2 } + fadeOut(),
    ) {
        Halo(MaterialTheme.colorScheme.primary) {
            MediumFloatingActionButton(
                onClick = onClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("camera"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_camera),
                    contentDescription = stringResource(R.string.table_camera),
                    modifier = Modifier.size(FloatingActionButtonDefaults.MediumIconSize),
                )
            }
        }
    }
}

@Composable
private fun TableContent(
    model: TableViewModel,
    items: LazyPagingItems<TableItem>,
    padding: PaddingValues,
    onGo: (Place) -> Unit,
) {
    val count by model.count.collectAsStateWithLifecycle()
    val compact by model.compact.collectAsStateWithLifecycle()
    val query by model.query.collectAsStateWithLifecycle()
    val direction = LocalLayoutDirection.current
    val importPhotos = rememberPhotoPicker(model)
    // The splash waits for this: the count, and the first rows of the table.
    val loaded = count == 0 || (count != null && items.loadState.refresh is LoadState.NotLoading)
    LaunchedEffect(loaded) { if (loaded) model.ready() }

    if (count == 0) {
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = R.drawable.ic_image,
                title = stringResource(R.string.table_empty_title),
                body = stringResource(R.string.table_empty_body),
                content = { Button(onClick = importPhotos) { Text(stringResource(R.string.table_import)) } },
            )
        }
        return
    }
    ItemGrid(
        items = items,
        selection = model.selection,
        compact = compact,
        onOpen = { item ->
            onGo(
                when (item.kind) {
                    ItemKind.PHOTO -> Place.Photo(item.id, query.text, query.sort)
                    ItemKind.ALBUM, ItemKind.PDF -> Place.Document(item.id)
                },
            )
        },
        contentPadding = PaddingValues(
            start = padding.calculateStartPadding(direction) + 12.dp,
            top = padding.calculateTopPadding(),
            end = padding.calculateEndPadding(direction) + 12.dp,
            bottom = padding.calculateBottomPadding() + 112.dp,
        ),
        header = {
            Column {
                TableHeader(model, query.sort, importPhotos)
                if (count != null && items.itemCount == 0 && items.loadState.refresh is LoadState.NotLoading) {
                    EmptyState(
                        icon = R.drawable.ic_search,
                        title = stringResource(R.string.table_nothing_title),
                        body = stringResource(R.string.table_nothing_body),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    )
}

@Composable
private fun rememberPhotoPicker(model: TableViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(Limits.MAX_IMPORT_ITEMS),
        model::import,
    )
    return { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@Composable
private fun TableHeader(model: TableViewModel, sort: TableSort, onImportPhotos: () -> Unit) {
    val filter by model.filter.collectAsStateWithLifecycle()
    Column(Modifier.padding(bottom = 8.dp)) {
        SearchField(model.search)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp),
        ) {
            TableFilter.entries.forEach { option ->
                FilterChip(
                    selected = option == filter,
                    onClick = { model.setFilter(option) },
                    label = { Text(stringResource(option.label)) },
                )
            }
            SortMenu(sort, model::setSort)
            ImportMenu(onImportPhotos, model::import)
        }
    }
}

private val TableFilter.label: Int
    get() = when (this) {
        TableFilter.ALL -> R.string.table_all
        TableFilter.PHOTOS -> R.string.table_photos
        TableFilter.DOCUMENTS -> R.string.table_documents
    }

private val TableSort.label: Int
    get() = when (this) {
        TableSort.NEWEST -> R.string.sort_newest
        TableSort.OLDEST -> R.string.sort_oldest
        TableSort.NAME -> R.string.sort_name
        TableSort.LARGEST -> R.string.sort_largest
    }

@Composable
private fun SearchField(state: TextFieldState) {
    TextField(
        state = state,
        lineLimits = TextFieldLineLimits.SingleLine,
        placeholder = { Text(stringResource(R.string.table_search)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = {
            if (state.text.isNotEmpty()) {
                ActionIcon(R.drawable.ic_close, R.string.table_search_clear, { state.clearText() })
            }
        },
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SortMenu(sort: TableSort, onSort: (TableSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ActionIcon(R.drawable.ic_sort, R.string.table_sort, { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TableSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    trailingIcon = {
                        if (option == sort) Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                    },
                    onClick = {
                        open = false
                        onSort(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ImportMenu(onImportPhotos: () -> Unit, onImport: (List<android.net.Uri>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val pdfs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), onImport)
    Box {
        ActionIcon(R.drawable.ic_add, R.string.table_import, { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.table_import_photos)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_image), contentDescription = null) },
                onClick = {
                    open = false
                    onImportPhotos()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.table_import_pdf)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_document), contentDescription = null) },
                onClick = {
                    open = false
                    pdfs.launch(arrayOf(FileFormat.PDF.mimeType))
                },
            )
        }
    }
}

@Composable
private fun SelectionBar(
    model: TableViewModel,
    visible: Boolean,
    onGo: (Place) -> Unit,
    modifier: Modifier = Modifier,
) {
    val copied by model.copied.collectAsStateWithLifecycle()
    // The number stays while the bar slides away.
    var shown by remember { mutableStateOf(0) }
    LaunchedEffect(model.selection.size) { if (model.selection.size > 0) shown = model.selection.size }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(),
        exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(),
        modifier = modifier.padding(bottom = 16.dp),
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            floatingActionButton = {
                androidx.compose.material3.FloatingToolbarDefaults.VibrantFloatingActionButton(
                    onClick = { model.createPdf { onGo(Place.Document(it)) } },
                    modifier = Modifier.testTag("create"),
                ) {
                    Icon(painterResource(R.drawable.ic_document), stringResource(R.string.table_create_pdf))
                }
            },
        ) {
            ActionIcon(R.drawable.ic_close, R.string.action_clear_selection, { model.selection.clear() })
            Text(
                text = shown.toString(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 8.dp).align(Alignment.CenterVertically),
            )
            if (copied != null) ActionIcon(R.drawable.ic_paste, R.string.editor_paste, model::paste)
            ActionIcon(R.drawable.ic_share, R.string.action_share, model::share)
            ActionIcon(R.drawable.ic_delete, R.string.action_trash, model::trash)
        }
    }
}
