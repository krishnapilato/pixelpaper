package com.khovakrishnapilato.pixelpaper.ui.camera

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Folio
import com.khovakrishnapilato.pixelpaper.data.Preference
import com.khovakrishnapilato.pixelpaper.data.TableSort
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.Cover
import com.khovakrishnapilato.pixelpaper.ui.components.EmptyState

@Composable
fun CameraScreen(model: CameraViewModel, onGo: (Place) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun granted() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        refused = !it
    }
    // Coming back from the system settings.
    LifecycleResumeEffect(Unit) {
        allowed = granted()
        onPauseOrDispose { }
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        if (allowed) {
            Finder(model, onGo, onBack)
        } else {
            PermissionRequest(
                refused = refused,
                onAsk = { ask.launch(Manifest.permission.CAMERA) },
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun PermissionRequest(refused: Boolean, onAsk: () -> Unit, onBack: () -> Unit) {
    val activity = LocalActivity.current
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ActionIcon(R.drawable.ic_back, R.string.action_back, onBack, Modifier.padding(4.dp))
        EmptyState(
            icon = R.drawable.ic_camera,
            title = stringResource(R.string.camera_permission_title),
            body = stringResource(R.string.camera_permission_body),
            modifier = Modifier.align(Alignment.Center),
            content = {
                if (refused) {
                    Button(
                        onClick = {
                            activity?.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", activity.packageName, null),
                                ),
                            )
                        },
                    ) { Text(stringResource(R.string.camera_permission_settings)) }
                } else {
                    Button(onClick = onAsk) { Text(stringResource(R.string.camera_permission_allow)) }
                }
            },
        )
    }
}

@Composable
private fun Finder(model: CameraViewModel, onGo: (Place) -> Unit, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val preference by model.preference.collectAsStateWithLifecycle()
    val surface by model.surface.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    val app = LocalContext.current.applicationContext as Application
    LaunchedEffect(owner) { model.bind(app, owner) }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().aspectRatio(SENSOR).align(Alignment.Center)) {
            surface?.let {
                CameraXViewfinder(
                    surfaceRequest = it,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (preference.cameraGrid) Thirds()
        }
        if (state.unavailable) {
            Text(stringResource(R.string.camera_unavailable), Modifier.align(Alignment.Center))
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            CameraTop(model, state, preference, onBack)
            Box(Modifier.weight(1f))
            CameraBottom(model, state, onGo)
        }
    }
}

@Composable
private fun CameraTop(model: CameraViewModel, state: CameraState, preference: Preference, onBack: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        ActionIcon(R.drawable.ic_close, R.string.action_back, onBack)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            AssistChip(
                onClick = { naming = true },
                label = {
                    Text(
                        if (preference.shelfmark.isEmpty()) {
                            stringResource(R.string.camera_shelfmark)
                        } else {
                            Folio(preference.nextFolio).label(preference.shelfmark)
                        },
                    )
                },
            )
        }
        ActionIcon(
            icon = if (state.locked) R.drawable.ic_lock else R.drawable.ic_lock_open,
            label = if (state.locked) R.string.camera_locked else R.string.camera_unlocked,
            onClick = model::toggleLock,
        )
    }
    if (naming) ShelfmarkDialog(preference, model::setShelfmark, onDismiss = { naming = false })
}

@Composable
private fun CameraBottom(model: CameraViewModel, state: CameraState, onGo: (Place) -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(if (state.locked) R.string.camera_locked else R.string.camera_flash),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (state.shots > 0) {
                    Text(state.shots.toString(), style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
            }
            Shutter(busy = state.busy, onShoot = model::shoot)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                state.last?.let { last ->
                    Cover(
                        path = last.path,
                        recipe = Recipe(),
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .border(2.dp, Color.White, CircleShape)
                            .clickable { onGo(Place.Photo(last.id, text = "", sort = TableSort.NEWEST)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Shutter(busy: Boolean, onShoot: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (busy) SHUT else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "shutter",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(84.dp)
            .border(4.dp, Color.White, CircleShape)
            .clip(CircleShape)
            .clickable(
                enabled = !busy,
                role = Role.Button,
                onClickLabel = stringResource(R.string.camera_shutter),
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onShoot()
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        ) {
            if (busy) {
                LoadingIndicator(color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_camera),
                    contentDescription = stringResource(R.string.camera_shutter),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun Thirds() {
    Canvas(Modifier.fillMaxSize()) {
        val line = Color.White.copy(alpha = GRID_ALPHA)
        for (part in 1..2) {
            val x = size.width * part / PARTS
            val y = size.height * part / PARTS
            drawLine(line, Offset(x, 0f), Offset(x, size.height))
            drawLine(line, Offset(0f, y), Offset(size.width, y))
        }
    }
}

@Composable
private fun ShelfmarkDialog(preference: Preference, onSet: (String, String) -> Unit, onDismiss: () -> Unit) {
    val shelfmark = rememberTextFieldState(preference.shelfmark)
    val folio = rememberTextFieldState(Folio(preference.nextFolio).toString())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.camera_shelfmark_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.camera_shelfmark_body))
                OutlinedTextField(
                    state = shelfmark,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = { Text(stringResource(R.string.camera_shelfmark)) },
                )
                OutlinedTextField(
                    state = folio,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = { Text(stringResource(R.string.camera_folio)) },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSet(shelfmark.text.toString(), folio.text.toString())
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Width to height of what the sensor sees, held upright. */
private const val SENSOR = 3f / 4f
private const val SHUT = 0.86f
private const val GRID_ALPHA = 0.28f
private const val PARTS = 3
