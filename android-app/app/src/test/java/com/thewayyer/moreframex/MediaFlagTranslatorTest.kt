package com.thewayyer.moreframex

import com.thewayyer.moreframex.engine.video.MediaFlagTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies explicit MediaExtractor.SAMPLE_FLAG_* -> MediaCodec.BUFFER_FLAG_* translation
 * using the documented Android API integer constants so JVM unit tests run without stubs.
 */
class MediaFlagTranslatorTest {

    // Android SDK documented constants (API 26+)
    private val sampleFlagSync = 1
    private val sampleFlagEncrypted = 2
    private val sampleFlagPartialFrame = 4

    private val bufferFlagKeyFrame = 1
    private val bufferFlagCodecConfig = 2
    private val bufferFlagEndOfStream = 4
    private val bufferFlagPartialFrame = 8

    @Test
    fun zeroFlagsStayZero() {
        val result = MediaFlagTranslator.translateExtractorFlags(
            0, sampleFlagSync, sampleFlagPartialFrame, bufferFlagKeyFrame, bufferFlagPartialFrame
        )
        assertEquals(0, result)
    }

    @Test
    fun syncFlagMapsToKeyFrame() {
        val result = MediaFlagTranslator.translateExtractorFlags(
            sampleFlagSync, sampleFlagSync, sampleFlagPartialFrame, bufferFlagKeyFrame, bufferFlagPartialFrame
        )
        assertEquals(bufferFlagKeyFrame, result)
    }

    @Test
    fun encryptedFlagDoesNotLeakIntoCodecConfig() {
        assertTrue(MediaFlagTranslator.isEncryptedFlag(sampleFlagEncrypted, sampleFlagEncrypted))
        assertFalse(MediaFlagTranslator.isEncryptedFlag(sampleFlagSync, sampleFlagEncrypted))
        val result = MediaFlagTranslator.translateExtractorFlags(
            sampleFlagEncrypted, sampleFlagSync, sampleFlagPartialFrame, bufferFlagKeyFrame, bufferFlagPartialFrame
        )
        assertEquals(0, result and bufferFlagCodecConfig)
        assertEquals(0, result)
    }

    @Test
    fun partialFrameFlagRemapsWithoutCollidingWithEndOfStream() {
        val result = MediaFlagTranslator.translateExtractorFlags(
            sampleFlagPartialFrame, sampleFlagSync, sampleFlagPartialFrame, bufferFlagKeyFrame, bufferFlagPartialFrame
        )
        assertEquals(bufferFlagPartialFrame, result)
        assertEquals(0, result and bufferFlagEndOfStream)
    }

    @Test
    fun combinedFlagsPreserveSyncAndPartialOnly() {
        val combined = sampleFlagSync or sampleFlagEncrypted or sampleFlagPartialFrame
        val result = MediaFlagTranslator.translateExtractorFlags(
            combined, sampleFlagSync, sampleFlagPartialFrame, bufferFlagKeyFrame, bufferFlagPartialFrame
        )
        assertEquals(bufferFlagKeyFrame or bufferFlagPartialFrame, result)
        assertEquals(0, result and bufferFlagCodecConfig)
        assertEquals(0, result and bufferFlagEndOfStream)
    }
}
