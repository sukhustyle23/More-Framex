package com.thewayyer.moreframex.engine.video

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.thewayyer.moreframex.domain.ProcessingConfig
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import com.thewayyer.moreframex.engine.xengine.XCodec
import java.io.File

data class ExportProgress(
    val percent: Int,
    val framesWritten: Int,
    val estimatedTotal: Int,
    val measuredFps: Double
)

/**
 * Compatibility facade delegating to X-Codec (sequential hardware MediaCodec pipeline).
 * The legacy MediaMetadataRetriever.getFrameAtTime() loop has been fully retired.
 */
object VideoProcessingPipeline {

    suspend fun processAndExport(
        context: Context,
        inputUri: Uri,
        sourceName: String,
        config: ProcessingConfig,
        outputDir: File = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
        onProgress: (ExportProgress) -> Unit
    ): Result<ProcessingHistoryEntry> =
        XCodec.processAndExport(context, inputUri, sourceName, config, outputDir) { p ->
            onProgress(ExportProgress(p.percent, p.framesWritten, p.estimatedTotal, p.measuredFps))
        }.map { it.entry }
}
