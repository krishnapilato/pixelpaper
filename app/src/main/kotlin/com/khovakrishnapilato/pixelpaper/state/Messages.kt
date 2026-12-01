package com.khovakrishnapilato.pixelpaper.state

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Text that is resolved only where it is drawn. */
sealed interface UiText {
    data class Plain(@param:StringRes val id: Int) : UiText

    data class Counted(@param:PluralsRes val id: Int, val count: Int) : UiText
}

/** Something to say once. It is state, not an event: it survives rotation and is removed when it was shown. */
class Message(val text: UiText, val undo: (suspend () -> Unit)? = null)

class Messages {
    private val queue = MutableStateFlow<List<Message>>(emptyList())
    val pending: StateFlow<List<Message>> = queue.asStateFlow()

    fun post(message: Message) = queue.update { it + message }

    fun post(@StringRes id: Int) = post(Message(UiText.Plain(id)))

    fun shown(message: Message) = queue.update { it - message }
}
