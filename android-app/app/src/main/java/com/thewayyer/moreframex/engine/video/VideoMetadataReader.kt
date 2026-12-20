package com.thewayyer.moreframex.engine.video

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.thewayyer.moreframex.domain.VideoMetadata

object VideoMetadataReader {
    fun read(context: Context, uri: Uri): Result<VideoMetadata> = runCatching {
        val resolver = context.contentResolver
        var displayName = "Imported video"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
            }
        }

        val retriever = MediaMetadataRetriever()
        val width: Int
        val height: Int
        val durationMs: Long
        var mimeType = resolver.getType(uri) ?: "video/unknown"
        var frameRate: Float? = null

        try {
            retriever.setDataSource(context, uri)
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { mimeType = it }
        } finally {
            retriever.release()
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val trackMime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (trackMime.startsWith("video/")) {
                    mimeType = trackMime
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        frameRate = fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                    }
                    break
                }
            }
        } finally {
            extractor.release()
        }

        require(width > 0 && height > 0 && durationMs > 0L) {
            "Selected file contains no valid decodable video track."
        }

        VideoMetadata(
            uriString = uri.toString(),
            displayName = displayName,
            width = width,
            height = height,
            durationMs = durationMs,
            frameRate = frameRate,
            mimeType = mimeType,
            sizeBytes = sizeBytes
        )
    }
}
