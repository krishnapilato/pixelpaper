package com.khovakrishnapilato.pixelpaper.ui.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.TableQuery
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.state.Message
import com.khovakrishnapilato.pixelpaper.state.Selection
import com.khovakrishnapilato.pixelpaper.state.UiText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class TrashViewModel(private val container: AppContainer) : ViewModel() {
    private val library = container.library
    val selection = Selection()
    val items: Flow<PagingData<TableItem>> = library.feed(TableQuery(trashed = true)).cachedIn(viewModelScope)

    fun restore() {
        val ids = selection.ids
        selection.clear()
        viewModelScope.launch {
            library.restore(ids)
            container.messages.post(Message(UiText.Counted(R.plurals.restored, ids.size)))
        }
    }

    /** In the scope of the app: a deletion that was confirmed is finished even if the screen goes away. */
    fun deleteForever() {
        val ids = selection.ids
        selection.clear()
        container.scope.launch { library.purge(ids) }
    }

    fun empty() {
        selection.clear()
        container.scope.launch {
            library.emptyTrash()
            container.messages.post(R.string.trash_emptied)
        }
    }
}
