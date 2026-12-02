package com.khovakrishnapilato.pixelpaper.ui

import androidx.navigation3.runtime.NavKey
import com.khovakrishnapilato.pixelpaper.data.TableFilter
import com.khovakrishnapilato.pixelpaper.data.TableQuery
import com.khovakrishnapilato.pixelpaper.data.TableSort
import kotlinx.serialization.Serializable

/** Places on top of the table. The back stack is a plain list of these: it is state like any other. */
@Serializable
sealed interface Place : NavKey {
    @Serializable
    data object Table : Place

    @Serializable
    data object Camera : Place

    @Serializable
    data object Settings : Place

    @Serializable
    data object Trash : Place

    @Serializable
    data object Storage : Place

    @Serializable
    data object Licenses : Place

    @Serializable
    data object Stress : Place

    @Serializable
    data object Tutorial : Place

    @Serializable
    data class Document(val id: Long) : Place

    /** The photographs of the table, in the order it shows them. */
    @Serializable
    data class Photo(val id: Long, val text: String, val sort: TableSort) : Place {
        val query: TableQuery get() = TableQuery(text = text, filter = TableFilter.PHOTOS, sort = sort)
    }

    /** One page of a document. */
    @Serializable
    data class Page(val documentId: Long, val pageId: Long) : Place

    @Serializable
    data class EditPhoto(val id: Long) : Place

    @Serializable
    data class EditPage(val documentId: Long, val pageId: Long) : Place
}
