package com.khovakrishnapilato.pixelpaper.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.edit.Mark
import com.khovakrishnapilato.pixelpaper.data.edit.MarkPoint
import com.khovakrishnapilato.pixelpaper.data.edit.MarkTool
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.ConfirmDialog
import com.khovakrishnapilato.pixelpaper.ui.components.RenameDialog

@Composable
fun EditorScreen(model: EditorViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var leaving by remember { mutableStateOf(false) }
    val close = { if (model.isChanged) leaving = true else onBack() }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = model.isChanged) {
        leaving = true
    }
    LaunchedEffect(model.isUnreadable) { if (model.isUnreadable) onBack() }
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        EditorTop(model, close, onBack)
        val negative = model.negative
        if (negative == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        } else {
            Picture(model, negative, Modifier.weight(1f))
            EditorPanel(model)
        }
    }
    if (leaving) {
        ConfirmDialog(
            title = stringResource(R.string.editor_discard_title),
            text = stringResource(R.string.editor_discard_body),
            confirm = stringResource(R.string.editor_discard),
            onConfirm = {
                model.forget()
                onBack()
            },
            onDismiss = { leaving = false },
        )
    }
}

@Composable
private fun Picture(model: EditorViewModel, negative: Negative, modifier: Modifier = Modifier) {
    var pending by remember { mutableStateOf<Pair<Offset, Placement>?>(null) }
    EditorCanvas(model, negative, onText = { at, place -> pending = at to place }, modifier = modifier)
    pending?.let { (at, place) ->
        RenameDialog(
            title = stringResource(R.string.editor_text_title),
            initial = "",
            onRename = { text -> if (text.isNotBlank()) model.addText(text, at, place, negative) },
            onDismiss = { pending = null },
        )
    }
}

private fun EditorViewModel.addText(text: String, at: Offset, place: Placement, negative: Negative) {
    val width = negative.photo.width
    val height = negative.photo.height
    val letter = place.frame.width * thickness * TEXT_SCALE
    val start = place.onPhoto(at, width, height)
    val along = place.onPhoto(at + Offset(letter, 0f), width, height)
    val points = listOf(MarkPoint(start.x, start.y), MarkPoint(along.x, along.y))
    setMarks { it + Mark(MarkTool.TEXT, color, thickness, points, text.trim()) }
}

@Composable
private fun EditorTop(model: EditorViewModel, onClose: () -> Unit, onSaved: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    ) {
        ActionIcon(R.drawable.ic_close, R.string.action_cancel, onClose)
        Spacer(Modifier.weight(1f))
        ActionIcon(R.drawable.ic_undo, R.string.action_undo, model::undo, enabled = model.canUndo)
        ActionIcon(R.drawable.ic_redo, R.string.editor_redo, model::redo, enabled = model.canRedo)
        Compare(model)
        More(model, onSaved)
        Spacer(Modifier.weight(1f))
        FilledTonalButton(
            onClick = { model.save(everyPage = false, onSaved) },
            enabled = model.isChanged,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.padding(end = 8.dp),
        ) { Text(stringResource(R.string.editor_save)) }
    }
}

/** Held, it shows the photograph as shot. */
@Composable
private fun Compare(model: EditorViewModel) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.pointerInput(model) {
            awaitEachGesture {
                awaitFirstDown()
                model.comparing = true
                waitForUpOrCancellation()
                model.comparing = false
            }
        }.padding(12.dp),
    ) {
        Icon(painterResource(R.drawable.ic_compare), stringResource(R.string.editor_compare))
    }
}

@Composable
private fun More(model: EditorViewModel, onSaved: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ActionIcon(R.drawable.ic_more, R.string.editor_more, { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.editor_original)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_restore), contentDescription = null) },
                onClick = {
                    open = false
                    model.reset()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.editor_copy)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_copy), contentDescription = null) },
                onClick = {
                    open = false
                    model.copyAdjustments()
                },
            )
            if (model.inDocument) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_every_page)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_document), contentDescription = null) },
                    onClick = {
                        open = false
                        model.save(everyPage = true, onSaved)
                    },
                )
            }
        }
    }
}

private const val TEXT_SCALE = 9f
