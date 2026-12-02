package com.khovakrishnapilato.pixelpaper.ui.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.DetailsSheet
import com.khovakrishnapilato.pixelpaper.ui.components.LocalOpenedItem
import com.khovakrishnapilato.pixelpaper.ui.components.ZoomableImage
import com.khovakrishnapilato.pixelpaper.ui.components.sharedItem
import com.khovakrishnapilato.pixelpaper.ui.formatDate

@Composable
fun ViewerScreen(
    model: ViewerViewModel,
    startId: Long,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids by model.ids.collectAsStateWithLifecycle()
    val list = ids
    LaunchedEffect(list) { if (list?.isEmpty() == true) onBack() }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        if (!list.isNullOrEmpty()) ViewerPager(model, list, startId, onGo, onBack)
    }
}

@Composable
private fun ViewerPager(
    model: ViewerViewModel,
    ids: List<Long>,
    startId: Long,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
) {
    val pager = rememberPagerState(initialPage = ids.indexOf(startId).coerceAtLeast(0)) { ids.size }
    var chrome by rememberSaveable { mutableStateOf(true) }
    val opened = LocalOpenedItem.current
    val currentIds by rememberUpdatedState(ids)

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            // Closing goes back to the tile of the photograph that is showing.
            if (model.fromTable) currentIds.getOrNull(page)?.let { opened.id = it }
        }
    }

    val shownId = ids.getOrElse(pager.currentPage) { ids.last() }
    val shot by remember(model, shownId) { model.shot(shownId) }.collectAsStateWithLifecycle(initialValue = null)

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pager,
            key = { ids.getOrElse(it) { -1L } },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            ids.getOrNull(page)?.let { id ->
                ShotPage(
                    model,
                    id,
                    shared = model.fromTable && id == shownId,
                    onTap = { chrome = !chrome },
                    onDismiss = onBack,
                )
            }
        }
        ViewerTop(
            visible = chrome,
            title = stringResource(R.string.work_count, pager.currentPage + 1, ids.size),
            onBack = onBack,
        )
        shot?.let { current ->
            ViewerBottom(
                model = model,
                shot = current,
                visible = chrome,
                onGo = onGo,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun ShotPage(model: ViewerViewModel, id: Long, shared: Boolean, onTap: () -> Unit, onDismiss: () -> Unit) {
    val shot by remember(model, id) { model.shot(id) }.collectAsStateWithLifecycle(initialValue = null)
    val current = shot ?: return
    ZoomableImage(
        path = current.path,
        recipe = current.recipe,
        contentDescription = stringResource(
            R.string.photo_description,
            current.item?.let { it.title.ifEmpty { formatDate(it.createdAt) } }.orEmpty(),
        ),
        onTap = onTap,
        onDismiss = onDismiss,
        modifier = if (shared) Modifier.sharedItem(id) else Modifier,
    )
}

@Composable
private fun ViewerTop(visible: Boolean, title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.titleMedium) },
            navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = VEIL),
            ),
        )
    }
}

@Composable
private fun ViewerBottom(
    model: ViewerViewModel,
    shot: Shot,
    visible: Boolean,
    onGo: (Place) -> Unit,
    modifier: Modifier = Modifier,
) {
    var details by remember { mutableStateOf(false) }
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        HorizontalFloatingToolbar(expanded = true, modifier = Modifier.navigationBarsPadding().padding(16.dp)) {
            ActionIcon(R.drawable.ic_tune, R.string.viewer_edit, { onGo(model.editorOf(shot)) })
            ActionIcon(R.drawable.ic_rotate, R.string.viewer_rotate, { model.setRecipe(shot, shot.recipe.turned()) })
            ActionIcon(R.drawable.ic_share, R.string.action_share, { model.share(shot) })
            ActionIcon(R.drawable.ic_save, R.string.action_save, { model.save(shot) })
            if (shot.item != null) {
                ActionIcon(R.drawable.ic_info, R.string.action_details, { details = true })
            }
            ActionIcon(
                icon = R.drawable.ic_delete,
                label = if (model.fromTable) R.string.action_trash else R.string.viewer_remove_page,
                onClick = { model.remove(shot) },
            )
        }
    }
    val item = shot.item
    if (details && item != null) {
        DetailsSheet(item, onRename = { model.rename(shot, it) }, onDismiss = { details = false })
    }
}

private const val VEIL = 0.7f
