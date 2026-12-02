package com.khovakrishnapilato.pixelpaper.ui.camera

import android.app.Application
import android.hardware.camera2.CaptureRequest
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.camera2.interop.applyCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Folio
import com.khovakrishnapilato.pixelpaper.data.Preference
import com.khovakrishnapilato.pixelpaper.state.Work
import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The last shot, as the screen needs it: which row, which file. */
data class LastShot(val id: Long, val path: String)

data class CameraState(
    val locked: Boolean = false,
    val busy: Boolean = false,
    val unavailable: Boolean = false,
    val shots: Int = 0,
    val last: LastShot? = null,
)

class CameraViewModel(private val container: AppContainer) : ViewModel() {
    private val current = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = current.asStateFlow()

    private val request = MutableStateFlow<SurfaceRequest?>(null)
    val surface: StateFlow<SurfaceRequest?> = request.asStateFlow()

    val preference: StateFlow<Preference> = container.settings.values
        .stateIn(viewModelScope, SharingStarted.Eagerly, Preference())

    private var camera: Camera? = null
    private val preview = Preview.Builder().build().apply { setSurfaceProvider { request.value = it } }
    private val capture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
        .setJpegQuality(JPEG_QUALITY)
        .build()

    /** Holds the camera for as long as the screen asks, and gives it back when it is cancelled. */
    suspend fun bind(app: Application, owner: LifecycleOwner) {
        val provider = ProcessCameraProvider.awaitInstance(app)
        try {
            val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(capture).build()
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
            current.update { it.copy(unavailable = false, locked = false) }
            awaitCancellation()
        } catch (_: IllegalArgumentException) {
            current.update { it.copy(unavailable = true) }
        } finally {
            camera = null
            request.value = null
            provider.unbindAll()
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun toggleLock() {
        val control = camera?.cameraControl ?: return
        val locked = !current.value.locked
        viewModelScope.launch {
            try {
                control.applyCamera2Interop {
                    setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, locked)
                    setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, locked)
                }
                current.update { it.copy(locked = locked) }
            } catch (_: CameraControl.OperationCanceledException) {
                // The camera was closed in the meantime: there is nothing left to lock.
                current.update { it.copy(locked = false) }
            }
        }
    }

    /** One at a time: a second tap while a shot is being written does nothing. */
    fun shoot() {
        if (current.value.busy || camera == null) return
        current.update { it.copy(busy = true) }
        // In the scope of the app, so that leaving the screen does not lose the shot.
        container.scope.launch {
            try {
                store()
            } catch (failure: IOException) {
                container.messages.post(Work.describe(failure))
            } catch (_: ImageCaptureException) {
                container.messages.post(R.string.error_generic)
            } finally {
                current.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun store() {
        val files = container.files
        val file = files.newShot()
        // A camera that closes half way must not leave the shutter busy for ever. Only here: decoding fails, it does
        // not hang.
        val taken = withTimeoutOrNull(SHOT_TIMEOUT_MILLIS) {
            capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build())
        }
        if (taken == null) {
            file.delete()
            container.messages.post(R.string.camera_timeout)
            return
        }

        val stored = preference.value
        val folio = Folio(stored.nextFolio)
        val title = if (stored.shelfmark.isEmpty()) "" else folio.label(stored.shelfmark)
        val id = container.library.add(file, title)
        if (title.isNotEmpty()) container.settings.setShelfmark(stored.shelfmark, folio.next.side)
        val path = container.library.find(id)?.path ?: return
        current.update { it.copy(shots = it.shots + 1, last = LastShot(id, path)) }
    }

    fun setShelfmark(shelfmark: String, folio: String) {
        val next = Folio.parse(folio) ?: Folio(0)
        viewModelScope.launch { container.settings.setShelfmark(shelfmark, next.side) }
    }

    private companion object {
        const val JPEG_QUALITY = 97
        const val SHOT_TIMEOUT_MILLIS = 15_000L
    }
}
