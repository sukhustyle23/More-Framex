package com.thewayyer.moreframex

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.thewayyer.moreframex.data.storage.MoreFrameXStorage
import com.thewayyer.moreframex.engine.capture.ScreenCaptureService
import com.thewayyer.moreframex.ui.MoreFrameXApp

class MainActivity : ComponentActivity() {

    private lateinit var storage: MoreFrameXStorage
    private val selectedVideoUri = mutableStateOf<Uri?>(null)
    private val captureStatusMessage = mutableStateOf<String?>(null)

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

    private val captureConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val metrics = resources.displayMetrics
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, result.data)
                putExtra(ScreenCaptureService.EXTRA_WIDTH, 480)
                putExtra(ScreenCaptureService.EXTRA_HEIGHT, 270)
                putExtra(ScreenCaptureService.EXTRA_DPI, metrics.densityDpi)
            }
            ContextCompat.startForegroundService(this, intent)
            captureStatusMessage.value = null
        } else {
            captureStatusMessage.value = "Screen capture permission was denied."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = MoreFrameXStorage(applicationContext)

        setContent {
            MoreFrameXApp(
                storage = storage,
                selectedVideoUri = selectedVideoUri.value,
                captureStatusMessage = captureStatusMessage.value,
                onPickVideo = { pickVideoLauncher.launch(arrayOf("video/*")) },
                onStartCapture = {
                    val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    captureConsentLauncher.launch(mpm.createScreenCaptureIntent())
                },
                onPauseCapture = {
                    startService(Intent(this, ScreenCaptureService::class.java).apply {
                        action = ScreenCaptureService.ACTION_PAUSE
                    })
                },
                onResumeCapture = {
                    startService(Intent(this, ScreenCaptureService::class.java).apply {
                        action = ScreenCaptureService.ACTION_RESUME
                    })
                },
                onStopCapture = {
                    startService(Intent(this, ScreenCaptureService::class.java).apply {
                        action = ScreenCaptureService.ACTION_STOP
                    })
                }
            )
        }
    }
}
