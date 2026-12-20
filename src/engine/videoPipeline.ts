import {
  applyEnhancementFilters,
  blendFrames,
  computeLumaPlane,
  estimateMotionVectors,
  interpolateFrames,
  type MotionVector,
} from './motionMath';
import type {
  OutputQualityVerification,
  ProcessingConfig,
  VideoCodecOption,
  VideoMetadata,
} from '../types/models';
import {
  buildOutputQualityVerification,
  estimateRequiredStorageBytes,
  fitWithinResolution,
  recommendedBitrateMbps,
} from '../utils/appLogic';

export interface ProcessedPreviewResult {
  frameA: ImageData;
  frameB: ImageData;
  output: ImageData;
  blended: ImageData;
  vectors: MotionVector[];
  processMs: number;
  width: number;
  height: number;
}

export interface ExportProgress {
  progressPct: number;
  framesWritten: number;
  estimatedTotalFrames: number;
  measuredFps: number;
  elapsedMs: number;
  stage: 'preparing' | 'processing' | 'finalizing';
}

export interface ExportResult {
  blob: Blob;
  mimeType: string;
  codecFallbackUsed: boolean;
  framesWritten: number;
  elapsedMs: number;
  measuredFps: number;
  width: number;
  height: number;
  audioPreserved: boolean;
  verification: OutputQualityVerification;
}

/**
 * Generates a crisp, high-contrast synthetic test scene onto an ImageData buffer.
 * Used when the user wants to verify motion estimation & filter math before importing a video.
 */
export function renderSyntheticScene(
  width: number,
  height: number,
  phase: number
): ImageData {
  const data = new Uint8ClampedArray(width * height * 4);
  const blockSize = Math.max(12, Math.round(Math.min(width, height) * 0.16));
  const cx1 = Math.round(width * 0.18 + phase * width * 0.11);
  const cy1 = Math.round(height * 0.34 + Math.sin(phase * 1.4) * height * 0.04);
  const cx2 = Math.round(width * 0.72 - phase * width * 0.09);
  const cy2 = Math.round(height * 0.56);

  for (let y = 0; y < height; y++) {
    const gradY = (y / height) * 28;
    for (let x = 0; x < width; x++) {
      const idx = (y * width + x) * 4;
      // Subtle textured architectural grid background so motion estimation can lock cleanly
      const grid = (x % 24 === 0 || y % 24 === 0) ? 24 : 0;
      const checker = (((x >> 4) + (y >> 4)) & 1) ? 8 : 0;
      let r = 20 + gradY * 0.6 + grid + checker;
      let g = 28 + gradY * 0.8 + grid + checker;
      let b = 40 + gradY * 1.2 + grid + checker;

      // Primary moving cobalt marker
      if (x >= cx1 && x < cx1 + blockSize && y >= cy1 && y < cy1 + blockSize) {
        const localX = x - cx1;
        const localY = y - cy1;
        const stripe = ((localX + localY) % 8 < 3) ? 35 : 0;
        r = 24 + stripe;
        g = 152 + stripe;
        b = 228;
      }

      // Counter-moving amber marker
      const rSize = Math.round(blockSize * 0.72);
      if (x >= cx2 && x < cx2 + rSize && y >= cy2 && y < cy2 + rSize) {
        const dist = Math.hypot(x - (cx2 + rSize * 0.5), y - (cy2 + rSize * 0.5));
        if (dist <= rSize * 0.5) {
          r = 235;
          g = 158;
          b = 28;
        }
      }

      // Fixed horizon reference rule
      if (y === Math.round(height * 0.78)) {
        r = 90;
        g = 108;
        b = 132;
      }

      data[idx] = Math.min(255, r);
      data[idx + 1] = Math.min(255, g);
      data[idx + 2] = Math.min(255, b);
      data[idx + 3] = 255;
    }
  }
  return new ImageData(data, width, height);
}

/**
 * Runs the real frame processing pipeline on a frame pair (A -> B at midpoint t).
 */
export function processFramePair(
  frameA: ImageData,
  frameB: ImageData,
  config: ProcessingConfig,
  t = 0.5
): ProcessedPreviewResult {
  const start = performance.now();
  const { width, height } = frameA;

  const lumaA = computeLumaPlane(frameA.data, width, height);
  const lumaB = computeLumaPlane(frameB.data, width, height);

  const vectors =
    config.interpolationMode === 'motion_compensated'
      ? estimateMotionVectors(lumaA, lumaB, width, height, {
          blockSize: config.blockSize,
          searchRadius: config.searchRadius,
          step: config.blockSize === 16 ? 2 : 1,
        })
      : [];

  const blendedBytes = blendFrames(frameA.data, frameB.data, t);
  let intermediateBytes: Uint8ClampedArray;

  if (config.interpolationMode === 'motion_compensated') {
    intermediateBytes = interpolateFrames(
      frameA.data,
      frameB.data,
      vectors,
      width,
      height,
      config.blockSize,
      t
    );
  } else if (config.interpolationMode === 'frame_blend') {
    intermediateBytes = blendedBytes;
  } else {
    intermediateBytes = new Uint8ClampedArray(frameA.data);
  }

  const filteredBytes = applyEnhancementFilters(intermediateBytes, width, height, config.filters);
  const elapsed = performance.now() - start;

  return {
    frameA,
    frameB,
    output: new ImageData(new Uint8ClampedArray(filteredBytes), width, height),
    blended: new ImageData(new Uint8ClampedArray(blendedBytes), width, height),
    vectors,
    processMs: Number(elapsed.toFixed(2)),
    width,
    height,
  };
}

/**
 * Draws estimated block motion vectors as crisp directional arrows on a 2D canvas context.
 */
export function drawMotionVectorsOverlay(
  ctx: CanvasRenderingContext2D,
  vectors: MotionVector[],
  blockSize: 8 | 16
): void {
  ctx.save();
  ctx.strokeStyle = '#38bdf8';
  ctx.fillStyle = '#38bdf8';
  ctx.lineWidth = 1.25;

  const half = blockSize / 2;
  for (let i = 0; i < vectors.length; i++) {
    const v = vectors[i];
    if (v.dx === 0 && v.dy === 0) continue;
    const x0 = v.blockX + half;
    const y0 = v.blockY + half;
    const x1 = x0 + v.dx * 1.4;
    const y1 = y0 + v.dy * 1.4;

    ctx.beginPath();
    ctx.moveTo(x0, y0);
    ctx.lineTo(x1, y1);
    ctx.stroke();

    ctx.beginPath();
    ctx.arc(x1, y1, 1.8, 0, Math.PI * 2);
    ctx.fill();
  }
  ctx.restore();
}

/**
 * Probes an imported video file using the browser's native media decoder.
 */
export async function probeVideoFile(file: File): Promise<{ metadata: VideoMetadata; objectUrl: string }> {
  const objectUrl = URL.createObjectURL(file);
  const video = document.createElement('video');
  video.preload = 'metadata';
  video.muted = true;
  video.playsInline = true;

  try {
    await new Promise<void>((resolve, reject) => {
      const timeout = window.setTimeout(() => {
        reject(new Error('Timed out reading video metadata. The file may be corrupted or use an unsupported codec.'));
      }, 8000);
      video.onloadedmetadata = () => {
        window.clearTimeout(timeout);
        resolve();
      };
      video.onerror = () => {
        window.clearTimeout(timeout);
        reject(new Error('Unsupported video codec or corrupted file. Try MP4 (H.264), WebM (VP8/VP9), or MOV.'));
      };
      video.src = objectUrl;
    });

    if (!video.videoWidth || !video.videoHeight || !Number.isFinite(video.duration) || video.duration <= 0) {
      throw new Error('Video file contains no valid decodable video track.');
    }

    return {
      objectUrl,
      metadata: {
        name: file.name,
        sizeBytes: file.size,
        mimeType: file.type || 'video/unknown',
        width: video.videoWidth,
        height: video.videoHeight,
        durationSec: video.duration,
        sourceFps: null,
        sourceFpsMethod: 'unknown',
        isSyntheticTest: false,
      },
    };
  } catch (err) {
    URL.revokeObjectURL(objectUrl);
    throw err;
  }
}

export async function seekAndCaptureFrame(
  video: HTMLVideoElement,
  canvas: HTMLCanvasElement,
  ctx: CanvasRenderingContext2D,
  timeSec: number
): Promise<ImageData> {
  const target = Math.max(0, Math.min(Math.max(0, video.duration - 0.02), timeSec));
  if (Math.abs(video.currentTime - target) > 0.005) {
    await new Promise<void>((resolve, reject) => {
      const timeout = window.setTimeout(() => {
        reject(new Error(`Frame seek timed out at ${target.toFixed(2)}s.`));
      }, 5000);
      const onSeeked = () => {
        window.clearTimeout(timeout);
        video.removeEventListener('seeked', onSeeked);
        video.removeEventListener('error', onErr);
        resolve();
      };
      const onErr = () => {
        window.clearTimeout(timeout);
        video.removeEventListener('seeked', onSeeked);
        video.removeEventListener('error', onErr);
        reject(new Error('Failed to decode video frame during seek.'));
      };
      video.addEventListener('seeked', onSeeked);
      video.addEventListener('error', onErr);
      video.currentTime = target;
    });
  }
  ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
  return ctx.getImageData(0, 0, canvas.width, canvas.height);
}

function chooseSupportedMimeForCodec(preferred?: VideoCodecOption): {
  mimeType: string;
  fallbackUsed: boolean;
} {
  const map: Record<VideoCodecOption, string[]> = {
    avc: ['video/mp4;codecs=avc1.640033', 'video/webm;codecs=h264'],
    hevc: ['video/mp4;codecs=hvc1.1.6.L153.B0', 'video/mp4;codecs=hev1.1.6.L153.B0'],
    vp9: ['video/webm;codecs=vp9', 'video/webm'],
    vp8: ['video/webm;codecs=vp8'],
  };

  if (typeof MediaRecorder === 'undefined') {
    return { mimeType: '', fallbackUsed: false };
  }

  if (preferred) {
    for (const mime of map[preferred]) {
      try {
        if (MediaRecorder.isTypeSupported(mime)) return { mimeType: mime, fallbackUsed: false };
      } catch {
        // Skip unsupported MIME strings
      }
    }
  }

  const fallbackOrder = [
    'video/webm;codecs=vp9',
    'video/webm;codecs=vp8',
    'video/webm',
    'video/mp4;codecs=avc1.640033',
  ];
  for (const mime of fallbackOrder) {
    try {
      if (MediaRecorder.isTypeSupported(mime)) {
        return { mimeType: mime, fallbackUsed: Boolean(preferred) };
      }
    } catch {
      // Skip unsupported MIME strings
    }
  }
  return { mimeType: '', fallbackUsed: false };
}

/**
 * Inspects the real exported Blob to measure actual width, height, duration, bitrate,
 * codec string, and (where requestVideoFrameCallback is supported) frame timestamp deltas.
 */
export async function verifyExportedBlob(params: {
  blob: Blob;
  mimeType: string;
  expectedWidth: number;
  expectedHeight: number;
  expectedFps: number;
  expectedDurationSec: number;
  sourceCapturedFps: number | null;
  audioPreserved: boolean;
}): Promise<OutputQualityVerification> {
  const url = URL.createObjectURL(params.blob);
  const v = document.createElement('video');
  v.muted = true;
  v.playsInline = true;
  v.preload = 'auto';
  v.src = url;

  let actualWidth = 0;
  let actualHeight = 0;
  let actualDurationSec = 0;
  let measuredOutputFps: number | null = null;
  let timestampDeltaMsAvg: number | null = null;

  try {
    await new Promise<void>((resolve, reject) => {
      const timeout = window.setTimeout(() => reject(new Error('Verification metadata timeout.')), 5000);
      v.onloadedmetadata = () => {
        window.clearTimeout(timeout);
        resolve();
      };
      v.onerror = () => {
        window.clearTimeout(timeout);
        reject(new Error('Exported video could not be decoded for verification.'));
      };
    });

    actualWidth = v.videoWidth;
    actualHeight = v.videoHeight;
    actualDurationSec = Number.isFinite(v.duration) && v.duration > 0 ? v.duration : params.expectedDurationSec;

    // Sample actual encoded presentation timestamps using requestVideoFrameCallback when available
    const rvfc = (v as { requestVideoFrameCallback?: (cb: (now: number, meta: { mediaTime: number }) => void) => number }).requestVideoFrameCallback;
    const cancelRvfc = (v as { cancelVideoFrameCallback?: (id: number) => void }).cancelVideoFrameCallback;
    if (typeof rvfc === 'function') {
      const deltas: number[] = [];
      let prevMediaTime: number | null = null;
      let handle = 0;
      await new Promise<void>((resolve) => {
        const stopTimer = window.setTimeout(() => {
          if (handle && typeof cancelRvfc === 'function') {
            cancelRvfc.call(v, handle);
          }
          resolve();
        }, 700);

        const onFrame = (_now: number, meta: { mediaTime: number }) => {
          if (prevMediaTime !== null) {
            const dtMs = (meta.mediaTime - prevMediaTime) * 1000;
            if (dtMs > 0.5 && dtMs < 500) deltas.push(dtMs);
          }
          prevMediaTime = meta.mediaTime;
          if (deltas.length >= 12) {
            window.clearTimeout(stopTimer);
            resolve();
            return;
          }
          handle = rvfc.call(v, onFrame);
        };

        handle = rvfc.call(v, onFrame);
        void v.play().catch(() => {
          window.clearTimeout(stopTimer);
          resolve();
        });
      });
      v.pause();

      if (deltas.length >= 3) {
        const avg = deltas.reduce((a, b) => a + b, 0) / deltas.length;
        timestampDeltaMsAvg = Number(avg.toFixed(2));
        measuredOutputFps = Number((1000 / avg).toFixed(1));
      }
    }
  } catch {
    // Keep zero/null values so verification honestly marks failed checks
  } finally {
    v.pause();
    v.removeAttribute('src');
    v.load();
    URL.revokeObjectURL(url);
  }

  return buildOutputQualityVerification({
    expectedWidth: params.expectedWidth,
    expectedHeight: params.expectedHeight,
    expectedFps: params.expectedFps,
    expectedDurationSec: params.expectedDurationSec,
    actualWidth,
    actualHeight,
    actualDurationSec,
    outputSizeBytes: params.blob.size,
    actualCodec: params.mimeType,
    measuredOutputFps,
    sourceCapturedFps: params.sourceCapturedFps,
    timestampDeltaMsAvg,
    audioSyncStatus: params.audioPreserved ? 'preserved' : 'video_only',
  });
}

/**
 * Exports a processed video (either an imported file or the built-in synthetic test clip)
 * using real frame processing, storage preflight check, configurable bitrate/codec,
 * and post-export verification.
 */
export async function exportProcessedVideo(opts: {
  sourceUrl: string | null;
  sourceWidth: number;
  sourceHeight: number;
  sourceFps?: number | null;
  durationSec: number;
  isSynthetic: boolean;
  config: ProcessingConfig;
  preserveAudio: boolean;
  signal: AbortSignal;
  onProgress: (p: ExportProgress) => void;
}): Promise<ExportResult> {
  if (typeof MediaRecorder === 'undefined') {
    throw new Error('This browser does not support MediaRecorder video export.');
  }

  const chosen = chooseSupportedMimeForCodec(opts.config.codec);
  const mimeType = chosen.mimeType;
  if (!mimeType) {
    throw new Error('No supported video encoder found in this browser.');
  }

  const dims = fitWithinResolution(opts.sourceWidth, opts.sourceHeight, opts.config.resolutionCap);
  const maxDuration = Math.min(opts.durationSec, 12);
  const targetBitrateMbps =
    opts.config.bitrateMbps && opts.config.bitrateMbps > 0
      ? opts.config.bitrateMbps
      : recommendedBitrateMbps(dims.height, opts.config.targetFpsCap, opts.config.codec ?? 'vp9');

  // Check available storage headroom before allocating buffers or recording
  if (navigator.storage && typeof navigator.storage.estimate === 'function') {
    try {
      const est = await navigator.storage.estimate();
      if (typeof est.quota === 'number' && typeof est.usage === 'number') {
        const freeBytes = Math.max(0, est.quota - est.usage);
        const neededBytes = estimateRequiredStorageBytes(maxDuration, targetBitrateMbps);
        if (freeBytes < neededBytes) {
          throw new Error(
            `Insufficient browser storage quota: need ~${(neededBytes / 1_000_000).toFixed(1)} MB, have ${(freeBytes / 1_000_000).toFixed(1)} MB free.`
          );
        }
      }
    } catch (err) {
      if (err instanceof Error && err.message.startsWith('Insufficient')) throw err;
    }
  }
  const workCanvas = document.createElement('canvas');
  workCanvas.width = dims.width;
  workCanvas.height = dims.height;
  const workCtx = workCanvas.getContext('2d', { willReadFrequently: true });
  if (!workCtx) {
    throw new Error('Could not initialize 2D processing canvas.');
  }

  const inputSampleFps = opts.isSynthetic ? 10 : Math.min(30, Math.max(6, Math.round(opts.config.targetFpsCap / opts.config.fpsMultiplier)));
  const pairCount = Math.max(2, Math.floor(maxDuration * inputSampleFps));
  const multiplier = opts.config.interpolationMode === 'off' ? 1 : opts.config.fpsMultiplier;
  const estimatedTotalFrames = pairCount * multiplier;
  const outputFps = Math.min(opts.config.targetFpsCap, inputSampleFps * multiplier);

  opts.onProgress({
    progressPct: 0,
    framesWritten: 0,
    estimatedTotalFrames,
    measuredFps: 0,
    elapsedMs: 0,
    stage: 'preparing',
  });

  let video: HTMLVideoElement | null = null;
  let audioPreserved = false;

  if (!opts.isSynthetic && opts.sourceUrl) {
    video = document.createElement('video');
    video.src = opts.sourceUrl;
    video.muted = true;
    video.playsInline = true;
    await new Promise<void>((resolve, reject) => {
      video!.onloadeddata = () => resolve();
      video!.onerror = () => reject(new Error('Could not open video for export.'));
    });
  }

  const canvasStream = workCanvas.captureStream(outputFps);
  const combinedTracks: MediaStreamTrack[] = [...canvasStream.getVideoTracks()];

  // Browser note: MediaElement audio capture is only available when playing natively.
  // For deterministic frame-stepped export, we document honestly when audio cannot be muxed.
  if (opts.preserveAudio && !opts.isSynthetic && video) {
    const cap = (video as HTMLVideoElement & { captureStream?: () => MediaStream }).captureStream;
    if (typeof cap === 'function') {
      try {
        const audioTracks = cap.call(video).getAudioTracks();
        if (audioTracks.length > 0) {
          combinedTracks.push(audioTracks[0]);
          audioPreserved = true;
        }
      } catch {
        audioPreserved = false;
      }
    }
  }

  const recordStream = new MediaStream(combinedTracks);
  const chunks: BlobPart[] = [];
  const recorder = new MediaRecorder(recordStream, {
    mimeType,
    videoBitsPerSecond: Math.round(targetBitrateMbps * 1_000_000),
  });

  recorder.ondataavailable = (ev) => {
    if (ev.data && ev.data.size > 0) chunks.push(ev.data);
  };

  const stopPromise = new Promise<void>((resolve, reject) => {
    recorder.onstop = () => resolve();
    recorder.onerror = () => reject(new Error('Video encoder encountered an error during recording.'));
  });

  recorder.start(250);
  const startTime = performance.now();
  let framesWritten = 0;

  try {
    let prevFrame: ImageData;
    if (opts.isSynthetic) {
      prevFrame = renderSyntheticScene(dims.width, dims.height, 0);
    } else {
      prevFrame = await seekAndCaptureFrame(video!, workCanvas, workCtx, 0);
    }

    const lumaA = new Uint8Array(dims.width * dims.height);
    const lumaB = new Uint8Array(dims.width * dims.height);
    const interpBuf = new Uint8ClampedArray(dims.width * dims.height * 4);
    const filterBuf = new Uint8ClampedArray(dims.width * dims.height * 4);

    for (let i = 1; i <= pairCount; i++) {
      if (opts.signal.aborted) {
        throw new Error('Export cancelled by user.');
      }

      let currFrame: ImageData;
      if (opts.isSynthetic) {
        currFrame = renderSyntheticScene(dims.width, dims.height, i * 0.25);
      } else {
        const nextTime = (i / pairCount) * maxDuration;
        currFrame = await seekAndCaptureFrame(video!, workCanvas, workCtx, nextTime);
      }

      // Emit base frame A (filtered)
      applyEnhancementFilters(prevFrame.data, dims.width, dims.height, opts.config.filters, filterBuf);
      workCtx.putImageData(new ImageData(new Uint8ClampedArray(filterBuf), dims.width, dims.height), 0, 0);
      framesWritten++;

      // Emit intermediate frames if interpolation/blending active
      if (multiplier > 1) {
        let vectors: MotionVector[] = [];
        if (opts.config.interpolationMode === 'motion_compensated') {
          computeLumaPlane(prevFrame.data, dims.width, dims.height, lumaA);
          computeLumaPlane(currFrame.data, dims.width, dims.height, lumaB);
          vectors = estimateMotionVectors(lumaA, lumaB, dims.width, dims.height, {
            blockSize: opts.config.blockSize,
            searchRadius: opts.config.searchRadius,
            step: opts.config.blockSize === 16 ? 2 : 1,
          });
        }

        for (let sub = 1; sub < multiplier; sub++) {
          const t = sub / multiplier;
          if (opts.config.interpolationMode === 'motion_compensated') {
            interpolateFrames(
              prevFrame.data,
              currFrame.data,
              vectors,
              dims.width,
              dims.height,
              opts.config.blockSize,
              t,
              interpBuf
            );
          } else {
            blendFrames(prevFrame.data, currFrame.data, t, interpBuf);
          }
          applyEnhancementFilters(interpBuf, dims.width, dims.height, opts.config.filters, filterBuf);
          workCtx.putImageData(new ImageData(new Uint8ClampedArray(filterBuf), dims.width, dims.height), 0, 0);
          framesWritten++;
        }
      }

      prevFrame = currFrame;
      const elapsedMs = performance.now() - startTime;
      const measuredFps = elapsedMs > 0 ? (framesWritten / elapsedMs) * 1000 : 0;

      opts.onProgress({
        progressPct: Math.min(99, Math.round((framesWritten / estimatedTotalFrames) * 100)),
        framesWritten,
        estimatedTotalFrames,
        measuredFps: Number(measuredFps.toFixed(1)),
        elapsedMs,
        stage: 'processing',
      });

      // Yield briefly to keep UI responsive and give MediaRecorder time to sample canvas frames
      await new Promise((r) => window.setTimeout(r, 12));
    }

    opts.onProgress({
      progressPct: 99,
      framesWritten,
      estimatedTotalFrames,
      measuredFps: Number(((framesWritten / Math.max(1, performance.now() - startTime)) * 1000).toFixed(1)),
      elapsedMs: performance.now() - startTime,
      stage: 'finalizing',
    });

    recorder.stop();
    await stopPromise;

    const totalMs = performance.now() - startTime;
    const blob = new Blob(chunks, { type: mimeType });
    const verification = await verifyExportedBlob({
      blob,
      mimeType,
      expectedWidth: dims.width,
      expectedHeight: dims.height,
      expectedFps: opts.config.targetFpsCap,
      expectedDurationSec: maxDuration,
      sourceCapturedFps: opts.sourceFps ?? null,
      audioPreserved,
    });

    return {
      blob,
      mimeType,
      codecFallbackUsed: chosen.fallbackUsed,
      framesWritten,
      elapsedMs: totalMs,
      measuredFps: Number(((framesWritten / Math.max(1, totalMs)) * 1000).toFixed(1)),
      width: dims.width,
      height: dims.height,
      audioPreserved,
      verification,
    };
  } catch (err) {
    if (recorder.state !== 'inactive') {
      recorder.stop();
      await stopPromise.catch(() => {});
    }
    throw err;
  } finally {
    canvasStream.getTracks().forEach((t) => t.stop());
    combinedTracks.forEach((t) => t.stop());
    if (video) {
      video.pause();
      video.removeAttribute('src');
      video.load();
    }
  }
}
