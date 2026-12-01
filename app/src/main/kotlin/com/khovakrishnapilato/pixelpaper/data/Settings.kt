package com.khovakrishnapilato.pixelpaper.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The few choices remembered between launches. */
data class Preference(
    val tutorialSeen: Boolean = false,
    val compactGrid: Boolean = false,
    val sort: TableSort = TableSort.NEWEST,
    val cameraGrid: Boolean = true,
    val shelfmark: String = "",
    val nextFolio: Int = 0,
)

class Settings(private val store: DataStore<Preferences>) {
    val values: Flow<Preference> = store.data
        .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
        .map { stored ->
            Preference(
                tutorialSeen = stored[TUTORIAL] ?: false,
                compactGrid = stored[COMPACT] ?: false,
                sort = TableSort.entries.find { it.name == stored[SORT] } ?: TableSort.NEWEST,
                cameraGrid = stored[CAMERA_GRID] ?: true,
                shelfmark = stored[SHELFMARK].orEmpty(),
                nextFolio = stored[FOLIO] ?: 0,
            )
        }
        .distinctUntilChanged()

    suspend fun setTutorialSeen() = set(TUTORIAL, true)

    suspend fun setCompactGrid(value: Boolean) = set(COMPACT, value)

    suspend fun setSort(value: TableSort) = set(SORT, value.name)

    suspend fun setCameraGrid(value: Boolean) = set(CAMERA_GRID, value)

    suspend fun setShelfmark(value: String, folio: Int) {
        store.edit {
            it[SHELFMARK] = Library.cleanTitle(value)
            it[FOLIO] = folio
        }
    }

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }

    private companion object {
        val TUTORIAL = booleanPreferencesKey("tutorial_seen")
        val COMPACT = booleanPreferencesKey("compact_grid")
        val SORT = stringPreferencesKey("sort")
        val CAMERA_GRID = booleanPreferencesKey("camera_grid")
        val SHELFMARK = stringPreferencesKey("shelfmark")
        val FOLIO = intPreferencesKey("folio")
    }
}
