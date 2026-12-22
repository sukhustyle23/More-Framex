package com.thewayyer.moreframex.engine.xengine

import android.content.Context
import android.graphics.Bitmap
import android.media.Image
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
import com.thewayyer.moreframex.domain.XBackend
import com.thewayyer.moreframex.engine.video.MediaFlagTranslator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

data class XExportProgress(
    val percent: Int,
    val framesWritten: Int,
    val estimatedTotal: Int,
    val measuredFps: Double,
    val droppedFrames: Int,
    val activeBackend: String,
    val thermalLabel: String,
    val memoryUsedMb: Long,
    val stageLabel: String
)

data class XExportOutcome(
    val entry: ProcessingHistoryEntry,
    val beforePreview: Bitmap?,
    val afterPreview: Bitmap?,
    val usedBackend: XBackend,
    val clampedNote: String?
)

/**
 * X-Codec: Sequential hardware-accelerated MediaExtractor + MediaCodec decode/encode
 * + MediaMuxer video processing pipeline replacing the legacy getFrameAtTime() loop.
 *
 * Uses:
 * - MediaFlagTranslator for strict SAMPLE_FLAG_* -> BUFFER_FLAG_* translation
 * - X-Memory bounded pooled arrays + pre-flight OOM clamping
 * - X-Thermal adaptive throttling
 * - X-Flow bidirectional optical flow with occlusion confidence & scene-cut detection
 * - X-Interpolate genuine 2x/3x/4x synthesis with exact monotonic timestamps
 * - X-GPU (GLES 2.0 offscreen shader) with automatic X-CPU fallback
 * - X-Quality real post-export MP4 verification
 */
object XCodec {

    suspend fun processAndExport(
        context: Context,
        inputUri: Uri,
        sourceName: String,
        config: ProcessingConfig,
        outputDir: File = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
        onProgress: (XExportProgress) -> Unit
    ): Result<XExportOutcome> = withContext(Dispatchers.Default) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var gpuEnhancer: XGpu.OffscreenEnhancer? = null
        var muxerStarted = false

        var srcArgb: IntArray? = null
        var prevArgb: IntArray? = null
        var currArgb: IntArray? = null
        var workArgb: IntArray? = null
        var filterArgb: IntArray? = null
        var scratchArgb: IntArray? = null
        var lumaA: ByteArray? = null
        var lumaB: ByteArray? = null
        var yuvOut: ByteArray? = null
        var yPlaneBuf: ByteArray? = null
        var uPlaneBuf: ByteArray? = null
        var vPlaneBuf: ByteArray? = null
        var beforePreview: Bitmap? = null
        var afterPreview: Bitmap? = null

        val outFile = File(outputDir, "MoreFrameX_${System.currentTimeMillis()}.mp4")
        val flowVectors = ArrayList<FlowVector>(256)

        try {
            // Inspect container metadata quickly without looping getFrameAtTime
            val retriever = MediaMetadataRetriever()
            val metaSrcW: Int
            val metaSrcH: Int
            val durationMs: Long
            val metaSrcFps: Float?
            try {
                retriever.setDataSource(context, inputUri)
                metaSrcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                metaSrcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                metaSrcFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            } finally {
                runCatching { retriever.release() }
            }

            // Locate video track via MediaExtractor
            videoExtractor.setDataSource(context, inputUri, null)
            var videoTrackIdx = -1
            var inputVideoFormat: MediaFormat? = null
            var inputVideoMime = ""
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    videoTrackIdx = i
                    inputVideoFormat = fmt
                    inputVideoMime = mime
                    break
                }
            }
            require(videoTrackIdx >= 0 && inputVideoFormat != null && durationMs > 0L) {
                "Selected video does not contain a readable video track."
            }
            videoExtractor.selectTrack(videoTrackIdx)

            val srcW = if (inputVideoFormat.containsKey(MediaFormat.KEY_WIDTH)) {
                inputVideoFormat.getInteger(MediaFormat.KEY_WIDTH)
            } else metaSrcW
            val srcH = if (inputVideoFormat.containsKey(MediaFormat.KEY_HEIGHT)) {
                inputVideoFormat.getInteger(MediaFormat.KEY_HEIGHT)
            } else metaSrcH
            require(srcW > 0 && srcH > 0) { "Invalid source video dimensions (${srcW}x${srcH})." }

            val srcFps = if (inputVideoFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                inputVideoFormat.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat().takeIf { it > 0f }
            } else metaSrcFps
            val effectiveSrcFps = (srcFps ?: 30f).coerceIn(10f, 120f)

            val includeFlow = config.interpolationMode == InterpolationMode.MOTION_COMPENSATED && config.fpsMultiplier > 1
            val safeCap = XMemory.recommendSafeResolutionCap(
                srcW = srcW,
                srcH = srcH,
                requestedCap = config.resolutionCap,
                availableHeapBytes = XMemory.availableHeapBytes(),
                includeFlow = includeFlow
            )
            var clampedNote: String? = null
            val effectiveCap = if (safeCap < config.resolutionCap) {
                clampedNote = "Output resolution safely adjusted from ${config.resolutionCap}p to ${safeCap}p to stay within available heap memory."
                safeCap
            } else config.resolutionCap

            val (outW, outH) = if (config.allowUpscale && srcH < effectiveCap) {
                val scale = effectiveCap.toDouble() / srcH.toDouble()
                val w = (srcW * scale).toInt().coerceAtLeast(16)
                val h = (srcH * scale).toInt().coerceAtLeast(16)
                (w - (w % 2)) to (h - (h % 2))
            } else {
                AppVersionUtils.fitEvenDimensions(srcW, srcH, effectiveCap)
            }

            val multiplier = if (config.interpolationMode == InterpolationMode.OFF) 1 else config.fpsMultiplier.coerceIn(1, 4)
            val targetFps = config.targetFpsCap.coerceIn(24, 120)
            val outFps = (effectiveSrcFps * multiplier).toInt().coerceIn(24, targetFps)
            val bitrateBps = if (config.bitrateMbps > 0) {
                config.bitrateMbps * 1_000_000
            } else {
                AppVersionUtils.recommendedBitrateBps(outH, outFps, config.codec)
            }

            // Dynamic storage headroom guard
            val requiredBytes = AppVersionUtils.estimateRequiredStorageBytes(durationMs, bitrateBps)
            val stat = StatFs(outputDir.absolutePath)
            if (stat.availableBytes < requiredBytes) {
                throw IllegalStateException(
                    "Insufficient storage: need ~${requiredBytes / (1024L * 1024L)} MB free, available ${stat.availableBytes / (1024L * 1024L)} MB."
                )
            }

            val selectedMime = resolveEncoderMime(config.codec.mimeType, outW, outH, outFps)
                ?: throw IllegalStateException("No device MediaCodec encoder supports ${outW}x${outH} @ ${outFps} fps.")

            // Decide processing backend (X-GPU GLES 2.0 offscreen shader vs X-CPU multi-core)
            val gpuCaps = XGpu.detectCapabilities(context)
            var activeBackend = XAnalyze.selectActiveBackend(config.preferredBackend, gpuCaps)
            if (activeBackend == XBackend.GPU_GLES && !XEnhance.isNeutral(config.filters) &&
                config.filters.noiseReduction == 0 && config.filters.temporalDenoise == 0
            ) {
                val enhancer = XGpu.OffscreenEnhancer(outW, outH)
                if (enhancer.initialize().isSuccess) {
                    gpuEnhancer = enhancer
                } else {
                    enhancer.release()
                    activeBackend = XBackend.CPU_MULTICORE
                }
            } else if (activeBackend == XBackend.GPU_GLES && gpuCaps.offscreenComputeReady) {
                // Keep GLES shader ready only when applicable; spatial/temporal denoise runs on X-CPU
                activeBackend = XBackend.CPU_MULTICORE
            }

            // Request flexible YUV output for hardware decoder when supported
            inputVideoFormat.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )

            decoder = MediaCodec.createDecoderByType(inputVideoMime).apply {
                configure(inputVideoFormat, null, null, 0)
                start()
            }

            val encFormat = MediaFormat.createVideoFormat(selectedMime, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, outFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }
            encoder = MediaCodec.createEncoderByType(selectedMime).apply {
                configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            // Optional audio passthrough track setup
            var audioTrackIdx = -1
            var muxAudioTrack = -1
            var audioMaxInputSize = 128 * 1024
            audioExtractor.setDataSource(context, inputUri, null)
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val rep = fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (rep > audioMaxInputSize) audioMaxInputSize = rep.coerceAtMost(2 * 1024 * 1024)
                    }
                    audioExtractor.selectTrack(i)
                    muxAudioTrack = muxer.addTrack(fmt)
                    break
                }
            }

            val outLen = outW * outH
            prevArgb = XMemory.acquireIntArray(outLen)
            currArgb = XMemory.acquireIntArray(outLen)
            workArgb = XMemory.acquireIntArray(outLen)
            filterArgb = XMemory.acquireIntArray(outLen)
            scratchArgb = XMemory.acquireIntArray(outLen)
            if (includeFlow) {
                lumaA = XMemory.acquireByteArray(outLen)
                lumaB = XMemory.acquireByteArray(outLen)
            }
            yuvOut = XMemory.acquireByteArray(outLen * 3 / 2)

            val encInfo = MediaCodec.BufferInfo()
            val decInfo = MediaCodec.BufferInfo()
            var muxVideoTrack = -1
            var lastVideoPtsUs = -1L
            var framesWritten = 0
            var droppedFrames = 0
            var sourceFramesDecoded = 0
            var prevPtsUs = -1L
            var lastThermalLabel = "Nominal"
            var nextPtsFallbackUs = 0L
            val estimatedSourceFrames = ((durationMs / 1000.0) * effectiveSrcFps).toInt().coerceAtLeast(1)
            val estimatedTotalOut = XInterpolate.totalOutputFrameCount(estimatedSourceFrames, multiplier)
            val startNs = System.nanoTime()
            val previewFrameTarget = (estimatedSourceFrames / 2).coerceAtLeast(1)

            fun drainEncoder(endOfStream: Boolean) {
                val activeEncoder = encoder ?: return
                var eosQueued = !endOfStream
                var eosRetries = 0
                var idleOut = 0

                while (true) {
                    if (!eosQueued) {
                        val inIdx = activeEncoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val eosPts = (lastVideoPtsUs + (1_000_000L / outFps)).coerceAtLeast(0L)
                            activeEncoder.queueInputBuffer(inIdx, 0, 0, eosPts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosQueued = true
                        } else {
                            eosRetries++
                        }
                    }

                    val outIdx = activeEncoder.dequeueOutputBuffer(encInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) return
                            idleOut++
                            if ((eosQueued && idleOut >= 200) || (!eosQueued && eosRetries >= 100)) return
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxVideoTrack = muxer!!.addTrack(activeEncoder.outputFormat)
                                muxer!!.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            idleOut = 0
                            val sawEos = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            try {
                                val encoded = activeEncoder.getOutputBuffer(outIdx)
                                if (encoded != null) {
                                    if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                        encInfo.size = 0
                                    }
                                    if (encInfo.size > 0 && muxerStarted && muxVideoTrack >= 0) {
                                        val safePts = if (encInfo.presentationTimeUs < 0L) {
                                            (lastVideoPtsUs + 1L).coerceAtLeast(0L)
                                        } else if (lastVideoPtsUs >= 0L && encInfo.presentationTimeUs < lastVideoPtsUs) {
                                            lastVideoPtsUs
                                        } else {
                                            encInfo.presentationTimeUs
                                        }
                                        encInfo.presentationTimeUs = safePts
                                        lastVideoPtsUs = safePts
                                        encoded.position(encInfo.offset)
                                        encoded.limit(encInfo.offset + encInfo.size)
                                        muxer!!.writeSampleData(muxVideoTrack, encoded, encInfo)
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

            fun encodeFrame(pixels: IntArray, ptsUs: Long) {
                val activeEncoder = encoder ?: return
                XCpu.argbToNv12(pixels, outW, outH, yuvOut!!)
                var inIdx = activeEncoder.dequeueInputBuffer(10_000)
                var retries = 0
                while (inIdx < 0 && retries < 24) {
                    drainEncoder(false)
                    inIdx = activeEncoder.dequeueInputBuffer(10_000)
                    retries++
                }
                if (inIdx < 0) {
                    droppedFrames++
                    return
                }
                val buf = activeEncoder.getInputBuffer(inIdx) ?: run {
                    droppedFrames++
                    return
                }
                buf.clear()
                if (buf.remaining() < yuvOut!!.size) {
                    throw IllegalStateException("Encoder input buffer (${buf.remaining()} B) smaller than NV12 frame (${yuvOut!!.size} B).")
                }
                buf.put(yuvOut!!)
                val safePts = if (nextPtsFallbackUs > ptsUs) nextPtsFallbackUs else ptsUs.coerceAtLeast(0L)
                nextPtsFallbackUs = safePts + 1L
                activeEncoder.queueInputBuffer(inIdx, 0, yuvOut!!.size, safePts, 0)
                framesWritten++
                drainEncoder(false)
            }

            fun enhanceFrame(input: IntArray, output: IntArray, temporalPrev: IntArray?) {
                val f = config.filters
                val hasAdvancedCpuFilters =
                    f.noiseReduction != 0 || f.temporalDenoise != 0 ||
                        f.deblockArtifacts != 0 || f.grain != 0 ||
                        f.hdrToneMap != 0 || f.dehaze != 0 ||
                        f.edgeEnhance != 0 || f.texturePreserve != 0 ||
                        f.tint != 0 || f.gamma != 0 || f.vibrance != 0 ||
                        f.highlights != 0 || f.shadows != 0 ||
                        f.redGain != 0 || f.greenGain != 0 || f.blueGain != 0
                val enhancer = gpuEnhancer
                if (enhancer != null && !hasAdvancedCpuFilters) {
                    if (enhancer.process(input, f, output)) return
                    // Seamless fallback if GPU readback fails
                    activeBackend = XBackend.CPU_MULTICORE
                }
                XEnhance.applyEnhancements(input, outW, outH, f, output, scratchArgb, temporalPrev)
            }

            // Sequential hardware decode loop
            var inputDone = false
            var outputDone = false
            var hasPrev = false

            while (!outputDone) {
                if (!coroutineContext.isActive) {
                    throw IllegalStateException("Export cancelled by user.")
                }

                // Feed video decoder input buffer
                if (!inputDone) {
                    val decInIdx = decoder!!.dequeueInputBuffer(10_000)
                    if (decInIdx >= 0) {
                        val inBuf = decoder!!.getInputBuffer(decInIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val sampleSize = videoExtractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder!!.queueInputBuffer(decInIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val extractorFlags = videoExtractor.sampleFlags
                                if (MediaFlagTranslator.isEncrypted(extractorFlags)) {
                                    // Skip encrypted video samples safely instead of passing SAMPLE_FLAG_ENCRYPTED
                                    decoder!!.queueInputBuffer(decInIdx, 0, 0, 0L, 0)
                                    droppedFrames++
                                } else {
                                    val codecFlags = MediaFlagTranslator.toMediaCodecBufferFlags(extractorFlags)
                                    decoder!!.queueInputBuffer(decInIdx, 0, sampleSize, videoExtractor.sampleTime.coerceAtLeast(0L), codecFlags)
                                }
                                videoExtractor.advance()
                            }
                        }
                    }
                }

                // Drain video decoder output buffer
                val decOutIdx = decoder!!.dequeueOutputBuffer(decInfo, 10_000)
                if (decOutIdx >= 0) {
                    val sawDecEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val ptsUs = decInfo.presentationTimeUs.coerceAtLeast(0L)
                    try {
                        if (decInfo.size > 0) {
                            val decFmt = decoder!!.outputFormat
                            val decW = decFmt.getInteger(MediaFormat.KEY_WIDTH)
                            val decH = decFmt.getInteger(MediaFormat.KEY_HEIGHT)
                            if (srcArgb == null || srcArgb!!.size != decW * decH) {
                                XMemory.releaseIntArray(srcArgb)
                                srcArgb = XMemory.acquireIntArray(decW * decH)
                            }
                            val decodedOk = decodeOutputToArgb(
                                decoder = decoder!!,
                                outIdx = decOutIdx,
                                decFmt = decFmt,
                                decW = decW,
                                decH = decH,
                                target = srcArgb!!,
                                acquireY = { sz ->
                                    if (yPlaneBuf == null || yPlaneBuf!!.size < sz) {
                                        XMemory.releaseByteArray(yPlaneBuf)
                                        yPlaneBuf = XMemory.acquireByteArray(sz)
                                    }
                                    yPlaneBuf!!
                                },
                                acquireU = { sz ->
                                    if (uPlaneBuf == null || uPlaneBuf!!.size < sz) {
                                        XMemory.releaseByteArray(uPlaneBuf)
                                        uPlaneBuf = XMemory.acquireByteArray(sz)
                                    }
                                    uPlaneBuf!!
                                },
                                acquireV = { sz ->
                                    if (vPlaneBuf == null || vPlaneBuf!!.size < sz) {
                                        XMemory.releaseByteArray(vPlaneBuf)
                                        vPlaneBuf = XMemory.acquireByteArray(sz)
                                    }
                                    vPlaneBuf!!
                                }
                            )

                            if (decodedOk) {
                                XCpu.scaleArgbBilinear(srcArgb!!, decW, decH, currArgb!!, outW, outH)
                                sourceFramesDecoded++

                                if (!hasPrev) {
                                    System.arraycopy(currArgb!!, 0, prevArgb!!, 0, outLen)
                                    prevPtsUs = ptsUs
                                    hasPrev = true
                                } else {
                                    // Emit enhanced previous source frame
                                    enhanceFrame(prevArgb!!, filterArgb!!, null)
                                    encodeFrame(filterArgb!!, prevPtsUs)

                                    // Capture real before/after comparison thumbnail around midpoint
                                    if (sourceFramesDecoded == previewFrameTarget && beforePreview == null) {
                                        beforePreview = makePreviewThumbnail(prevArgb!!, outW, outH)
                                        afterPreview = makePreviewThumbnail(filterArgb!!, outW, outH)
                                    }

                                    // Synthesize exact (multiplier - 1) intermediate frames
                                    if (multiplier > 1) {
                                        val interPts = XInterpolate.computeIntermediateTimestampsUs(prevPtsUs, ptsUs, multiplier)
                                        val useFlow = config.interpolationMode == InterpolationMode.MOTION_COMPENSATED
                                        val sceneCut = if (useFlow) {
                                            XFlow.computeLuma(prevArgb!!, outW, outH, lumaA)
                                            XFlow.computeLuma(currArgb!!, outW, outH, lumaB)
                                            XFlow.isSceneCut(lumaA!!, lumaB!!)
                                        } else false
                                        val vecs = if (useFlow && !sceneCut) {
                                            XFlow.estimateBidirectionalFlow(
                                                lumaA!!, lumaB!!, outW, outH,
                                                config.blockSize, config.searchRadius, 2, flowVectors
                                            )
                                        } else emptyList()

                                        for (subIdx in interPts.indices) {
                                            if (!coroutineContext.isActive) throw IllegalStateException("Export cancelled by user.")
                                            val t = (subIdx + 1).toFloat() / multiplier.toFloat()
                                            if (useFlow) {
                                                XInterpolate.synthesizeFrame(
                                                    prevArgb!!, currArgb!!, vecs, outW, outH,
                                                    config.blockSize, t, sceneCut, workArgb
                                                )
                                            } else {
                                                XInterpolate.blendFrames(prevArgb!!, currArgb!!, t, workArgb)
                                            }
                                            enhanceFrame(workArgb!!, filterArgb!!, prevArgb)
                                            encodeFrame(filterArgb!!, interPts[subIdx])
                                        }
                                    }

                                    System.arraycopy(currArgb!!, 0, prevArgb!!, 0, outLen)
                                    prevPtsUs = ptsUs
                                }

                                // Periodic thermal governance & UI progress reporting
                                if (sourceFramesDecoded % 8 == 0) {
                                    val thermal = XThermal.read(context, config.thermalSafeGuard)
                                    lastThermalLabel = thermal.statusLabel
                                    if (thermal.shouldPause) {
                                        throw IllegalStateException("Paused safely due to critical device temperature (${thermal.batteryTempC ?: "high"} °C).")
                                    }
                                    if (thermal.throttleDelayMs > 0L) delay(thermal.throttleDelayMs)
                                }

                                val elapsedSec = (System.nanoTime() - startNs) / 1e9
                                val fps = if (elapsedSec > 0.0) ((framesWritten / elapsedSec) * 10).toInt() / 10.0 else 0.0
                                onProgress(
                                    XExportProgress(
                                        percent = ((framesWritten * 100) / estimatedTotalOut.coerceAtLeast(1)).coerceIn(0, 99),
                                        framesWritten = framesWritten,
                                        estimatedTotal = estimatedTotalOut,
                                        measuredFps = fps,
                                        droppedFrames = droppedFrames,
                                        activeBackend = activeBackend.label,
                                        thermalLabel = lastThermalLabel,
                                        memoryUsedMb = XMemory.snapshot().usedHeapMb,
                                        stageLabel = if (multiplier > 1) "X-Flow + ${multiplier}x X-Interpolate" else "X-Enhance"
                                    )
                                )
                            } else {
                                droppedFrames++
                            }
                        }
                    } finally {
                        decoder!!.releaseOutputBuffer(decOutIdx, false)
                    }
                    if (sawDecEos) outputDone = true
                }
            }

            // Flush final trailing source frame
            if (hasPrev) {
                enhanceFrame(prevArgb!!, filterArgb!!, null)
                encodeFrame(filterArgb!!, prevPtsUs)
            }

            drainEncoder(true)

            // Copy synchronized audio samples with explicit MediaFlagTranslator mapping
            if (audioTrackIdx >= 0 && muxerStarted && muxAudioTrack >= 0) {
                val audioBuf = ByteBuffer.allocate(audioMaxInputSize)
                val audioInfo = MediaCodec.BufferInfo()
                var lastAudioPtsUs = -1L
                while (true) {
                    if (!coroutineContext.isActive) throw IllegalStateException("Export cancelled by user.")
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
                    val safePts = if (lastAudioPtsUs >= 0L && sampleTimeUs < lastAudioPtsUs) lastAudioPtsUs else sampleTimeUs
                    lastAudioPtsUs = safePts
                    audioBuf.position(0)
                    audioBuf.limit(sampleSize)
                    audioInfo.offset = 0
                    audioInfo.size = sampleSize
                    audioInfo.presentationTimeUs = safePts
                    audioInfo.flags = MediaFlagTranslator.toMediaCodecBufferFlags(extractorFlags)
                    muxer.writeSampleData(muxAudioTrack, audioBuf, audioInfo)
                    audioExtractor.advance()
                }
            }

            // Finalize codecs and muxer BEFORE running X-Quality verification
            runCatching { decoder?.stop(); decoder?.release(); decoder = null }
            runCatching { encoder?.stop(); encoder?.release(); encoder = null }
            runCatching { if (muxerStarted) muxer?.stop(); muxer?.release(); muxer = null; muxerStarted = false }

            val verification = XQuality.verify(
                file = outFile,
                expectedWidth = outW,
                expectedHeight = outH,
                expectedFps = outFps,
                expectedDurationMs = durationMs,
                sourceCapturedFps = srcFps?.toDouble(),
                expectAudioTrack = audioTrackIdx >= 0
            )

            val totalSec = (System.nanoTime() - startNs) / 1e9
            val avgFps = if (totalSec > 0.0) ((framesWritten / totalSec) * 10).toInt() / 10.0 else 0.0
            val status = if (verification.overallPassed) "completed" else "verification_failed"

            Result.success(
                XExportOutcome(
                    entry = ProcessingHistoryEntry(
                        id = "xjob-${System.currentTimeMillis()}",
                        sourceName = sourceName,
                        outputUri = outFile.absolutePath,
                        status = status,
                        modeLabel = "${config.interpolationMode.label} (${multiplier}x)",
                        outputResolution = "${outW}x${outH}",
                        framesWritten = framesWritten,
                        measuredFps = avgFps,
                        timestampMs = System.currentTimeMillis(),
                        errorMessage = if (verification.overallPassed) clampedNote else "X-Quality flagged mismatch — inspect verification details.",
                        verification = verification
                    ),
                    beforePreview = beforePreview,
                    afterPreview = afterPreview,
                    usedBackend = activeBackend,
                    clampedNote = clampedNote
                )
            )
        } catch (t: Throwable) {
            if (outFile.exists()) outFile.delete()
            beforePreview?.recycle()
            afterPreview?.recycle()
            Result.failure(t)
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop(); muxer?.release() }
            runCatching { gpuEnhancer?.release() }
            XMemory.releaseIntArray(srcArgb)
            XMemory.releaseIntArray(prevArgb)
            XMemory.releaseIntArray(currArgb)
            XMemory.releaseIntArray(workArgb)
            XMemory.releaseIntArray(filterArgb)
            XMemory.releaseIntArray(scratchArgb)
            XMemory.releaseByteArray(lumaA)
            XMemory.releaseByteArray(lumaB)
            XMemory.releaseByteArray(yuvOut)
            XMemory.releaseByteArray(yPlaneBuf)
            XMemory.releaseByteArray(uPlaneBuf)
            XMemory.releaseByteArray(vPlaneBuf)
        }
    }

    private fun decodeOutputToArgb(
        decoder: MediaCodec,
        outIdx: Int,
        decFmt: MediaFormat,
        decW: Int,
        decH: Int,
        target: IntArray,
        acquireY: (Int) -> ByteArray,
        acquireU: (Int) -> ByteArray,
        acquireV: (Int) -> ByteArray
    ): Boolean {
        val img: Image? = runCatching { decoder.getOutputImage(outIdx) }.getOrNull()
        if (img != null && img.planes.size >= 3) {
            try {
                val yPlane = img.planes[0]
                val uPlane = img.planes[1]
                val vPlane = img.planes[2]
                val yLen = yPlane.buffer.remaining()
                val uLen = uPlane.buffer.remaining()
                val vLen = vPlane.buffer.remaining()
                val yb = acquireY(yLen)
                val ub = acquireU(uLen)
                val vb = acquireV(vLen)
                yPlane.buffer.get(yb, 0, yLen)
                uPlane.buffer.get(ub, 0, uLen)
                vPlane.buffer.get(vb, 0, vLen)
                XCpu.yuv420ToArgb(
                    yBytes = yb,
                    uBytes = ub,
                    vBytes = vb,
                    width = decW,
                    height = decH,
                    yRowStride = yPlane.rowStride,
                    uvRowStride = uPlane.rowStride,
                    uvPixelStride = uPlane.pixelStride,
                    outArgb = target
                )
                return true
            } finally {
                img.close()
            }
        }

        // ByteBuffer fallback for older OMX decoders that return null from getOutputImage()
        val rawBuf = runCatching { decoder.getOutputBuffer(outIdx) }.getOrNull() ?: return false
        val stride = if (decFmt.containsKey(MediaFormat.KEY_STRIDE)) decFmt.getInteger(MediaFormat.KEY_STRIDE) else decW
        val sliceH = if (decFmt.containsKey(MediaFormat.KEY_SLICE_HEIGHT)) decFmt.getInteger(MediaFormat.KEY_SLICE_HEIGHT) else decH
        val ySize = stride * sliceH
        val totalRemaining = rawBuf.remaining()
        if (totalRemaining < ySize) return false
        val yBytes = acquireY(totalRemaining)
        rawBuf.get(yBytes, 0, totalRemaining)
        val colorFmt = if (decFmt.containsKey(MediaFormat.KEY_COLOR_FORMAT)) decFmt.getInteger(MediaFormat.KEY_COLOR_FORMAT) else 0
        val isSemiPlanar = colorFmt == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
            colorFmt == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420PackedSemiPlanar
        val uvOffset = ySize.coerceAtMost(totalRemaining)
        for (j in 0 until decH) {
            val yRow = j * stride
            val uvRow = uvOffset + (j shr 1) * stride
            val dstRow = j * decW
            for (i in 0 until decW) {
                val yVal = (yBytes[(yRow + i).coerceAtMost(totalRemaining - 1)].toInt() and 0xFF) - 16
                val uIdx = if (isSemiPlanar) uvRow + (i and 1.inv()) else uvRow + (i shr 1)
                val vIdx = if (isSemiPlanar) uIdx + 1 else (uvOffset + (ySize / 4) + (j shr 1) * (stride / 2) + (i shr 1))
                val uVal = (if (uIdx in 0 until totalRemaining) yBytes[uIdx].toInt() and 0xFF else 128) - 128
                val vVal = (if (vIdx in 0 until totalRemaining) yBytes[vIdx].toInt() and 0xFF else 128) - 128
                val yScaled = 1192 * yVal.coerceAtLeast(0)
                val r = (yScaled + 1634 * vVal) shr 10
                val g = (yScaled - 833 * vVal - 400 * uVal) shr 10
                val b = (yScaled + 2066 * uVal) shr 10
                target[dstRow + i] = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
            }
        }
        return true
    }

    private fun makePreviewThumbnail(src: IntArray, w: Int, h: Int): Bitmap? = runCatching {
        val (tw, th) = AppVersionUtils.fitEvenDimensions(w, h, 180)
        val thumb = XMemory.acquireIntArray(tw * th)
        try {
            XCpu.scaleArgbBilinear(src, w, h, thumb, tw, th)
            Bitmap.createBitmap(thumb.copyOf(), tw, th, Bitmap.Config.ARGB_8888)
        } finally {
            XMemory.releaseIntArray(thumb)
        }
    }.getOrNull()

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
}
