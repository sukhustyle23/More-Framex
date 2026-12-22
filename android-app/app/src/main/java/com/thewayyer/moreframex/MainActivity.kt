package com.thewayyer.moreframex

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.thewayyer.moreframex.data.storage.MoreFrameXStorage
import com.thewayyer.moreframex.engine.capture.ScreenCaptureService
import com.thewayyer.moreframex.engine.xengine.XCore
import com.thewayyer.moreframex.engine.xengine.XMemory
import com.thewayyer.moreframex.ui.MoreFrameXApp

class MainActivity : ComponentActivity() {

    private lateinit var storage: MoreFrameXStorage
    private lateinit var xCore: XCore
    private val selectedVideoUri = mutableStateOf<Uri?>(null)
    private val queuedVideoUris = mutableStateOf<List<Uri>>(emptyList())
    private val captureStatusMessage = mutableStateOf<String?>(null)
    private var pendingCaptureWidth = 640
    private var pendingCaptureHeight = 360

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            selectedVideoUri.value = uri
        }
    }

    private val pickMultipleVideosLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            queuedVideoUris.value = uris
            if (selectedVideoUri.value == null) {
                selectedVideoUri.value = uris.first()
            }
        }
    }

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        launchScreenCaptureConsent()
    }

    private val captureConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val metrics = resources.displayMetrics
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
                putExtra(ScreenCaptureService.EXTRA_WIDTH, pendingCaptureWidth)
                putExtra(ScreenCaptureService.EXTRA_HEIGHT, pendingCaptureHeight)
                putExtra(ScreenCaptureService.EXTRA_DPI, metrics.densityDpi)
            }
            runCatching {
                ContextCompat.startForegroundService(this, intent)
                captureStatusMessage.value = null
            }.onFailure { err ->
                val msg = err.message ?: "Unable to start live capture foreground service."
                captureStatusMessage.value = msg
                xCore.recordError("X-Live", msg)
            }
        } else {
            captureStatusMessage.value = "Screen capture permission was denied."
        }
    }

    private fun launchScreenCaptureConsent() {
        runCatching {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            captureConsentLauncher.launch(mpm.createScreenCaptureIntent())
        }.onFailure { err ->
            val msg = err.message ?: "MediaProjection is unavailable on this device."
            captureStatusMessage.value = msg
            xCore.recordError("X-Live", msg)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = MoreFrameXStorage(applicationContext)
        xCore = XCore(storage)

        // Restore selected video URI across process death / Activity recreation
        savedInstanceState?.getString(KEY_SELECTED_URI)?.let { saved ->
            selectedVideoUri.value = runCatching { Uri.parse(saved) }.getOrNull()
        }

        setContent {
            MoreFrameXApp(
                storage = storage,
                xCore = xCore,
                selectedVideoUri = selectedVideoUri.value,
                batchPickedUris = queuedVideoUris.value,
                onConsumeBatchUris = { queuedVideoUris.value = emptyList() },
                captureStatusMessage = captureStatusMessage.value,
                onPickVideo = { pickVideoLauncher.launch(arrayOf("video/*")) },
                onPickBatchVideos = { pickMultipleVideosLauncher.launch(arrayOf("video/*")) },
                onStartCapture = { w, h ->
                    pendingCaptureWidth = w
                    pendingCaptureHeight = h
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        launchScreenCaptureConsent()
                    }
                },
                onPauseCapture = {
                    runCatching {
                        startService(Intent(this, ScreenCaptureService::class.java).apply {
                            action = ScreenCaptureService.ACTION_PAUSE
                        })
                    }
                },
                onResumeCapture = {
                    runCatching {
                        startService(Intent(this, ScreenCaptureService::class.java).apply {
                            action = ScreenCaptureService.ACTION_RESUME
                        })
                    }
                },
                onStopCapture = {
                    runCatching {
                        startService(Intent(this, ScreenCaptureService::class.java).apply {
                            action = ScreenCaptureService.ACTION_STOP
                        })
                    }
                }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedVideoUri.value?.toString()?.let { outState.putString(KEY_SELECTED_URI, it) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            XMemory.trim()
        }
    }

    companion object {
        private const val KEY_SELECTED_URI = "selected_video_uri"
    }
}
