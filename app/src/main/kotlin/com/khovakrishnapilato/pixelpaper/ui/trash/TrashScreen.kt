package com.khovakrishnapilato.pixelpaper.ui.trash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.ConfirmDialog
import com.khovakrishnapilato.pixelpaper.ui.components.EmptyState
import com.khovakrishnapilato.pixelpaper.ui.components.ItemGrid
import com.khovakrishnapilato.pixelpaper.ui.daysLeft

private enum class Confirm { SELECTED, ALL }

@Composable
fun TrashScreen(model: TrashViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val items = model.items.collectAsLazyPagingItems()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val selecting by remember { derivedStateOf { model.selection.isActive } }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val now = remember { System.currentTimeMillis() }

    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = selecting) {
        model.selection.clear()
    }
    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.trash_title)) },
                navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
                actions = {
                    if (items.itemCount > 0) {
                        TextButton(onClick = { confirm = Confirm.ALL }) {
                            Text(stringResource(R.string.trash_empty_action))
                        }
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            if (items.itemCount == 0 && items.loadState.refresh is LoadState.NotLoading) {
                EmptyState(
                    icon = R.drawable.ic_delete,
                    title = stringResource(R.string.trash_empty),
                    body = stringResource(R.string.trash_note),
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                ItemGrid(
                    items = items,
                    selection = model.selection,
                    // Nothing opens from the trash: a tap picks.
                    onOpen = { model.selection.toggle(it.id) },
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        top = padding.calculateTopPadding(),
                        end = 12.dp,
                        bottom = padding.calculateBottomPadding() + 112.dp,
                    ),
                    note = { item ->
                        item.deletedAt?.let {
                            val days = daysLeft(it, now)
                            pluralStringResource(R.plurals.days_left, days, days)
                        }
                    },
                    header = {
                        Text(
                            text = stringResource(R.string.trash_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(4.dp),
                        )
                    },
                )
            }
            TrashBar(
                model = model,
                visible = selecting,
                onDelete = { confirm = Confirm.SELECTED },
                modifier = Modifier.align(Alignment.BottomCenter).padding(padding),
            )
        }
    }
    confirm?.let { what ->
        ConfirmDialog(
            title = stringResource(R.string.trash_confirm_title),
            text = stringResource(R.string.trash_confirm_body),
            confirm = stringResource(R.string.action_delete_forever),
            onConfirm = { if (what == Confirm.ALL) model.empty() else model.deleteForever() },
            onDismiss = { confirm = null },
        )
    }
}

@Composable
private fun TrashBar(model: TrashViewModel, visible: Boolean, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(),
        exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(),
        modifier = modifier.padding(bottom = 16.dp),
    ) {
        HorizontalFloatingToolbar(expanded = true) {
            ActionIcon(R.drawable.ic_close, R.string.action_clear_selection, { model.selection.clear() })
            ActionIcon(R.drawable.ic_restore, R.string.action_restore, model::restore)
            ActionIcon(R.drawable.ic_delete, R.string.action_delete_forever, onDelete)
        }
    }
}
