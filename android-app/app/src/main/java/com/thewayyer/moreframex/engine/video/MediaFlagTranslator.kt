package com.thewayyer.moreframex.engine.video

import android.media.MediaCodec
import android.media.MediaExtractor

/**
 * Translates MediaExtractor sample flags into valid MediaCodec buffer flags.
 *
 * Raw bitmasks must never be copied directly from MediaExtractor.getSampleFlags()
 * into MediaCodec.BufferInfo.flags because their bit meanings collide:
 * - MediaExtractor.SAMPLE_FLAG_ENCRYPTED (2) != MediaCodec.BUFFER_FLAG_CODEC_CONFIG (2)
 * - MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME (4) != MediaCodec.BUFFER_FLAG_END_OF_STREAM (4)
 */
object MediaFlagTranslator {

    fun isEncrypted(extractorSampleFlags: Int): Boolean =
        isEncryptedFlag(extractorSampleFlags, MediaExtractor.SAMPLE_FLAG_ENCRYPTED)

    fun isEncryptedFlag(extractorSampleFlags: Int, extractorEncryptedFlag: Int): Boolean =
        (extractorSampleFlags and extractorEncryptedFlag) != 0

    /**
     * Converts MediaExtractor.SAMPLE_FLAG_* values into MediaCodec.BUFFER_FLAG_*.
     * Compatible with minSdk 26 (API 26+).
     */
    fun toMediaCodecBufferFlags(extractorSampleFlags: Int): Int {
        var codecFlags = 0
        if ((extractorSampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((extractorSampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return codecFlags
    }

    /**
     * Pure bit-mapping helper for JVM unit testing without Android framework stubs.
     */
    fun translateExtractorFlags(
        extractorSampleFlags: Int,
        extractorSyncFlag: Int,
        extractorPartialFlag: Int,
        codecKeyFrameFlag: Int,
        codecPartialFlag: Int
    ): Int {
        var codecFlags = 0
        if ((extractorSampleFlags and extractorSyncFlag) != 0) {
            codecFlags = codecFlags or codecKeyFrameFlag
        }
        if ((extractorSampleFlags and extractorPartialFlag) != 0) {
            codecFlags = codecFlags or codecPartialFlag
        }
        return codecFlags
    }
}
