package com.khovakrishnapilato.pixelpaper.state

import androidx.annotation.StringRes
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.UnreadableException
import com.khovakrishnapilato.pixelpaper.data.files.NotEnoughSpaceException
import com.khovakrishnapilato.pixelpaper.data.files.TooLargeException
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class Progress(@param:StringRes val label: Int, val done: Int = 0, val total: Int = 0)

/**
 * The long jobs: importing, making a PDF, handing files over. One at a time, in the scope of the app, so that
 * neither a rotation nor leaving the screen cuts one in half.
 */
class Work(private val scope: CoroutineScope, private val messages: Messages) {
    private val running = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = running.asStateFlow()
    private var job: Job? = null

    /**
     * Starts [block] unless another job is running. Shown for at least [minimumMillis]; [onDone] gets the result
     * when the indicator goes away.
     */
    fun <T> start(
        @StringRes label: Int,
        minimumMillis: Long = 0,
        onDone: (T) -> Unit = {},
        block: suspend (report: (done: Int, total: Int) -> Unit) -> T,
    ): Boolean {
        if (!running.compareAndSet(null, Progress(label))) return false
        job = scope.launch {
            try {
                val floor = launch { delay(minimumMillis) }
                val result = block { done, total -> running.value = Progress(label, done, total) }
                floor.join()
                running.value = null
                onDone(result)
            } catch (failure: IOException) {
                messages.post(describe(failure))
            } finally {
                running.value = null
            }
        }
        return true
    }

    fun cancel() {
        job?.cancel()
    }

    companion object {
        @StringRes
        fun describe(failure: IOException): Int = when (failure) {
            is NotEnoughSpaceException -> R.string.error_space
            is TooLargeException -> R.string.error_too_large
            is UnreadableException -> R.string.error_unreadable
            else -> R.string.error_generic
        }
    }
}
