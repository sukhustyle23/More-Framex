package com.thewayyer.moreframex.engine.video

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.thewayyer.moreframex.domain.OutputQualityCheck
import com.thewayyer.moreframex.domain.OutputQualityVerification
import java.io.File
import kotlin.math.abs

/**
 * Inspects actual exported MP4 metadata and sample timestamps via MediaExtractor
 * and MediaMetadataRetriever. Never marks a 4K/120 FPS export successful unless
 * every real check passes.
 */
object OutputQualityVerifier {

    fun verify(
        file: File,
        expectedWidth: Int,
        expectedHeight: Int,
        expectedFps: Int,
        expectedDurationMs: Long,
        sourceCapturedFps: Double?,
        expectAudioTrack: Boolean
    ): OutputQualityVerification {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        var actualWidth = 0
        var actualHeight = 0
        var actualDurationMs = 0L
        var actualCodec = "Unknown"
        var measuredFps: Double? = null
        var audioDurationMs: Long? = null
        var hasAudio = false

        try {
            retriever.setDataSource(file.absolutePath)
            actualWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            actualHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            actualDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L

            extractor.setDataSource(file.absolutePath)
            var videoTrack = -1
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrack == -1) {
                    videoTrack = i
                    actualCodec = mime
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        audioDurationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                }
            }

            if (videoTrack >= 0) {
                extractor.selectTrack(videoTrack)
                val timestamps = mutableListOf<Long>()
                while (timestamps.size < 240) {
                    val t = extractor.sampleTime
                    if (t < 0) break
                    timestamps.add(t)
                    if (!extractor.advance()) break
                }
                if (timestamps.size >= 4) {
                    val sorted = timestamps.sorted()
                    val spanUs = sorted.last() - sorted.first()
                    if (spanUs > 0L) {
                        measuredFps = ((sorted.size - 1) * 1_000_000.0) / spanUs.toDouble()
                    }
                }
            }
        } catch (_: Throwable) {
            // Leave values unset so checks fail explicitly
        } finally {
            runCatching { extractor.release() }
            runCatching { retriever.release() }
        }

        val actualBitrateMbps = if (actualDurationMs > 0L) {
            ((file.length() * 8.0) / (actualDurationMs / 1000.0)) / 1_000_000.0
        } else 0.0

        val dimsOk = actualWidth == expectedWidth && actualHeight == expectedHeight
        val fpsOk = measuredFps != null && measuredFps >= expectedFps * 0.9
        val durationOk = actualDurationMs > 0L &&
            abs(actualDurationMs - expectedDurationMs) <= maxOf(1000L, (expectedDurationMs * 0.15).toLong())
        val codecOk = actualCodec.startsWith("video/")
        val bitrateOk = actualBitrateMbps > 0.1
        val audioSyncDeltaMs = if (hasAudio && audioDurationMs != null && actualDurationMs > 0L) {
            abs(audioDurationMs - actualDurationMs)
        } else null
        val audioOk = if (!expectAudioTrack) {
            true
        } else {
            hasAudio && (audioSyncDeltaMs == null || audioSyncDeltaMs <= 500L)
        }

        val checks = listOf(
            OutputQualityCheck("Resolution", "${expectedWidth}x${expectedHeight}", "${actualWidth}x${actualHeight}", dimsOk),
            OutputQualityCheck(
                "Encoded Frame Rate & Timestamps",
                "$expectedFps fps",
                if (measuredFps != null) String.format("%.1f fps", measuredFps) else "Unverified",
                fpsOk,
                note = if (!fpsOk) "Encoded presentation timestamps did not confirm target frame rate." else null
            ),
            OutputQualityCheck("Duration", "${expectedDurationMs / 1000.0}s", "${actualDurationMs / 1000.0}s", durationOk),
            OutputQualityCheck("Video Codec", "video/*", actualCodec, codecOk),
            OutputQualityCheck("Average Bitrate", "> 0.1 Mbps", String.format("%.2f Mbps", actualBitrateMbps), bitrateOk),
            OutputQualityCheck(
                "Audio Synchronization",
                if (expectAudioTrack) "Audio within 500ms" else "No source audio",
                when {
                    !expectAudioTrack -> "No audio track in source"
                    !hasAudio -> "Missing audio track"
                    audioSyncDeltaMs != null -> "Delta ${audioSyncDeltaMs} ms"
                    else -> "Present (duration unavailable)"
                },
                audioOk
            )
        )

        return OutputQualityVerification(
            overallPassed = checks.all { it.passed },
            actualWidth = actualWidth,
            actualHeight = actualHeight,
            actualDurationMs = actualDurationMs,
            actualBitrateMbps = actualBitrateMbps,
            actualCodec = actualCodec,
            measuredOutputFps = measuredFps,
            sourceCapturedFps = sourceCapturedFps,
            targetOutputFps = expectedFps,
            audioSyncDeltaMs = audioSyncDeltaMs,
            checks = checks
        )
    }
}
