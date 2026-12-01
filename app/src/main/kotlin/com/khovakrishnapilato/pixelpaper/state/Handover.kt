package com.khovakrishnapilato.pixelpaper.state

import android.content.ContentResolver
import android.net.Uri
import com.khovakrishnapilato.pixelpaper.R
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Copies that are ready to leave, waiting for the system sheet the user will choose from. */
sealed interface Delivery {
    data class Share(val files: List<File>) : Delivery

    data class Save(val file: File) : Delivery

    data class Print(val file: File, val title: String) : Delivery
}

class Handover(
    private val resolver: ContentResolver,
    private val work: Work,
    private val messages: Messages,
    private val io: CoroutineDispatcher,
) {
    private val ready = MutableStateFlow<Delivery?>(null)
    val pending: StateFlow<Delivery?> = ready.asStateFlow()

    fun offer(delivery: Delivery) {
        ready.value = delivery
    }

    fun taken(delivery: Delivery) {
        ready.compareAndSet(delivery, null)
    }

    /** Writes [file] to the place the user picked; a half-written copy is not left behind silently. */
    fun saveTo(file: File, target: Uri) {
        work.start(
            label = R.string.work_saving,
            onDone = { messages.post(R.string.saved) },
        ) {
            withContext(io) {
                val output = resolver.openOutputStream(target, "wt") ?: throw IOException("No destination")
                output.use { sink -> file.inputStream().use { it.copyTo(sink, BUFFER_BYTES) } }
                file.delete()
            }
        }
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
    }
}
