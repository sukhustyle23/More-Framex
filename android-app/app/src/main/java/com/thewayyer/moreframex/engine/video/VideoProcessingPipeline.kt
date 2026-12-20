package com.thewayyer.moreframex.engine.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import com.thewayyer.moreframex.domain.AppVersionUtils
import com.thewayyer.moreframex.domain.InterpolationMode
import com.thewayyer.moreframex.domain.ProcessingConfig
import com.thewayyer.moreframex.domain.ProcessingHistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

data class ExportProgress(
    val percent: Int,
    val framesWritten: Int,
    val estimatedTotal: Int,
    val measuredFps: Double
)

/**
 * Genuine Android MediaCodec + MediaMuxer video-processing pipeline.
 * Preserves audio track via MediaExtractor remuxing and guards storage/OOM limits.
 */
object VideoProcessingPipeline {

    suspend fun processAndExport(
        context: Context,
        inputUri: Uri,
        sourceName: String,
        config: ProcessingConfig,
        outputDir: File = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
        onProgress: (ExportProgress) -> Unit
    ): Result<ProcessingHistoryEntry> = withContext(Dispatchers.Default) {
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        val retriever = MediaMetadataRetriever()
        val audioExtractor = MediaExtractor()
        val outFile = File(outputDir, "MoreFrameX_${System.currentTimeMillis()}.mp4")
        var muxerStarted = false

        try {
            retriever.setDataSource(context, inputUri)
            val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            require(srcW > 0 && srcH > 0 && durationMs > 0L) { "Unable to read video dimensions or duration." }

            val srcFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            val (outW, outH) = AppVersionUtils.fitEvenDimensions(srcW, srcH, config.resolutionCap)
            val multiplier = if (config.interpolationMode == InterpolationMode.OFF) 1 else config.fpsMultiplier.coerceIn(1, 4)
            val targetFps = config.targetFpsCap.coerceIn(24, 120)
            val sampleFps = (targetFps / multiplier).coerceIn(8, 60)
            val outFps = (sampleFps * multiplier).coerceAtMost(targetFps)
            val bitrateBps = if (config.bitrateMbps > 0) {
                config.bitrateMbps * 1_000_000
            } else {
                AppVersionUtils.recommendedBitrateBps(outH, outFps, config.codec)
            }

            // Dynamic storage headroom check based on duration & bitrate + 25% overhead
            val requiredBytes = AppVersionUtils.estimateRequiredStorageBytes(durationMs, bitrateBps)
            val stat = StatFs(outputDir.absolutePath)
            if (stat.availableBytes < requiredBytes) {
                throw IllegalStateException(
                    "Insufficient storage space. Need ~${requiredBytes / (1024L * 1024L)} MB free, available ${stat.availableBytes / (1024L * 1024L)} MB."
                )
            }

            // Verify selected codec (H.264/AVC or H.265/HEVC) can encode requested resolution & FPS
            val selectedMime = resolveEncoderMime(config.codec.mimeType, outW, outH, outFps)
                ?: throw IllegalStateException(
                    "No device MediaCodec encoder supports ${outW}x${outH} @ ${outFps} fps."
                )

            val frameIntervalUs = 1_000_000L / outFps
            val sampleStepUs = 1_000_000L / sampleFps
            val totalPairs = ((durationMs * 1000L) / sampleStepUs).toInt().coerceAtLeast(1)
            val estimatedTotalFrames = totalPairs * multiplier

            val videoFormat = MediaFormat.createVideoFormat(selectedMime, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, outFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }

            encoder = MediaCodec.createEncoderByType(selectedMime).apply {
                configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            // Inspect optional audio track for synchronized passthrough
            var audioTrackIndex = -1
            var muxAudioTrack = -1
            var audioMaxInputSize = 128 * 1024
            audioExtractor.setDataSource(context, inputUri, null)
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val reported = fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (reported > audioMaxInputSize) {
                            audioMaxInputSize = reported.coerceAtMost(2 * 1024 * 1024)
                        }
                    }
                    audioExtractor.selectTrack(i)
                    muxAudioTrack = muxer.addTrack(fmt)
                    break
                }
            }

            val argbA = IntArray(outW * outH)
            val argbB = IntArray(outW * outH)
            val lumaA = ByteArray(outW * outH)
            val lumaB = ByteArray(outW * outH)
            val workBuf = IntArray(outW * outH)
            val filterBuf = IntArray(outW * outH)
            val yuvBuf = ByteArray(outW * outH * 3 / 2)
            val bufferInfo = MediaCodec.BufferInfo()
            var muxVideoTrack = -1
            var framesWritten = 0
            var ptsUs = 0L
            val startTimeNs = System.nanoTime()

            var lastVideoPtsUs = -1L

            fun drainEncoder(endOfStream: Boolean) {
                val activeEncoder = encoder ?: return
                var eosQueued = !endOfStream
                var eosQueueAttempts = 0
                var idleOutputAttempts = 0

                while (true) {
                    if (!eosQueued) {
                        val idx = activeEncoder.dequeueInputBuffer(10_000)
                        if (idx >= 0) {
                            activeEncoder.queueInputBuffer(idx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosQueued = true
                        } else {
                            eosQueueAttempts++
                        }
                    }

                    val outIdx = activeEncoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) return
                            idleOutputAttempts++
                            if ((eosQueued && idleOutputAttempts >= 200) || (!eosQueued && eosQueueAttempts >= 100)) {
                                return
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxVideoTrack = muxer!!.addTrack(activeEncoder.outputFormat)
                                muxer!!.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            idleOutputAttempts = 0
                            val sawEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            try {
                                val encoded = activeEncoder.getOutputBuffer(outIdx)
                                if (encoded != null) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                        bufferInfo.size = 0
                                    }
                                    if (bufferInfo.size > 0 && muxerStarted && muxVideoTrack >= 0) {
                                        val safePts = if (bufferInfo.presentationTimeUs < 0L) {
                                            if (lastVideoPtsUs >= 0L) lastVideoPtsUs else 0L
                                        } else if (lastVideoPtsUs >= 0L && bufferInfo.presentationTimeUs < lastVideoPtsUs) {
                                            lastVideoPtsUs
                                        } else {
                                            bufferInfo.presentationTimeUs
                                        }
                                        bufferInfo.presentationTimeUs = safePts
                                        lastVideoPtsUs = safePts
                                        encoded.position(bufferInfo.offset)
                                        encoded.limit(bufferInfo.offset + bufferInfo.size)
                                        muxer!!.writeSampleData(muxVideoTrack, encoded, bufferInfo)
                                    }
                                }
                            } finally {
                                activeEncoder.releaseOutputBuffer(outIdx, false)
                            }
                            if (sawEos) return
                        }
                    }
                }
            }

            fun encodeArgb(pixels: IntArray) {
                val activeEncoder = encoder ?: return
                argbToNv12(pixels, outW, outH, yuvBuf)
                var inIdx = activeEncoder.dequeueInputBuffer(10_000)
                var retries = 0
                while (inIdx < 0 && retries < 20) {
                    drainEncoder(false)
                    inIdx = activeEncoder.dequeueInputBuffer(10_000)
                    retries++
                }
                if (inIdx < 0) {
                    throw IllegalStateException("Video encoder input buffer remained unavailable.")
                }
                val buf = activeEncoder.getInputBuffer(inIdx)
                    ?: throw IllegalStateException("Video encoder returned a null input buffer.")
                buf.clear()
                if (buf.remaining() < yuvBuf.size) {
                    throw IllegalStateException(
                        "Encoder input buffer (${buf.remaining()} bytes) is smaller than frame (${yuvBuf.size} bytes)."
                    )
                }
                buf.put(yuvBuf)
                activeEncoder.queueInputBuffer(inIdx, 0, yuvBuf.size, ptsUs, 0)
                ptsUs += frameIntervalUs
                framesWritten++
                drainEncoder(false)
            }

            var prevBmp = getScaledFrame(retriever, 0L, outW, outH)
                ?: throw IllegalStateException("Failed to decode first frame.")
            prevBmp.getPixels(argbA, 0, outW, 0, 0, outW, outH)
            prevBmp.recycle()

            for (pair in 1..totalPairs) {
                if (!coroutineContext.isActive) throw IllegalStateException("Export cancelled.")
                val nextTimeUs = (pair * sampleStepUs).coerceAtMost(durationMs * 1000L)
                val nextBmp = getScaledFrame(retriever, nextTimeUs, outW, outH) ?: break
                nextBmp.getPixels(argbB, 0, outW, 0, 0, outW, outH)
                nextBmp.recycle()

                MotionFrameEngine.applyFilters(argbA, outW, outH, config.filters, filterBuf)
                encodeArgb(filterBuf)

                if (multiplier > 1) {
                    val vectors = if (config.interpolationMode == InterpolationMode.MOTION_COMPENSATED) {
                        MotionFrameEngine.computeLuma(argbA, outW, outH, lumaA)
                        MotionFrameEngine.computeLuma(argbB, outW, outH, lumaB)
                        MotionFrameEngine.estimateMotionVectors(lumaA, lumaB, outW, outH, config.blockSize, config.searchRadius)
                    } else emptyList()

                    for (sub in 1 until multiplier) {
                        val t = sub.toFloat() / multiplier
                        if (config.interpolationMode == InterpolationMode.MOTION_COMPENSATED) {
                            MotionFrameEngine.interpolateFrames(argbA, argbB, vectors, outW, outH, config.blockSize, t, workBuf)
                        } else {
                            MotionFrameEngine.blendFrames(argbA, argbB, t, workBuf)
                        }
                        MotionFrameEngine.applyFilters(workBuf, outW, outH, config.filters, filterBuf)
                        encodeArgb(filterBuf)
                    }
                }

                System.arraycopy(argbB, 0, argbA, 0, argbA.size)
                val elapsedSec = (System.nanoTime() - startTimeNs) / 1e9
                val fps = if (elapsedSec > 0) framesWritten / elapsedSec else 0.0
                onProgress(
                    ExportProgress(
                        percent = ((framesWritten * 100) / estimatedTotalFrames.coerceAtLeast(1)).coerceIn(0, 99),
                        framesWritten = framesWritten,
                        estimatedTotal = estimatedTotalFrames,
                        measuredFps = (fps * 10).toInt() / 10.0
                    )
                )
            }

            drainEncoder(true)

            // Copy synchronized audio samples when source contains a compatible audio track
            if (audioTrackIndex >= 0 && muxerStarted && muxAudioTrack >= 0) {
                val audioBuf = ByteBuffer.allocate(audioMaxInputSize)
                val audioInfo = MediaCodec.BufferInfo()
                var lastAudioPtsUs = -1L
                while (true) {
                    audioBuf.clear()
                    val sampleSize = audioExtractor.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) break

                    val extractorFlags = audioExtractor.sampleFlags
                    if (MediaFlagTranslator.isEncrypted(extractorFlags)) {
                        audioExtractor.advance()
                        continue
                    }

                    val sampleTimeUs = audioExtractor.sampleTime
                    if (sampleTimeUs < 0L) {
                        audioExtractor.advance()
                        continue
                    }

                    val safeAudioPtsUs = if (lastAudioPtsUs >= 0L && sampleTimeUs < lastAudioPtsUs) {
                        lastAudioPtsUs
                    } else {
                        sampleTimeUs
                    }
                    lastAudioPtsUs = safeAudioPtsUs

                    audioBuf.position(0)
                    audioBuf.limit(sampleSize)
                    audioInfo.offset = 0
                    audioInfo.size = sampleSize
                    audioInfo.presentationTimeUs = safeAudioPtsUs
                    audioInfo.flags = MediaFlagTranslator.toMediaCodecBufferFlags(extractorFlags)
                    muxer.writeSampleData(muxAudioTrack, audioBuf, audioInfo)
                    audioExtractor.advance()
                }
            }

            // Stop and finalize muxer before inspecting output file
            runCatching { encoder?.stop(); encoder?.release(); encoder = null }
            runCatching { if (muxerStarted) muxer?.stop(); muxer?.release(); muxer = null; muxerStarted = false }

            val verification = OutputQualityVerifier.verify(
                file = outFile,
                expectedWidth = outW,
                expectedHeight = outH,
                expectedFps = outFps,
                expectedDurationMs = durationMs,
                sourceCapturedFps = srcFps?.toDouble(),
                expectAudioTrack = audioTrackIndex >= 0
            )

            val totalSec = (System.nanoTime() - startTimeNs) / 1e9
            val finalStatus = if (verification.overallPassed) "completed" else "verification_failed"
            Result.success(
                ProcessingHistoryEntry(
                    id = "job-${System.currentTimeMillis()}",
                    sourceName = sourceName,
                    outputUri = outFile.absolutePath,
                    status = finalStatus,
                    modeLabel = config.interpolationMode.label,
                    outputResolution = "${outW}x${outH}",
                    framesWritten = framesWritten,
                    measuredFps = if (totalSec > 0) ((framesWritten / totalSec) * 10).toInt() / 10.0 else 0.0,
                    timestampMs = System.currentTimeMillis(),
                    errorMessage = if (verification.overallPassed) null else "Output quality verification did not pass all checks.",
                    verification = verification
                )
            )
        } catch (t: Throwable) {
            if (outFile.exists()) outFile.delete()
            Result.failure(t)
        } finally {
            runCatching { audioExtractor.release() }
            runCatching { retriever.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop(); muxer?.release() }
        }
    }

    private fun resolveEncoderMime(preferredMime: String, width: Int, height: Int, fps: Int): String? {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val candidates = listOf(preferredMime, MediaFormat.MIMETYPE_VIDEO_AVC, MediaFormat.MIMETYPE_VIDEO_HEVC).distinct()
        for (mime in candidates) {
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
                val vCaps = runCatching { info.getCapabilitiesForType(mime).videoCapabilities }.getOrNull() ?: continue
                if (runCatching { vCaps.areSizeAndRateSupported(width, height, fps.toDouble()) }.getOrDefault(false)) {
                    return mime
                }
            }
        }
        return null
    }

    private fun getScaledFrame(retriever: MediaMetadataRetriever, timeUs: Long, targetW: Int, targetH: Int): Bitmap? {
        val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
        return if (raw.width == targetW && raw.height == targetH) {
            raw
        } else {
            val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
            raw.recycle()
            scaled
        }
    }

    private fun argbToNv12(argb: IntArray, width: Int, height: Int, out: ByteArray) {
        val frameSize = width * height
        var yIdx = 0
        var uvIdx = frameSize
        for (j in 0 until height) {
            for (i in 0 until width) {
                val px = argb[j * width + i]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out[yIdx++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIdx + 1 < out.size) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    out[uvIdx++] = u.coerceIn(0, 255).toByte()
                    out[uvIdx++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
    }
}
