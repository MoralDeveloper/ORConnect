package com.example.aichat.ui.main

import android.app.Application
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

// Photos are saved in this folder of the app's cache. It matches the cache path in res/xml/file_paths.xml.
private const val CameraCacheDirectory = "camera"

/** A problem the camera sheet shows instead of the preview or after a failed photo. */
enum class CameraError { Unavailable, CaptureFailed }

/**
 * The settings of the camera sheet. [lensFacing] is the camera that is shown, [flashOn] turns the flash on for photos,
 * and [error] is set when the camera cannot start or a photo cannot be taken.
 */
data class CameraUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashOn: Boolean = false,
    val error: CameraError? = null,
)

/**
 * Runs the camera for the camera sheet. It holds the lens and flash settings, the preview surface, and the photo
 * capture. A taken photo is saved in the app's cache and returned as a content URI, so the input bar reads it like
 * any picked media.
 */
class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)

    /** The preview surface for the viewfinder, or null while no camera is bound. */
    val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

    private val preview = Preview.Builder().build().apply {
        setSurfaceProvider { request -> _surfaceRequest.value = request }
    }
    private val imageCapture = ImageCapture.Builder().build()
    private var cameraProvider: ProcessCameraProvider? = null

    /**
     * Binds the preview and the photo capture to [lifecycleOwner] with the current lens. Call it on the main thread,
     * with the camera permission granted. Any camera bound before is released first.
     */
    suspend fun bindCamera(lifecycleOwner: LifecycleOwner) {
        val provider = cameraProvider
            ?: ProcessCameraProvider.awaitInstance(getApplication()).also { cameraProvider = it }
        val selector = CameraSelector.Builder().requireLensFacing(_uiState.value.lensFacing).build()
        provider.unbindAll()
        if (!provider.hasCamera(selector)) {
            _surfaceRequest.value = null
            _uiState.update { it.copy(error = CameraError.Unavailable) }
            return
        }
        provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
        _uiState.update { it.copy(error = null) }
    }

    /** Releases the camera, so it is free for other apps while the sheet is closed. */
    fun unbindCamera() {
        cameraProvider?.unbindAll()
        _surfaceRequest.value = null
    }

    /** Turns the flash for photos on or off. The flash applies to the next photo. */
    fun toggleFlash() {
        val flashOn = !_uiState.value.flashOn
        imageCapture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        _uiState.update { it.copy(flashOn = flashOn) }
    }

    /** Switches between the back and front cameras. The caller rebinds the camera with the new lens. */
    fun switchCamera() {
        _uiState.update {
            val lensFacing = if (it.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            it.copy(lensFacing = lensFacing)
        }
    }

    /**
     * Takes a photo and passes its content URI to [onSaved] on the main thread. A failed photo sets
     * [CameraError.CaptureFailed] instead.
     */
    fun takePhoto(onSaved: (Uri) -> Unit) {
        val context = getApplication<Application>()
        val directory = File(context.cacheDir, CameraCacheDirectory).apply { mkdirs() }
        val file = File(directory, "photo_${System.currentTimeMillis()}.jpg")
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    _uiState.update { it.copy(error = null) }
                    onSaved(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                }

                override fun onError(exception: ImageCaptureException) {
                    _uiState.update { it.copy(error = CameraError.CaptureFailed) }
                }
            },
        )
    }

    override fun onCleared() {
        cameraProvider?.unbindAll()
    }
}
