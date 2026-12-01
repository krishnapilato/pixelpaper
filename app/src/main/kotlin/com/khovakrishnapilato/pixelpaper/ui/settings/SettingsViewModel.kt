package com.khovakrishnapilato.pixelpaper.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.data.Preference
import com.khovakrishnapilato.pixelpaper.data.StorageReport
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    private val files = container.files

    val preference: StateFlow<Preference> = container.settings.values
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), Preference())

    val report: StateFlow<StorageReport> = container.library.totals()
        .map { StorageReport.of(it, files.size(files.thumbnails), files.free()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), StorageReport())

    fun setCompactGrid(value: Boolean) {
        viewModelScope.launch { container.settings.setCompactGrid(value) }
    }

    fun setCameraGrid(value: Boolean) {
        viewModelScope.launch { container.settings.setCameraGrid(value) }
    }

    private companion object {
        const val STOP_MILLIS = 5_000L
    }
}
