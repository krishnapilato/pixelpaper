package com.khovakrishnapilato.pixelpaper.ui

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.BuildConfig
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.TableQuery
import com.khovakrishnapilato.pixelpaper.state.Messages
import com.khovakrishnapilato.pixelpaper.stress.StressScreen
import com.khovakrishnapilato.pixelpaper.ui.camera.CameraScreen
import com.khovakrishnapilato.pixelpaper.ui.camera.CameraViewModel
import com.khovakrishnapilato.pixelpaper.ui.components.DeliveryEffect
import com.khovakrishnapilato.pixelpaper.ui.components.LocalOpenedItem
import com.khovakrishnapilato.pixelpaper.ui.components.LocalSharedScope
import com.khovakrishnapilato.pixelpaper.ui.components.OpenedItem
import com.khovakrishnapilato.pixelpaper.ui.components.WorkOverlay
import com.khovakrishnapilato.pixelpaper.ui.document.DocumentScreen
import com.khovakrishnapilato.pixelpaper.ui.document.DocumentViewModel
import com.khovakrishnapilato.pixelpaper.ui.editor.EditorScreen
import com.khovakrishnapilato.pixelpaper.ui.editor.EditorViewModel
import com.khovakrishnapilato.pixelpaper.ui.settings.LicensesScreen
import com.khovakrishnapilato.pixelpaper.ui.settings.SettingsScreen
import com.khovakrishnapilato.pixelpaper.ui.settings.SettingsViewModel
import com.khovakrishnapilato.pixelpaper.ui.storage.StorageScreen
import com.khovakrishnapilato.pixelpaper.ui.storage.StorageViewModel
import com.khovakrishnapilato.pixelpaper.ui.table.TableScreen
import com.khovakrishnapilato.pixelpaper.ui.table.TableViewModel
import com.khovakrishnapilato.pixelpaper.ui.trash.TrashScreen
import com.khovakrishnapilato.pixelpaper.ui.trash.TrashViewModel
import com.khovakrishnapilato.pixelpaper.ui.tutorial.TutorialScreen
import com.khovakrishnapilato.pixelpaper.ui.viewer.DocumentSource
import com.khovakrishnapilato.pixelpaper.ui.viewer.TableSource
import com.khovakrishnapilato.pixelpaper.ui.viewer.ViewerScreen
import com.khovakrishnapilato.pixelpaper.ui.viewer.ViewerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PixelPaperRoot(container: AppContainer, modifier: Modifier = Modifier) {
    val preference by container.settings.values.collectAsStateWithLifecycle(initialValue = null)
    val ready = preference ?: return
    ReportDrawnWhen { true }
    // The tour needs nothing from the library.
    LaunchedEffect(ready.tutorialSeen) { if (!ready.tutorialSeen) container.ready.value = true }

    val start = if (ready.tutorialSeen) arrayOf<NavKey>(Place.Table) else arrayOf<NavKey>(Place.Table, Place.Tutorial)
    val backStack = rememberNavBackStack(*start)

    LaunchedEffect(container) {
        // After the first frames: cleaning up must never compete with opening.
        delay(TIDY_DELAY_MILLIS)
        container.library.tidy()
    }
    DeliveryEffect(container.handover, container.messages)

    // The surface also decides the colour of every text that does not choose one.
    Surface(modifier.fillMaxSize()) {
        Box {
            Places(container, backStack)
            Snackbars(
                messages = container.messages,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp),
            )
            WorkOverlay(container.work)
        }
    }
}

@Composable
private fun Places(container: AppContainer, backStack: NavBackStack<NavKey>) {
    val motion = MaterialTheme.motionScheme
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
    val go: (Place) -> Unit = { place -> if (backStack.lastOrNull() != place) backStack.add(place) }
    val opened = remember { OpenedItem() }

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedScope provides this,
            LocalOpenedItem provides opened,
        ) {
            NavDisplay(
                backStack = backStack,
                onBack = back,
                sharedTransitionScope = this,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                transitionSpec = {
                    ContentTransform(
                        fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), SCALE),
                        fadeOut(motion.fastEffectsSpec()),
                    )
                },
                popTransitionSpec = {
                    fadeIn(motion.defaultEffectsSpec()) togetherWith
                        fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), SCALE)
                },
                predictivePopTransitionSpec = {
                    fadeIn(motion.defaultEffectsSpec()) togetherWith
                        fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), SCALE)
                },
                entryProvider = entryProvider {
                    entry<Place.Table> {
                        val model = viewModel { TableViewModel(container, createSavedStateHandle()) }
                        TableScreen(model, go)
                    }
                    entry<Place.Photo> { place ->
                        val model =
                            viewModel { ViewerViewModel(container, TableSource(container.library, place.query)) }
                        ViewerScreen(model, place.id, go, back)
                    }
                    entry<Place.Page> { place ->
                        val model = viewModel {
                            ViewerViewModel(container, DocumentSource(container.library, place.documentId))
                        }
                        ViewerScreen(model, place.pageId, go, back)
                    }
                    entry<Place.EditPhoto> { place ->
                        val source = TableSource(container.library, TableQuery())
                        EditorScreen(viewModel { EditorViewModel(container, source, place.id) }, back)
                    }
                    entry<Place.EditPage> { place ->
                        val source = DocumentSource(container.library, place.documentId)
                        EditorScreen(viewModel { EditorViewModel(container, source, place.pageId) }, back)
                    }
                    entry<Place.Document> { place ->
                        DocumentScreen(viewModel { DocumentViewModel(container, place.id) }, go, back)
                    }
                    entry<Place.Camera> {
                        CameraScreen(viewModel { CameraViewModel(container) }, go, back)
                    }
                    entry<Place.Settings> {
                        SettingsScreen(viewModel { SettingsViewModel(container) }, go, back)
                    }
                    entry<Place.Trash> { TrashScreen(viewModel { TrashViewModel(container) }, back) }
                    entry<Place.Storage> {
                        StorageScreen(viewModel { StorageViewModel(container) }, go, back)
                    }
                    entry<Place.Licenses> { LicensesScreen(back) }
                    // Constant in each build: only the demo keeps the stress test and its screen.
                    if (BuildConfig.SAMPLES) {
                        entry<Place.Stress> { container.stress?.let { StressScreen(it, back) } }
                    }
                    entry<Place.Tutorial> {
                        TutorialScreen(
                            onDone = {
                                container.scope.launch { container.settings.setTutorialSeen() }
                                back()
                            },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun Snackbars(messages: Messages, modifier: Modifier = Modifier) {
    val host = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val pending by messages.pending.collectAsStateWithLifecycle()
    val message = pending.firstOrNull()
    val undo = stringResource(R.string.action_undo)
    val text = message?.text?.resolve()
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        val result = host.showSnackbar(
            message = text,
            actionLabel = if (message.undo == null) null else undo,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) scope.launch { message.undo?.invoke() }
        messages.shown(message)
    }
    SnackbarHost(host, modifier)
}

private const val TIDY_DELAY_MILLIS = 3_000L
private const val SCALE = 0.94f
