import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Cpu,
  Download,
  Film,
  Layers,
  Play,
  RefreshCw,
  RotateCcw,
  Square,
  Upload,
  XCircle,
} from 'lucide-react';
import type {
  FilterParams,
  HardwareVideoCapabilities,
  HighSpecPreset,
  InterpolationMode,
  OutputQualityVerification,
  PerformanceProfile,
  ProcessingConfig,
  ProcessingJob,
  ResolutionCap,
  TargetFpsOption,
  VideoCodecOption,
  VideoMetadata,
} from '../types/models';
import { detectHardwareVideoCapabilities } from '../engine/capabilities';
import { measureDisplayRefreshRate } from '../engine/diagnostics';
import { NEUTRAL_FILTERS } from '../engine/motionMath';
import {
  drawMotionVectorsOverlay,
  exportProcessedVideo,
  probeVideoFile,
  processFramePair,
  renderSyntheticScene,
  seekAndCaptureFrame,
  type ExportProgress,
  type ProcessedPreviewResult,
} from '../engine/videoPipeline';
import {
  applyRedmiSafetyClamp,
  codecDisplayLabel,
  computeInterpolationMultiplier,
  estimateRequiredStorageBytes,
  evaluatePresetSupport,
  fitWithinResolution,
  formatBytes,
  formatDuration,
  HIGH_SPEC_PRESETS,
  interpolationModeLabel,
  recommendedBitrateMbps,
  resolveTargetFpsNumeric,
  summarizeFilters,
} from '../utils/appLogic';

interface VideoProcessingViewProps {
  activeProfile: PerformanceProfile;
  redmiSafeMode: boolean;
  showMotionVectorsDefault: boolean;
  preserveAudioOnExport: boolean;
  onJobRecorded: (job: ProcessingJob) => void;
}

const CODEC_OPTIONS: VideoCodecOption[] = ['avc', 'hevc', 'vp9', 'vp8'];
const TARGET_FPS_OPTIONS: TargetFpsOption[] = ['original', 24, 30, 60, 90, 120];

export function VideoProcessingView({
  activeProfile,
  redmiSafeMode,
  showMotionVectorsDefault,
  preserveAudioOnExport,
  onJobRecorded,
}: VideoProcessingViewProps) {
  const fileInputRef = useRef<HTMLInputElement>(null);
  const previewCanvasRef = useRef<HTMLCanvasElement>(null);
  const hiddenVideoRef = useRef<HTMLVideoElement>(null);
  const abortRef = useRef<AbortController | null>(null);

  const [sourceUrl, setSourceUrl] = useState<string | null>(null);
  const [metadata, setMetadata] = useState<VideoMetadata | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const [capabilities, setCapabilities] = useState<HardwareVideoCapabilities | null>(null);
  const [isProbingCaps, setIsProbingCaps] = useState(false);

  const [config, setConfig] = useState<ProcessingConfig>(() => {
    const base = applyRedmiSafetyClamp(activeProfile.config, redmiSafeMode);
    return {
      ...base,
      targetFpsOption: base.targetFpsOption ?? base.targetFpsCap,
      codec: base.codec ?? 'avc',
      bitrateMbps: base.bitrateMbps ?? recommendedBitrateMbps(base.resolutionCap, base.targetFpsCap, base.codec ?? 'avc'),
    };
  });
  const [selectedPresetId, setSelectedPresetId] = useState<string | null>(null);
  const [showVectors, setShowVectors] = useState(showMotionVectorsDefault);
  const [splitPct, setSplitPct] = useState(50);
  const [midpointT, setMidpointT] = useState(0.5);
  const [scrubTimeSec, setScrubTimeSec] = useState(0);
  const [previewInfo, setPreviewInfo] = useState<{
    processMs: number;
    vectorCount: number;
    nonZeroVectors: number;
    width: number;
    height: number;
  } | null>(null);
  const [isPreviewLoading, setIsPreviewLoading] = useState(false);

  const [exportProgress, setExportProgress] = useState<ExportProgress | null>(null);
  const [isExporting, setIsExporting] = useState(false);
  const [exportedUrl, setExportedUrl] = useState<string | null>(null);
  const [exportedName, setExportedName] = useState<string>('');
  const [exportNote, setExportNote] = useState<string | null>(null);
  const [codecFallbackWarning, setCodecFallbackWarning] = useState<string | null>(null);
  const [lastVerification, setLastVerification] = useState<OutputQualityVerification | null>(null);

  const probeCapabilities = useCallback(async () => {
    setIsProbingCaps(true);
    try {
      const hz = await measureDisplayRefreshRate(30);
      const probed = await detectHardwareVideoCapabilities(hz);
      setCapabilities(probed);
    } finally {
      setIsProbingCaps(false);
    }
  }, []);

  useEffect(() => {
    void probeCapabilities();
  }, [probeCapabilities]);

  // Sync local config when active profile or Redmi safety toggle changes
  useEffect(() => {
    const base = applyRedmiSafetyClamp(activeProfile.config, redmiSafeMode);
    const nextCodec = base.codec ?? 'avc';
    setConfig({
      ...base,
      targetFpsOption: base.targetFpsOption ?? base.targetFpsCap,
      codec: nextCodec,
      bitrateMbps: base.bitrateMbps ?? recommendedBitrateMbps(base.resolutionCap, base.targetFpsCap, nextCodec),
    });
    setSelectedPresetId(null);
  }, [activeProfile, redmiSafeMode]);

  // Clean up object URLs on unmount / replacement
  useEffect(() => {
    return () => {
      if (sourceUrl) URL.revokeObjectURL(sourceUrl);
      if (exportedUrl) URL.revokeObjectURL(exportedUrl);
      if (abortRef.current) abortRef.current.abort();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const drawSplitPreview = (result: ProcessedPreviewResult) => {
    const canvas = previewCanvasRef.current;
    if (!canvas) return;
    canvas.width = result.width;
    canvas.height = result.height;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const splitX = Math.round((splitPct / 100) * result.width);

    ctx.putImageData(result.output, 0, 0);

    if (splitX > 0) {
      ctx.putImageData(result.frameA, 0, 0, 0, 0, splitX, result.height);
    }

    if (showVectors && result.vectors.length > 0) {
      ctx.save();
      ctx.beginPath();
      ctx.rect(splitX, 0, result.width - splitX, result.height);
      ctx.clip();
      drawMotionVectorsOverlay(ctx, result.vectors, config.blockSize);
      ctx.restore();
    }

    ctx.save();
    ctx.strokeStyle = 'rgba(241, 245, 249, 0.9)';
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(splitX + 0.5, 0);
    ctx.lineTo(splitX + 0.5, result.height);
    ctx.stroke();

    ctx.font = '600 11px "IBM Plex Mono", monospace';
    ctx.fillStyle = 'rgba(15, 23, 42, 0.78)';
    if (splitX > 76) {
      ctx.fillRect(8, 8, 66, 20);
      ctx.fillStyle = '#f8fafc';
      ctx.fillText('Original', 14, 22);
    }
    if (result.width - splitX > 88) {
      ctx.fillStyle = 'rgba(15, 23, 42, 0.78)';
      ctx.fillRect(result.width - 84, 8, 76, 20);
      ctx.fillStyle = '#38bdf8';
      ctx.fillText(config.interpolationMode === 'frame_blend' ? 'Blended' : 'Processed', result.width - 78, 22);
    }
    ctx.restore();
  };

  // Recompute preview frame pair whenever source or settings change
  // Note: preview stays bounded at 1080px height max so 4K/QHD selection never freezes the main thread preview canvas
  useEffect(() => {
    if (!metadata) return;
    let cancelled = false;

    const runPreview = async () => {
      setIsPreviewLoading(true);
      setErrorMessage(null);
      try {
        const previewCap: ResolutionCap = config.resolutionCap > 720 ? 720 : config.resolutionCap;
        const dims = fitWithinResolution(metadata.width, metadata.height, previewCap);
        let frameA: ImageData;
        let frameB: ImageData;

        if (metadata.isSyntheticTest) {
          const phase = scrubTimeSec * 0.55;
          frameA = renderSyntheticScene(dims.width, dims.height, phase);
          frameB = renderSyntheticScene(dims.width, dims.height, phase + 0.14);
        } else {
          const video = hiddenVideoRef.current;
          if (!video || !sourceUrl) return;
          if (video.readyState < 2) {
            await new Promise<void>((resolve, reject) => {
              const onReady = () => {
                video.removeEventListener('loadeddata', onReady);
                video.removeEventListener('error', onErr);
                resolve();
              };
              const onErr = () => {
                video.removeEventListener('loadeddata', onReady);
                video.removeEventListener('error', onErr);
                reject(new Error('Browser failed to decode frames from this video.'));
              };
              video.addEventListener('loadeddata', onReady);
              video.addEventListener('error', onErr);
              video.load();
            });
          }
          const off = document.createElement('canvas');
          off.width = dims.width;
          off.height = dims.height;
          const offCtx = off.getContext('2d', { willReadFrequently: true });
          if (!offCtx) return;

          const frameDeltaSec = 1 / 12;
          frameA = await seekAndCaptureFrame(video, off, offCtx, scrubTimeSec);
          frameB = await seekAndCaptureFrame(video, off, offCtx, scrubTimeSec + frameDeltaSec);
        }

        if (cancelled) return;
        const result = processFramePair(frameA, frameB, config, midpointT);
        drawSplitPreview(result);
        setPreviewInfo({
          processMs: result.processMs,
          vectorCount: result.vectors.length,
          nonZeroVectors: result.vectors.filter((v) => v.dx !== 0 || v.dy !== 0).length,
          width: result.width,
          height: result.height,
        });
      } catch (err) {
        if (!cancelled) {
          setErrorMessage(err instanceof Error ? err.message : 'Unable to process preview frame.');
        }
      } finally {
        if (!cancelled) setIsPreviewLoading(false);
      }
    };

    const timer = window.setTimeout(runPreview, 40);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [metadata, sourceUrl, config, midpointT, scrubTimeSec, showVectors, splitPct]);

  const handleLoadFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setErrorMessage(null);
    setExportNote(null);
    setCodecFallbackWarning(null);
    setLastVerification(null);
    if (exportedUrl) {
      URL.revokeObjectURL(exportedUrl);
      setExportedUrl(null);
    }
    try {
      const probed = await probeVideoFile(file);
      if (sourceUrl) URL.revokeObjectURL(sourceUrl);
      setSourceUrl(probed.objectUrl);
      setMetadata(probed.metadata);
      setScrubTimeSec(Math.min(0.5, probed.metadata.durationSec * 0.1));
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Failed to load video file.';
      setErrorMessage(msg);
      onJobRecorded({
        id: `job-${Date.now()}`,
        videoName: file.name,
        createdAt: new Date().toISOString(),
        status: 'failed',
        mode: config.interpolationMode,
        inputResolution: 'Unknown',
        outputResolution: `${config.resolutionCap}p cap`,
        fpsMultiplier: config.fpsMultiplier,
        outputFpsTarget: config.targetFpsCap,
        measuredProcessingFps: 0,
        framesWritten: 0,
        durationSec: 0,
        elapsedMs: 0,
        outputSizeBytes: 0,
        outputMimeType: 'none',
        profileName: activeProfile.name,
        filtersSummary: summarizeFilters(config.filters),
        errorMessage: msg,
      });
    } finally {
      e.target.value = '';
    }
  };

  const handleLoadSyntheticTest = () => {
    if (sourceUrl) {
      URL.revokeObjectURL(sourceUrl);
      setSourceUrl(null);
    }
    if (exportedUrl) {
      URL.revokeObjectURL(exportedUrl);
      setExportedUrl(null);
    }
    setErrorMessage(null);
    setExportNote(null);
    setCodecFallbackWarning(null);
    setLastVerification(null);
    setScrubTimeSec(0);
    setMetadata({
      name: 'Synthetic Moving Geometry Test (Not a Camera Clip)',
      sizeBytes: 0,
      mimeType: 'procedural/canvas',
      width: 640,
      height: 360,
      durationSec: 3.0,
      sourceFps: 10,
      sourceFpsMethod: 'synthetic',
      isSyntheticTest: true,
    });
  };

  const handleFilterChange = <K extends keyof FilterParams>(key: K, value: number) => {
    setConfig((prev) => ({
      ...prev,
      filters: { ...prev.filters, [key]: value },
    }));
  };

  const handleTargetFpsOptionChange = (option: TargetFpsOption) => {
    const resolvedNumeric = resolveTargetFpsNumeric(
      metadata?.sourceFps ?? null,
      option,
      redmiSafeMode ? 30 : 60
    );
    const clampedCap = Math.min(redmiSafeMode ? 30 : 120, Math.max(24, resolvedNumeric));
    const normalizedCap: 24 | 30 | 60 | 90 | 120 =
      clampedCap >= 105 ? 120 : clampedCap >= 75 ? 90 : clampedCap >= 45 ? 60 : clampedCap >= 27 ? 30 : 24;
    const mult = computeInterpolationMultiplier(metadata?.sourceFps ?? null, option);

    setSelectedPresetId(null);
    setConfig((prev) => {
      const codec = prev.codec ?? 'avc';
      return {
        ...prev,
        targetFpsOption: option,
        targetFpsCap: normalizedCap,
        fpsMultiplier: redmiSafeMode && mult > 2 ? 2 : mult,
        bitrateMbps: recommendedBitrateMbps(prev.resolutionCap, normalizedCap, codec),
      };
    });
  };

  const handleApplyHighSpecPreset = (preset: HighSpecPreset, selectedCodec: VideoCodecOption | null) => {
    const codec = selectedCodec ?? preset.recommendedCodec;
    const mult = computeInterpolationMultiplier(metadata?.sourceFps ?? null, preset.targetFps);
    setSelectedPresetId(preset.id);
    setConfig((prev) => ({
      ...prev,
      interpolationMode: 'motion_compensated',
      resolutionCap: preset.resolutionCap,
      targetFpsOption: preset.targetFps,
      targetFpsCap: preset.targetFps,
      fpsMultiplier: mult,
      codec,
      bitrateMbps: preset.recommendedBitrateMbps,
      blockSize: preset.resolutionCap >= 1440 ? 16 : 8,
      searchRadius: preset.resolutionCap >= 1440 ? 8 : 12,
      thermalSafeGuard: false,
    }));
  };

  const handleExport = async () => {
    if (!metadata || isExporting) return;
    setErrorMessage(null);
    setExportNote(null);
    setCodecFallbackWarning(null);
    setLastVerification(null);
    if (exportedUrl) {
      URL.revokeObjectURL(exportedUrl);
      setExportedUrl(null);
    }

    const controller = new AbortController();
    abortRef.current = controller;
    setIsExporting(true);
    setExportProgress({
      progressPct: 0,
      framesWritten: 0,
      estimatedTotalFrames: 0,
      measuredFps: 0,
      elapsedMs: 0,
      stage: 'preparing',
    });

    try {
      const result = await exportProcessedVideo({
        sourceUrl,
        sourceWidth: metadata.width,
        sourceHeight: metadata.height,
        sourceFps: metadata.sourceFps,
        durationSec: metadata.durationSec,
        isSynthetic: metadata.isSyntheticTest,
        config,
        preserveAudio: preserveAudioOnExport,
        signal: controller.signal,
        onProgress: setExportProgress,
      });

      const outUrl = URL.createObjectURL(result.blob);
      const ext = result.mimeType.includes('mp4') ? 'mp4' : 'webm';
      const base = metadata.name.replace(/\.[^/.]+$/, '').replace(/[^a-zA-Z0-9_-]+/g, '_');
      const fileName = `${base || 'moreframex'}_${result.width}x${result.height}_${config.targetFpsCap}fps.${ext}`;
      setExportedUrl(outUrl);
      setExportedName(fileName);
      setLastVerification(result.verification);

      if (result.codecFallbackUsed) {
        setCodecFallbackWarning(
          `Requested ${codecDisplayLabel(config.codec ?? 'avc')} is unavailable in this browser MediaRecorder. Fell back to ${result.mimeType}.`
        );
      }

      setExportNote(
        result.verification.overallPassed
          ? `Verified export: ${result.width}×${result.height} (${result.framesWritten} frames written, ${result.measuredFps} fps processing throughput).`
          : `Export completed, but final quality verification did NOT pass all checks for ${result.width}×${result.height} @ ${config.targetFpsCap} fps. Inspect the table below before claiming target output.`
      );

      onJobRecorded({
        id: `job-${Date.now()}`,
        videoName: metadata.name,
        createdAt: new Date().toISOString(),
        status: 'completed',
        mode: config.interpolationMode,
        inputResolution: `${metadata.width}×${metadata.height}`,
        outputResolution: `${result.width}×${result.height}`,
        fpsMultiplier: config.interpolationMode === 'off' ? 1 : config.fpsMultiplier,
        outputFpsTarget: config.targetFpsCap,
        sourceFps: metadata.sourceFps,
        measuredProcessingFps: result.measuredFps,
        framesWritten: result.framesWritten,
        durationSec: Math.min(metadata.durationSec, 12),
        elapsedMs: Math.round(result.elapsedMs),
        outputSizeBytes: result.blob.size,
        outputMimeType: result.mimeType,
        profileName: selectedPresetId
          ? HIGH_SPEC_PRESETS.find((p) => p.id === selectedPresetId)?.name ?? activeProfile.name
          : activeProfile.name,
        filtersSummary: summarizeFilters(config.filters),
        verification: result.verification,
      });
    } catch (err) {
      const isCancelled = controller.signal.aborted;
      const msg = err instanceof Error ? err.message : 'Export failed.';
      setErrorMessage(msg);
      onJobRecorded({
        id: `job-${Date.now()}`,
        videoName: metadata.name,
        createdAt: new Date().toISOString(),
        status: isCancelled ? 'cancelled' : 'failed',
        mode: config.interpolationMode,
        inputResolution: `${metadata.width}×${metadata.height}`,
        outputResolution: `${config.resolutionCap}p cap`,
        fpsMultiplier: config.fpsMultiplier,
        outputFpsTarget: config.targetFpsCap,
        sourceFps: metadata.sourceFps,
        measuredProcessingFps: exportProgress?.measuredFps ?? 0,
        framesWritten: exportProgress?.framesWritten ?? 0,
        durationSec: Math.min(metadata.durationSec, 12),
        elapsedMs: Math.round(exportProgress?.elapsedMs ?? 0),
        outputSizeBytes: 0,
        outputMimeType: 'none',
        profileName: activeProfile.name,
        filtersSummary: summarizeFilters(config.filters),
        errorMessage: msg,
      });
    } finally {
      setIsExporting(false);
      abortRef.current = null;
    }
  };

  const handleCancelExport = () => {
    abortRef.current?.abort();
  };

  const presetEvaluations = useMemo(
    () =>
      HIGH_SPEC_PRESETS.map((preset) => ({
        preset,
        evalResult: evaluatePresetSupport(preset, capabilities, redmiSafeMode),
      })),
    [capabilities, redmiSafeMode]
  );

  const selectedCodec: VideoCodecOption = config.codec ?? 'avc';
  const currentBitrateMbps =
    config.bitrateMbps ?? recommendedBitrateMbps(config.resolutionCap, config.targetFpsCap, selectedCodec);
  const recBitrateMbps = recommendedBitrateMbps(config.resolutionCap, config.targetFpsCap, selectedCodec);
  const estDurationForStorage = metadata ? Math.min(metadata.durationSec, 12) : 12;
  const estStorageBytes = estimateRequiredStorageBytes(estDurationForStorage, currentBitrateMbps);
  const hasStorageWarning =
    capabilities?.availableStorageBytes !== null &&
    capabilities?.availableStorageBytes !== undefined &&
    capabilities.availableStorageBytes < estStorageBytes;

  const outputDims = metadata ? fitWithinResolution(metadata.width, metadata.height, config.resolutionCap) : null;
  const targetOption: TargetFpsOption = config.targetFpsOption ?? config.targetFpsCap;
  const capturedFpsDisplay = metadata?.sourceFps ? `${metadata.sourceFps} fps` : 'Unknown (source)';

  return (
    <div className="space-y-6">
      <input
        ref={fileInputRef}
        type="file"
        accept="video/*"
        className="hidden"
        onChange={handleLoadFile}
        aria-label="Import video file"
      />
      {sourceUrl && (
        <video
          ref={hiddenVideoRef}
          src={sourceUrl}
          muted
          playsInline
          preload="auto"
          className="hidden"
        />
      )}

      {/* Top source actions */}
      <section className="flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-0.5">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Video Frame Interpolation & Enhancement
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Motion-compensated SAD interpolation (up to 4K UHD / 120 FPS where encoder-supported) or linear frame blending fallback.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="inline-flex items-center gap-2 rounded-md bg-sky-600 px-4 py-2 text-sm font-medium text-white hover:bg-sky-700 transition-colors whitespace-nowrap cursor-pointer"
          >
            <Upload className="h-4 w-4" aria-hidden="true" />
            <span>Import Video</span>
          </button>
          <button
            type="button"
            onClick={handleLoadSyntheticTest}
            className="inline-flex items-center gap-2 rounded-md border border-slate-300 dark:border-slate-700 px-3.5 py-2 text-sm font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors whitespace-nowrap cursor-pointer"
          >
            <Layers className="h-4 w-4" aria-hidden="true" />
            <span>Load Motion Test Scene</span>
          </button>
        </div>
      </section>

      {errorMessage && (
        <div
          role="alert"
          className="rounded-md border border-red-300 dark:border-red-900/70 bg-red-50 dark:bg-red-950/40 px-4 py-3 text-sm text-red-800 dark:text-red-300"
        >
          {errorMessage}
        </div>
      )}

      {/* Hardware Encoder Capability Detection */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-4 space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Cpu className="h-4 w-4 text-sky-600 dark:text-sky-400" aria-hidden="true" />
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Hardware Encoder & Pipeline Capabilities
            </h3>
          </div>
          <button
            type="button"
            onClick={() => void probeCapabilities()}
            disabled={isProbingCaps}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-2.5 py-1 text-xs font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-60 cursor-pointer"
          >
            <RefreshCw className={`h-3 w-3 ${isProbingCaps ? 'animate-spin' : ''}`} aria-hidden="true" />
            <span>Re-probe</span>
          </button>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-6 gap-3 text-xs pt-2 border-t border-slate-100 dark:border-slate-800/70">
          <div>
            <span className="text-slate-500 dark:text-slate-400 block">Max Encoder Res</span>
            <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
              {capabilities ? `${capabilities.maxSupportedWidth}×${capabilities.maxSupportedHeight}` : 'Probing...'}
            </span>
          </div>
          <div>
            <span className="text-slate-500 dark:text-slate-400 block">Max Encoder FPS</span>
            <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
              {capabilities ? `${capabilities.maxSupportedFps} fps` : 'Probing...'}
            </span>
          </div>
          <div>
            <span className="text-slate-500 dark:text-slate-400 block">Measured Display</span>
            <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
              {capabilities?.displayHz ? `${capabilities.displayHz} Hz` : 'Unknown'}
            </span>
          </div>
          <div>
            <span className="text-slate-500 dark:text-slate-400 block">RAM / CPU</span>
            <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
              {capabilities?.deviceRamGb ? `${capabilities.deviceRamGb} GB` : 'N/A'} · {capabilities?.cpuCores ?? '?'} cores
            </span>
          </div>
          <div>
            <span className="text-slate-500 dark:text-slate-400 block">Free Storage Quota</span>
            <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
              {capabilities?.availableStorageBytes != null ? formatBytes(capabilities.availableStorageBytes) : 'Unavailable'}
            </span>
          </div>
          <div>
            <span className="text-slate-500 dark:text-slate-400 block">WebCodecs / Thermal</span>
            <span className="font-mono text-slate-900 dark:text-slate-100">
              {capabilities ? (capabilities.webCodecsAvailable ? 'API Ready' : 'No API') : '...'} · {capabilities?.thermalStatus ?? 'N/A'}
            </span>
          </div>
        </div>

        {capabilities && (
          <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100 dark:border-slate-800/70 text-[11px] text-slate-500 dark:text-slate-400">
            <div className="flex flex-wrap gap-x-4 gap-y-1 font-mono">
              {capabilities.codecs.map((c) => (
                <span key={c.codec} className="text-slate-700 dark:text-slate-300">
                  {c.label}:{' '}
                  <span
                    className={
                      c.mediaRecorderSupported
                        ? 'text-emerald-700 dark:text-emerald-400'
                        : 'text-slate-400 dark:text-slate-500'
                    }
                  >
                    {c.mediaRecorderSupported ? 'REC' : '—'}
                  </span>
                  {capabilities.webCodecsAvailable && (
                    <span className="text-slate-500 dark:text-slate-400">
                      {' '}
                      (4K60:{c.webCodecs4k60Supported ? 'Y' : 'N'} 4K120:{c.webCodecs4k120Supported ? 'Y' : 'N'} HW:{c.hardwareAccelerated ? 'Y' : 'N'})
                    </span>
                  )}
                </span>
              ))}
            </div>
            <span className="truncate max-w-xs" title={capabilities.gpuRenderer ?? undefined}>
              GPU: {capabilities.gpuRenderer ?? 'Unavailable in browser'}
            </span>
          </div>
        )}
        <p className="text-[11px] text-slate-500 dark:text-slate-400">
          Do not assume a 120 Hz display: playback rate is separate from encoded frame rate. Android uses <span className="font-mono">MediaCodecList</span> and <span className="font-mono">VideoCapabilities</span> natively.
        </p>
      </section>

      {/* 7 High-Spec Processing Presets */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-4 space-y-3">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <div>
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              High-Spec Processing Presets (1080p / 2K / 4K · up to 120 FPS)
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Presets are gated by probed encoder limits and Redmi Y1 Safe Mode. Offline/slow presets run non-real-time CPU synthesis.
            </p>
          </div>
          {redmiSafeMode && (
            <span className="text-xs font-medium text-amber-700 dark:text-amber-400">
              Redmi Y1 Safe Mode active (disable in Settings to unlock 1080p–4K probing)
            </span>
          )}
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5">
          {presetEvaluations.map(({ preset, evalResult }) => {
            const isSelected = selectedPresetId === preset.id;
            const disabled = evalResult.status === 'unsupported';
            return (
              <button
                key={preset.id}
                type="button"
                disabled={disabled}
                onClick={() => handleApplyHighSpecPreset(preset, evalResult.selectedCodec)}
                className={`text-left rounded-md border p-3 transition-colors flex flex-col justify-between gap-2 ${
                  disabled
                    ? 'border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-900/40 opacity-65 cursor-not-allowed'
                    : isSelected
                    ? 'border-sky-600 dark:border-sky-500 bg-sky-50/60 dark:bg-sky-950/25 cursor-pointer'
                    : 'border-slate-200 dark:border-slate-800 hover:border-slate-400 dark:hover:border-slate-600 cursor-pointer'
                }`}
              >
                <div className="space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                      {preset.name}
                    </span>
                    <span
                      className={`text-[10px] font-mono uppercase tracking-wide ${
                        evalResult.status === 'supported'
                          ? 'text-emerald-700 dark:text-emerald-400'
                          : evalResult.status === 'offline_slow'
                          ? 'text-amber-700 dark:text-amber-400'
                          : 'text-red-700 dark:text-red-400'
                      }`}
                    >
                      {evalResult.status === 'supported'
                        ? 'Supported'
                        : evalResult.status === 'offline_slow'
                        ? 'Offline·Slow'
                        : 'Unsupported'}
                    </span>
                  </div>
                  <p className="font-mono text-[11px] tabular-nums text-slate-600 dark:text-slate-400">
                    {preset.targetWidth}×{preset.targetHeight} · {preset.targetFps} fps · {preset.recommendedBitrateMbps} Mbps
                  </p>
                </div>
                <p className="text-[11px] leading-snug text-slate-500 dark:text-slate-400">
                  {evalResult.reason}
                </p>
              </button>
            );
          })}
        </div>
      </section>

      {/* Main workspace split */}
      <div className="grid grid-cols-1 xl:grid-cols-3 gap-6 items-start">
        {/* Preview Canvas */}
        <div className="xl:col-span-2 space-y-4">
          <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] overflow-hidden">
            {!metadata ? (
              <div className="flex flex-col items-center justify-center px-6 py-20 text-center space-y-4">
                <Film className="h-10 w-10 text-slate-400" aria-hidden="true" />
                <div className="space-y-1 max-w-md">
                  <p className="text-sm font-medium text-slate-900 dark:text-slate-100">
                    No video loaded
                  </p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                    Select a local MP4/WebM/MOV file using your system file picker, or load the synthetic moving-geometry test scene to inspect real motion vectors and filter math.
                  </p>
                </div>
                <div className="flex flex-wrap justify-center gap-2">
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    className="rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
                  >
                    Choose Video File
                  </button>
                  <button
                    type="button"
                    onClick={handleLoadSyntheticTest}
                    className="rounded-md border border-slate-300 dark:border-slate-700 px-4 py-2 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                  >
                    Load Test Scene
                  </button>
                </div>
              </div>
            ) : (
              <div>
                <div className="relative bg-slate-950 flex items-center justify-center min-h-[240px]">
                  <canvas
                    ref={previewCanvasRef}
                    data-testid="video-preview-canvas"
                    className="w-full h-auto max-h-[360px] object-contain"
                  />
                  {isPreviewLoading && (
                    <div className="absolute inset-0 bg-slate-950/35 flex items-center justify-center text-xs font-mono text-white">
                      Processing frame...
                    </div>
                  )}
                </div>

                {/* Preview interactive controls */}
                <div className="p-4 border-t border-slate-200 dark:border-slate-800 space-y-3">
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <label className="block space-y-1.5 text-xs">
                      <span className="flex justify-between text-slate-600 dark:text-slate-400">
                        <span>Split Compare (Original / Output)</span>
                        <span className="font-mono tabular-nums">{splitPct}%</span>
                      </span>
                      <input
                        type="range"
                        min={0}
                        max={100}
                        value={splitPct}
                        onChange={(e) => setSplitPct(Number(e.target.value))}
                        className="fx-slider w-full"
                      />
                    </label>
                    <label className="block space-y-1.5 text-xs">
                      <span className="flex justify-between text-slate-600 dark:text-slate-400">
                        <span>Interpolation Midpoint (t)</span>
                        <span className="font-mono tabular-nums">{midpointT.toFixed(2)}</span>
                      </span>
                      <input
                        type="range"
                        min={0}
                        max={1}
                        step={0.05}
                        value={midpointT}
                        onChange={(e) => setMidpointT(Number(e.target.value))}
                        className="fx-slider w-full"
                      />
                    </label>
                  </div>

                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 items-end">
                    <label className="block space-y-1.5 text-xs">
                      <span className="flex justify-between text-slate-600 dark:text-slate-400">
                        <span>Timeline Position</span>
                        <span className="font-mono tabular-nums">
                          {scrubTimeSec.toFixed(2)}s / {metadata.durationSec.toFixed(2)}s
                        </span>
                      </span>
                      <input
                        type="range"
                        min={0}
                        max={Math.max(0.1, metadata.durationSec - 0.15)}
                        step={0.05}
                        value={scrubTimeSec}
                        onChange={(e) => setScrubTimeSec(Number(e.target.value))}
                        className="fx-slider w-full"
                      />
                    </label>

                    <div className="flex items-center justify-between sm:justify-end gap-4 text-xs">
                      <label className="inline-flex items-center gap-2 text-slate-700 dark:text-slate-300 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={showVectors}
                          onChange={(e) => setShowVectors(e.target.checked)}
                          className="h-4 w-4 rounded border-slate-300 text-sky-600"
                        />
                        <span>Show motion vectors</span>
                      </label>
                    </div>
                  </div>
                </div>
              </div>
            )}
          </div>

          {/* Metadata & export status bar */}
          {metadata && (
            <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-4 space-y-3">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <p className="text-sm font-medium text-slate-900 dark:text-slate-100 truncate">
                  {metadata.name}
                </p>
                <span className="font-mono text-xs text-slate-500 dark:text-slate-400">
                  {metadata.mimeType}
                </span>
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 text-xs pt-2 border-t border-slate-100 dark:border-slate-800/70">
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Input Resolution</span>
                  <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                    {metadata.width}×{metadata.height}
                  </span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Output Target</span>
                  <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                    {outputDims ? `${outputDims.width}×${outputDims.height}` : '—'}
                  </span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Source → Target FPS</span>
                  <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                    {capturedFpsDisplay} → {config.targetFpsCap} fps
                  </span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Duration / Size</span>
                  <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                    {formatDuration(metadata.durationSec)} · {metadata.isSyntheticTest ? 'Procedural' : formatBytes(metadata.sizeBytes)}
                  </span>
                </div>
                <div>
                  <span className="text-slate-500 dark:text-slate-400 block">Preview Timing</span>
                  <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                    {previewInfo ? `${previewInfo.processMs} ms (${previewInfo.nonZeroVectors} vec)` : '—'}
                  </span>
                </div>
              </div>
            </div>
          )}

          {/* Export progress & output */}
          {metadata && (
            <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-4 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="text-xs text-slate-600 dark:text-slate-400 space-y-0.5">
                  <p>
                    Est. storage ({estDurationForStorage.toFixed(1)}s @ {currentBitrateMbps} Mbps + 25% headroom):{' '}
                    <span className={`font-mono tabular-nums ${hasStorageWarning ? 'text-red-700 dark:text-red-400' : 'text-slate-900 dark:text-slate-100'}`}>
                      {formatBytes(estStorageBytes)}
                    </span>
                  </p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">
                    Browser export caps at 12s to avoid tab OOM. Native Android processes full clips in the background via MediaCodec foreground service.
                  </p>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  {isExporting ? (
                    <button
                      type="button"
                      onClick={handleCancelExport}
                      className="inline-flex items-center gap-2 rounded-md border border-red-300 dark:border-red-800 bg-red-50 dark:bg-red-950/40 px-4 py-2 text-xs font-medium text-red-700 dark:text-red-300 cursor-pointer"
                    >
                      <Square className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Cancel Export</span>
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={handleExport}
                      className="inline-flex items-center gap-2 rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
                    >
                      <Play className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Export Processed Video</span>
                    </button>
                  )}
                </div>
              </div>

              {exportProgress && isExporting && (
                <div className="space-y-1.5">
                  <div className="h-2 w-full rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
                    <div
                      className="h-full bg-sky-600 dark:bg-sky-400 transition-[width] duration-150"
                      style={{ width: `${exportProgress.progressPct}%` }}
                    />
                  </div>
                  <div className="flex flex-wrap justify-between gap-2 text-xs font-mono tabular-nums text-slate-600 dark:text-slate-400">
                    <span>
                      {exportProgress.stage} · {exportProgress.framesWritten}/{exportProgress.estimatedTotalFrames} frames
                    </span>
                    <span>
                      {exportProgress.progressPct}% · {exportProgress.measuredFps} fps
                    </span>
                  </div>
                </div>
              )}

              {codecFallbackWarning && (
                <div className="flex items-start gap-2 rounded-md border border-amber-300 dark:border-amber-800/70 bg-amber-50 dark:bg-amber-950/30 px-3 py-2 text-xs text-amber-800 dark:text-amber-300">
                  <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" aria-hidden="true" />
                  <span>{codecFallbackWarning}</span>
                </div>
              )}

              {exportNote && (
                <p
                  className={`text-xs ${
                    lastVerification?.overallPassed
                      ? 'text-emerald-700 dark:text-emerald-400'
                      : 'text-amber-700 dark:text-amber-400'
                  }`}
                >
                  {exportNote}
                </p>
              )}

              {exportedUrl && (
                <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100 dark:border-slate-800/70">
                  <span className="font-mono text-xs text-slate-700 dark:text-slate-300 truncate">
                    {exportedName}
                  </span>
                  <a
                    href={exportedUrl}
                    download={exportedName}
                    className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-1.5 text-xs font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800"
                  >
                    <Download className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Download Export</span>
                  </a>
                </div>
              )}
            </div>
          )}

          {/* Final Output Quality Verification Table */}
          {lastVerification && (
            <section
              data-testid="output-verification-panel"
              className={`rounded-lg border p-4 space-y-3 bg-white dark:bg-[#111822] ${
                lastVerification.overallPassed
                  ? 'border-emerald-300 dark:border-emerald-800/80'
                  : 'border-amber-300 dark:border-amber-800/80'
              }`}
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  {lastVerification.overallPassed ? (
                    <CheckCircle2 className="h-4 w-4 text-emerald-600 dark:text-emerald-400" aria-hidden="true" />
                  ) : (
                    <XCircle className="h-4 w-4 text-amber-600 dark:text-amber-400" aria-hidden="true" />
                  )}
                  <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                    Final Output Quality Verification
                  </h3>
                </div>
                <span
                  className={`text-xs font-mono font-medium ${
                    lastVerification.overallPassed
                      ? 'text-emerald-700 dark:text-emerald-400'
                      : 'text-amber-700 dark:text-amber-400'
                  }`}
                >
                  {lastVerification.overallPassed ? 'ALL CHECKS PASSED' : 'VERIFICATION INCOMPLETE / FAILED'}
                </span>
              </div>

              <div className="text-[11px] text-slate-500 dark:text-slate-400 font-mono">
                Captured source FPS: {lastVerification.sourceCapturedFps ?? 'Unknown'} · Generated target FPS: {lastVerification.generatedFrameRateTarget} · Measured encoded FPS: {lastVerification.measuredOutputFps ?? 'Unverified'}
              </div>

              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-200 dark:border-slate-800 text-slate-500 dark:text-slate-400">
                    <tr>
                      <th className="py-2 pr-3 font-medium">Check</th>
                      <th className="py-2 pr-3 font-medium">Expected</th>
                      <th className="py-2 pr-3 font-medium">Actual Inspected</th>
                      <th className="py-2 text-right font-medium">Result</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
                    {lastVerification.checks.map((chk) => (
                      <tr key={chk.label}>
                        <td className="py-2 pr-3 text-slate-900 dark:text-slate-100 font-medium">
                          {chk.label}
                          {chk.note && (
                            <p className="text-[11px] font-normal text-slate-500 dark:text-slate-400 mt-0.5">
                              {chk.note}
                            </p>
                          )}
                        </td>
                        <td className="py-2 pr-3 font-mono tabular-nums text-slate-600 dark:text-slate-400">
                          {chk.expected}
                        </td>
                        <td className="py-2 pr-3 font-mono tabular-nums text-slate-900 dark:text-slate-100">
                          {chk.actual}
                        </td>
                        <td className="py-2 text-right font-mono font-medium">
                          <span
                            className={
                              chk.passed
                                ? 'text-emerald-700 dark:text-emerald-400'
                                : 'text-red-700 dark:text-red-400'
                            }
                          >
                            {chk.passed ? 'PASS' : 'FAIL'}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          )}
        </div>

        {/* Processing parameters panel */}
        <aside className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-5">
          <div className="space-y-1">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Engine Settings
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {selectedPresetId
                ? `Preset: ${HIGH_SPEC_PRESETS.find((p) => p.id === selectedPresetId)?.name}`
                : `Profile: ${activeProfile.name}`}
              {redmiSafeMode ? ' · Redmi Y1 cap active' : ''}
            </p>
          </div>

          {/* Interpolation Mode */}
          <div className="space-y-2">
            <label htmlFor="interp-mode" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
              Frame Synthesis Method
            </label>
            <select
              id="interp-mode"
              value={config.interpolationMode}
              onChange={(e) =>
                setConfig((prev) => ({
                  ...prev,
                  interpolationMode: e.target.value as InterpolationMode,
                }))
              }
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
            >
              <option value="motion_compensated">Motion-Compensated Interpolation (SAD)</option>
              <option value="frame_blend">Frame Blending Fallback (Not Interpolation)</option>
              <option value="off">Off (Enhancement Filters Only)</option>
            </select>
            <p className="text-[11px] text-slate-500 dark:text-slate-400">
              {interpolationModeLabel(config.interpolationMode)}
              {config.interpolationMode === 'frame_blend'
                ? ' averages adjacent frames linearly — fast, but produces motion ghosting.'
                : config.interpolationMode === 'motion_compensated'
                ? ' estimates block displacement vectors and warps pixels bidirectionally (never frame duplication).'
                : ' leaves temporal cadence unchanged.'}
            </p>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <label htmlFor="res-cap" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Output Resolution
              </label>
              <select
                id="res-cap"
                value={config.resolutionCap}
                onChange={(e) => {
                  const next = Number(e.target.value) as ResolutionCap;
                  setSelectedPresetId(null);
                  setConfig((prev) => {
                    const capped = redmiSafeMode && next > 480 ? 480 : next;
                    return {
                      ...prev,
                      resolutionCap: capped,
                      bitrateMbps: recommendedBitrateMbps(capped, prev.targetFpsCap, prev.codec ?? 'avc'),
                    };
                  });
                }}
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value={360}>360p (Safe)</option>
                <option value={480}>480p (SD)</option>
                <option value={720} disabled={redmiSafeMode}>720p HD{redmiSafeMode ? ' (Cap)' : ''}</option>
                <option value={1080} disabled={redmiSafeMode}>1080p Full HD{redmiSafeMode ? ' (Cap)' : ''}</option>
                <option value={1440} disabled={redmiSafeMode}>1440p QHD{redmiSafeMode ? ' (Cap)' : ''}</option>
                <option value={2160} disabled={redmiSafeMode}>2160p 4K UHD{redmiSafeMode ? ' (Cap)' : ''}</option>
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="target-fps" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Target Frame Rate
              </label>
              <select
                id="target-fps"
                value={String(targetOption)}
                onChange={(e) => {
                  const raw = e.target.value;
                  const parsed: TargetFpsOption = raw === 'original' ? 'original' : (Number(raw) as 24 | 30 | 60 | 90 | 120);
                  handleTargetFpsOptionChange(parsed);
                }}
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
              >
                {TARGET_FPS_OPTIONS.map((opt) => {
                  const blocked = typeof opt === 'number' && redmiSafeMode && opt > 30;
                  return (
                    <option key={String(opt)} value={String(opt)} disabled={blocked}>
                      {opt === 'original' ? 'Original FPS' : `${opt} FPS${blocked ? ' (Cap)' : ''}`}
                    </option>
                  );
                })}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div className="space-y-1.5">
              <label htmlFor="fps-mult" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Frame Multiplier
              </label>
              <select
                id="fps-mult"
                value={config.fpsMultiplier}
                onChange={(e) => {
                  setSelectedPresetId(null);
                  setConfig((prev) => ({
                    ...prev,
                    fpsMultiplier: Number(e.target.value) as 1 | 2 | 3 | 4,
                  }));
                }}
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value={1}>1× (Pass-through)</option>
                <option value={2}>2× (Double FPS)</option>
                <option value={3} disabled={redmiSafeMode}>3× (Triple FPS){redmiSafeMode ? ' (Cap)' : ''}</option>
                <option value={4} disabled={redmiSafeMode}>4× (Quadruple FPS){redmiSafeMode ? ' (Cap)' : ''}</option>
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="video-codec" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Output Codec
              </label>
              <select
                id="video-codec"
                value={selectedCodec}
                onChange={(e) => {
                  const nextCodec = e.target.value as VideoCodecOption;
                  setSelectedPresetId(null);
                  setConfig((prev) => ({
                    ...prev,
                    codec: nextCodec,
                    bitrateMbps: recommendedBitrateMbps(prev.resolutionCap, prev.targetFpsCap, nextCodec),
                  }));
                }}
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
              >
                {CODEC_OPTIONS.map((c) => {
                  const info = capabilities?.codecs.find((item) => item.codec === c);
                  const suffix = info ? (info.mediaRecorderSupported ? ' (Rec)' : ' (Fallback)') : '';
                  return (
                    <option key={c} value={c}>
                      {codecDisplayLabel(c)}{suffix}
                    </option>
                  );
                })}
              </select>
            </div>
          </div>

          <div className="space-y-1.5">
            <div className="flex items-center justify-between text-xs">
              <label htmlFor="bitrate-slider" className="font-medium text-slate-700 dark:text-slate-300">
                Output Bitrate
              </label>
              <div className="flex items-center gap-2">
                <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                  {currentBitrateMbps} Mbps
                </span>
                <button
                  type="button"
                  onClick={() => setConfig((prev) => ({ ...prev, bitrateMbps: recBitrateMbps }))}
                  className="text-[11px] font-medium text-sky-700 dark:text-sky-400 hover:underline cursor-pointer"
                >
                  Rec {recBitrateMbps}M
                </button>
              </div>
            </div>
            <input
              id="bitrate-slider"
              type="range"
              min={1}
              max={120}
              step={1}
              value={currentBitrateMbps}
              onChange={(e) => {
                setSelectedPresetId(null);
                setConfig((prev) => ({ ...prev, bitrateMbps: Number(e.target.value) }));
              }}
              className="fx-slider w-full"
            />
          </div>

          {config.interpolationMode === 'motion_compensated' && (
            <div className="grid grid-cols-2 gap-3 pt-1">
              <div className="space-y-1.5">
                <label htmlFor="block-size" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                  Block Size
                </label>
                <select
                  id="block-size"
                  value={config.blockSize}
                  onChange={(e) =>
                    setConfig((prev) => ({ ...prev, blockSize: Number(e.target.value) as 8 | 16 }))
                  }
                  disabled={redmiSafeMode}
                  className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100 disabled:opacity-60"
                >
                  <option value={16}>16×16 (Faster)</option>
                  <option value={8}>8×8 (Finer)</option>
                </select>
              </div>
              <div className="space-y-1.5">
                <label htmlFor="search-radius" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                  Search Radius
                </label>
                <select
                  id="search-radius"
                  value={config.searchRadius}
                  onChange={(e) =>
                    setConfig((prev) => ({ ...prev, searchRadius: Number(e.target.value) as 4 | 8 | 12 }))
                  }
                  className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2.5 py-1.5 text-xs text-slate-900 dark:text-slate-100"
                >
                  <option value={4}>±4 px</option>
                  <option value={8}>±8 px</option>
                  <option value={12} disabled={redmiSafeMode}>±12 px{redmiSafeMode ? ' (Cap)' : ''}</option>
                </select>
              </div>
            </div>
          )}

          {/* Enhancement Filters */}
          <div className="pt-4 border-t border-slate-100 dark:border-slate-800/70 space-y-3">
            <div className="flex items-center justify-between">
              <h4 className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                Enhancement Filters
              </h4>
              <button
                type="button"
                onClick={() => setConfig((prev) => ({ ...prev, filters: { ...NEUTRAL_FILTERS } }))}
                className="inline-flex items-center gap-1 text-[11px] font-medium text-sky-700 dark:text-sky-400 hover:underline cursor-pointer"
              >
                <RotateCcw className="h-3 w-3" aria-hidden="true" />
                <span>Reset</span>
              </button>
            </div>

            {[
              { key: 'brightness' as const, label: 'Brightness', min: -100, max: 100, suffix: '' },
              { key: 'contrast' as const, label: 'Contrast', min: -100, max: 100, suffix: '' },
              { key: 'saturation' as const, label: 'Saturation', min: -100, max: 100, suffix: '' },
              { key: 'sharpness' as const, label: 'Sharpness (Unsharp Mask)', min: 0, max: 100, suffix: '%' },
              {
                key: 'noiseReduction' as const,
                label: 'Noise Reduction (Spatial)',
                min: 0,
                max: redmiSafeMode ? 30 : 100,
                suffix: '%',
              },
            ].map((ctrl) => (
              <label key={ctrl.key} className="block space-y-1 text-xs">
                <span className="flex justify-between text-slate-600 dark:text-slate-400">
                  <span>{ctrl.label}</span>
                  <span className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                    {config.filters[ctrl.key] > 0 && ctrl.min < 0 ? '+' : ''}
                    {config.filters[ctrl.key]}
                    {ctrl.suffix}
                  </span>
                </span>
                <input
                  type="range"
                  min={ctrl.min}
                  max={ctrl.max}
                  value={config.filters[ctrl.key]}
                  onChange={(e) => handleFilterChange(ctrl.key, Number(e.target.value))}
                  className="fx-slider w-full"
                />
              </label>
            ))}
          </div>
        </aside>
      </div>
    </div>
  );
}
