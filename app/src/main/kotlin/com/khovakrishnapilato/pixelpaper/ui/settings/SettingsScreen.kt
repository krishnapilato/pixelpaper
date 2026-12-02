package com.khovakrishnapilato.pixelpaper.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.khovakrishnapilato.pixelpaper.BuildConfig
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.components.ActionIcon
import com.khovakrishnapilato.pixelpaper.ui.components.rowColors
import com.khovakrishnapilato.pixelpaper.ui.formatBytes

@Composable
fun SettingsScreen(
    model: SettingsViewModel,
    onGo: (Place) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                top = padding.calculateTopPadding(),
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "library") { LibraryGroup(model, onGo) }
            item(key = "look") { LookGroup(model) }
            item(key = "about") { AboutGroup(onGo) }
            if (BuildConfig.SAMPLES) {
                item(key = "demo") {
                    Group(stringResource(R.string.stress_group)) {
                        Row(
                            place = 0,
                            count = 1,
                            icon = R.drawable.ic_storage,
                            title = stringResource(R.string.stress_title),
                            body = stringResource(R.string.stress_row_body),
                            onClick = { onGo(Place.Stress) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryGroup(model: SettingsViewModel, onGo: (Place) -> Unit) {
    val report by model.report.collectAsStateWithLifecycle()
    Group(stringResource(R.string.settings_library)) {
        val trashed = pluralStringResource(R.plurals.items, report.trashItems, report.trashItems)
        Row(
            place = 0,
            count = 2,
            icon = R.drawable.ic_storage,
            title = stringResource(R.string.storage_title),
            body = stringResource(R.string.settings_storage_body, formatBytes(report.used), formatBytes(report.cache)),
            onClick = { onGo(Place.Storage) },
        )
        Row(
            place = 1,
            count = 2,
            icon = R.drawable.ic_delete,
            title = stringResource(R.string.trash_title),
            body = stringResource(R.string.settings_trash_body, trashed),
            onClick = { onGo(Place.Trash) },
        )
    }
}

@Composable
private fun LookGroup(model: SettingsViewModel) {
    val preference by model.preference.collectAsStateWithLifecycle()
    Group(stringResource(R.string.settings_look)) {
        ToggleRow(
            place = 0,
            count = 2,
            icon = R.drawable.ic_grid,
            title = stringResource(R.string.settings_compact),
            body = stringResource(R.string.settings_compact_body),
            checked = preference.compactGrid,
            onChange = model::setCompactGrid,
        )
        ToggleRow(
            place = 1,
            count = 2,
            icon = R.drawable.ic_camera,
            title = stringResource(R.string.settings_camera_grid),
            body = stringResource(R.string.settings_camera_grid_body),
            checked = preference.cameraGrid,
            onChange = model::setCameraGrid,
        )
    }
}

@Composable
private fun AboutGroup(onGo: (Place) -> Unit) {
    var privacy by remember { mutableStateOf(false) }
    Group(stringResource(R.string.settings_about)) {
        Row(
            place = 0,
            count = ABOUT_ROWS,
            icon = R.drawable.ic_school,
            title = stringResource(R.string.settings_tutorial),
            body = stringResource(R.string.settings_tutorial_body),
            onClick = { onGo(Place.Tutorial) },
        )
        Row(
            place = 1,
            count = ABOUT_ROWS,
            icon = R.drawable.ic_lock,
            title = stringResource(R.string.settings_privacy),
            body = stringResource(R.string.settings_privacy_body),
            onClick = { privacy = true },
        )
        Row(
            place = 2,
            count = ABOUT_ROWS,
            icon = R.drawable.ic_article,
            title = stringResource(R.string.settings_licenses),
            onClick = { onGo(Place.Licenses) },
        )
        Row(
            place = ABOUT_ROWS - 1,
            count = ABOUT_ROWS,
            icon = R.drawable.ic_info,
            title = stringResource(R.string.settings_version),
            body = BuildConfig.VERSION_NAME,
        )
        Text(
            text = "${stringResource(R.string.settings_author)}\n${stringResource(R.string.settings_author_body)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp),
        )
        Socials()
    }
    if (privacy) {
        AlertDialog(
            onDismissRequest = { privacy = false },
            icon = { Icon(painterResource(R.drawable.ic_lock), contentDescription = null) },
            title = { Text(stringResource(R.string.settings_privacy)) },
            text = { Text(stringResource(R.string.settings_privacy_text)) },
            confirmButton = {
                TextButton(onClick = { privacy = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
        )
        content()
    }
}

@Composable
private fun Row(
    place: Int,
    count: Int,
    @DrawableRes icon: Int,
    title: String,
    body: String? = null,
    onClick: () -> Unit = {},
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(place, count),
        colors = rowColors(),
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        supportingContent = body?.let { { Text(it) } },
    ) { Text(title) }
}

@Composable
private fun ToggleRow(
    place: Int,
    count: Int,
    @DrawableRes icon: Int,
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onChange,
        shapes = ListItemDefaults.segmentedShapes(place, count),
        colors = rowColors(),
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        supportingContent = { Text(body) },
    ) { Text(title) }
}

@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_licenses)) },
                navigationIcon = { ActionIcon(R.drawable.ic_back, R.string.action_back, onBack) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            item(key = "note") {
                Text(
                    text = stringResource(R.string.settings_licenses_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                )
            }
            itemsIndexed(PROJECTS) { index, (name, owner) ->
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index, PROJECTS.size),
                    colors = rowColors(),
                    supportingContent = { Text(owner) },
                ) { Text(name) }
            }
        }
    }
}

/** Only marks: each opens in the browser or in the mail app the phone uses. */
@Composable
private fun Socials() {
    val context = LocalContext.current
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    ) {
        SOCIALS.forEach { (icon, label, address) ->
            ActionIcon(icon, label, {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri()))
                } catch (_: ActivityNotFoundException) {
                    // Nothing on the phone opens it; there is nothing else to do.
                }
            })
        }
    }
}

private data class Social(@param:DrawableRes val icon: Int, @param:StringRes val label: Int, val address: String)

private val SOCIALS = listOf(
    Social(R.drawable.ic_instagram, R.string.social_instagram, "https://www.instagram.com/khovakrishna.pilato/"),
    Social(R.drawable.ic_linkedin, R.string.social_linkedin, "https://www.linkedin.com/in/khovakrishnapilato/"),
    Social(R.drawable.ic_github, R.string.social_github, "https://github.com/krishnapilato"),
    Social(R.drawable.ic_mail, R.string.social_email, "mailto:krishnak.pilato@gmail.com"),
)

private const val ABOUT_ROWS = 4
private const val ANDROIDX = "The Android Open Source Project"
private const val KOTLIN = "JetBrains and Kotlin contributors"

private val PROJECTS = listOf(
    "Jetpack Compose" to ANDROIDX,
    "Material 3 for Compose" to ANDROIDX,
    "Navigation 3" to ANDROIDX,
    "Room and SQLite" to ANDROIDX,
    "Paging" to ANDROIDX,
    "DataStore" to ANDROIDX,
    "CameraX" to ANDROIDX,
    "Core, Activity, Lifecycle, ExifInterface, ProfileInstaller" to ANDROIDX,
    "Kotlin, Coroutines, Serialization" to KOTLIN,
    "Coil" to "Coil contributors",
    "Okio" to "Square, Inc.",
)
