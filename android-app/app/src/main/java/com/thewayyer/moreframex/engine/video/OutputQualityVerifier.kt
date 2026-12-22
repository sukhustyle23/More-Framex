package com.thewayyer.moreframex.engine.video

import com.thewayyer.moreframex.domain.OutputQualityVerification
import com.thewayyer.moreframex.engine.xengine.XQuality
import java.io.File

/** Compatibility facade delegating to X-Quality. */
object OutputQualityVerifier {
    fun verify(
        file: File,
        expectedWidth: Int,
        expectedHeight: Int,
        expectedFps: Int,
        expectedDurationMs: Long,
        sourceCapturedFps: Double?,
        expectAudioTrack: Boolean
    ): OutputQualityVerification = XQuality.verify(
        file = file,
        expectedWidth = expectedWidth,
        expectedHeight = expectedHeight,
        expectedFps = expectedFps,
        expectedDurationMs = expectedDurationMs,
        sourceCapturedFps = sourceCapturedFps,
        expectAudioTrack = expectAudioTrack
    )
}
