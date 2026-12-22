import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Check,
  ChevronsRight,
  Download,
  Play,
  RotateCcw,
  Settings,
  Sparkles,
  Upload,
  XCircle,
} from 'lucide-react';
import {
  exportProcessedVideo,
  probeVideoFile,
  processFramePair,
  renderSyntheticScene,
  type ExportProgress,
} from '../../engine/videoPipeline';
import type {
  FilterParams,
  ProcessingConfig,
  ProcessingJob,
  ResolutionCap,
  VideoCodecOption,
  VideoMetadata,
} from '../../types/models';
import {
  estimateRequiredStorageBytes,
  fitWithinResolution,
  formatBytes,
  recommendedBitrateMbps,
  summarizeFilters,
} from '../../utils/appLogic';
import { MotionHeatmapCanvas, ScreenHeader, SplitCompareBox, StatusPill } from './XVisuals';

export type ProcessSubView = 'video' | 'interpolation' | 'enhancement';

function ImageDataCanvas({
  data,
  className = 'h-full w-full object-cover',
}: {
  data: ImageData | null;
  className?: string;
}) {
  const ref = useRef<HTMLCanvasElement | null>(null);
  useEffect(() => {
    const c = ref.current;
    if (!c || !data) return;
    c.width = data.width;
    c.height = data.height;
    const ctx = c.getContext('2d');
    if (ctx) ctx.putImageData(data, 0, 0);
  }, [data]);
  return <canvas ref={ref} className={className} />;
}

export function VideoProcessScreen({
  config,
  onUpdateConfig,
  onBack,
  onOpenSettings,
  onOpenInterpolation,
  onOpenEnhancement,
  onJobComplete,
  profileName,
  preserveAudio,
}: {
  config: ProcessingConfig;
  onUpdateConfig: (next: ProcessingConfig) => void;
  onBack: () => void;
  onOpenSettings: () => void;
  onOpenInterpolation: () => void;
  onOpenEnhancement: () => void;
  onJobComplete: (job: ProcessingJob) => void;
  profileName: string;
  preserveAudio: boolean;
}) {
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [videoFile, setVideoFile] = useState<File | null>(null);
  const [objectUrl, setObjectUrl] = useState<string | null>(null);
  const [meta, setMeta] = useState<VideoMetadata | null>(null);
  const [enhanceEnabled, setEnhanceEnabled] = useState(true);
  const [processing, setProcessing] = useState(false);
  const [progress, setProgress] = useState<ExportProgress | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [downloadUrl, setDownloadUrl] = useState<string | null>(null);
  const [downloadName, setDownloadName] = useState<string>('MoreFrameX_output.webm');
  const abortRef = useRef<AbortController | null>(null);

  useEffect(() => {
    return () => {
      if (objectUrl) URL.revokeObjectURL(objectUrl);
      if (downloadUrl) URL.revokeObjectURL(downloadUrl);
    };
  }, [objectUrl, downloadUrl]);

  const handleFile = async (file: File) => {
    setError(null);
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    try {
      const probed = await probeVideoFile(file);
      setVideoFile(file);
      setObjectUrl(probed.objectUrl);
      setMeta(probed.metadata);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unable to read video file.');
    }
  };

  const outDims = meta
    ? fitWithinResolution(meta.width, meta.height, config.resolutionCap)
    : fitWithinResolution(1920, 1080, config.resolutionCap);
  const origFps = meta?.sourceFps ?? 30;
  const targetFps = Math.min(120, Math.round(origFps * config.fpsMultiplier));
  const estBitrate =
    config.bitrateMbps && config.bitrateMbps > 0
      ? config.bitrateMbps
      : recommendedBitrateMbps(outDims.height, targetFps, config.codec ?? 'avc');
  const estBytes = estimateRequiredStorageBytes(meta?.durationSec ?? 12, estBitrate);

  const runExport = async () => {
    setError(null);
    if (downloadUrl) {
      URL.revokeObjectURL(downloadUrl);
      setDownloadUrl(null);
    }
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setProcessing(true);
    setProgress({
      progressPct: 2,
      framesWritten: 0,
      estimatedTotalFrames: 60,
      measuredFps: 0,
      elapsedMs: 0,
      stage: 'preparing',
    });

    const effectiveConfig: ProcessingConfig = enhanceEnabled
      ? config
      : {
          ...config,
          filters: { brightness: 0, contrast: 0, saturation: 0, sharpness: 0, noiseReduction: 0 },
        };

    try {
      const result = await exportProcessedVideo({
        sourceUrl: objectUrl,
        sourceWidth: meta?.width ?? 640,
        sourceHeight: meta?.height ?? 360,
        sourceFps: meta?.sourceFps ?? 30,
        durationSec: meta?.durationSec ?? 2.5,
        isSynthetic: !objectUrl,
        config: effectiveConfig,
        preserveAudio,
        signal: ctrl.signal,
        onProgress: (p) => setProgress(p),
      });
      const outUrl = URL.createObjectURL(result.blob);
      const ext = result.mimeType.includes('mp4') ? 'mp4' : 'webm';
      const fileName = `MoreFrameX_${outDims.height}p_${config.fpsMultiplier}x.${ext}`;
      setDownloadUrl(outUrl);
      setDownloadName(fileName);

      onJobComplete({
        id: `job-${Date.now()}`,
        videoName: videoFile?.name ?? 'Synthetic_Demo_Scene.mp4',
        createdAt: new Date().toISOString(),
        status: 'completed',
        mode: effectiveConfig.interpolationMode,
        inputResolution: meta ? `${meta.width}×${meta.height}` : '640×360',
        outputResolution: `${result.width}×${result.height}`,
        fpsMultiplier: config.fpsMultiplier,
        outputFpsTarget: targetFps,
        sourceFps: meta?.sourceFps ?? 30,
        measuredProcessingFps: result.measuredFps,
        framesWritten: result.framesWritten,
        durationSec: meta?.durationSec ?? 2.5,
        elapsedMs: result.elapsedMs,
        outputSizeBytes: result.blob.size,
        outputMimeType: result.mimeType,
        profileName,
        filtersSummary: summarizeFilters(effectiveConfig.filters),
        verification: result.verification,
      });
    } catch (err) {
      const cancelled = ctrl.signal.aborted || (err instanceof Error && /cancel|abort/i.test(err.message));
      if (!cancelled) setError(err instanceof Error ? err.message : 'Export failed.');
    } finally {
      setProcessing(false);
      abortRef.current = null;
    }
  };

  return (
    <div className="flex flex-col">
      <ScreenHeader
        title="Video Processing"
        onBack={onBack}
        right={
          <button
            type="button"
            onClick={onOpenSettings}
            aria-label="Settings"
            className="flex h-8 w-8 items-center justify-center rounded-xl border border-blue-500/25 bg-slate-900/70 text-cyan-200"
          >
            <Settings className="h-4 w-4" />
          </button>
        }
      />

      <div className="space-y-4 px-4 py-4">
        <input
          ref={fileInputRef}
          type="file"
          accept="video/*"
          className="hidden"
          onChange={(e) => {
            const f = e.target.files?.[0];
            if (f) void handleFile(f);
          }}
        />

        {/* Video Preview Card */}
        <button
          type="button"
          onClick={() => fileInputRef.current?.click()}
          className="group relative block h-44 w-full overflow-hidden rounded-2xl border border-cyan-400/35 bg-[#060c1d]"
        >
          {objectUrl ? (
            <video src={objectUrl} muted playsInline className="h-full w-full object-cover" />
          ) : (
            <img
              src="/assets/xengine/illust_enhancement_split.webp"
              alt="Select video"
              className="h-full w-full object-cover opacity-85 transition group-hover:scale-105"
            />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[#040712]/80 via-black/15 to-transparent" />
          <span className="absolute left-1/2 top-1/2 flex h-12 w-12 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full border border-white/70 bg-black/55 text-white shadow-[0_0_24px_rgba(0,229,255,0.5)] backdrop-blur">
            {objectUrl ? <Play className="h-5 w-5 fill-current ml-0.5" /> : <Upload className="h-5 w-5" />}
          </span>
          <span className="absolute bottom-2.5 left-3 right-3 truncate text-left text-[11px] font-semibold text-white">
            {videoFile ? videoFile.name : 'Tap to import video (or run synthetic test scene)'}
          </span>
        </button>

        {/* Resolution / Original FPS Bar */}
        <div className="grid grid-cols-2 gap-3 rounded-2xl border border-blue-500/25 bg-[#0a132a]/90 p-3 text-center">
          <div className="border-r border-blue-500/20 pr-2">
            <div className="text-[16px] font-extrabold tabular-nums text-white">{config.resolutionCap}p</div>
            <div className="text-[10px] text-slate-400">Resolution</div>
            <div className="mt-1.5 flex justify-center gap-1">
              {([720, 1080, 1440, 2160] as ResolutionCap[]).map((r) => (
                <button
                  key={r}
                  type="button"
                  onClick={() => onUpdateConfig({ ...config, resolutionCap: r })}
                  className={`rounded-md px-1.5 py-0.5 text-[9px] font-bold ${
                    config.resolutionCap === r ? 'bg-cyan-500/25 text-cyan-200 ring-1 ring-cyan-400/50' : 'text-slate-400 hover:text-white'
                  }`}
                >
                  {r === 2160 ? '4K' : `${r}`}
                </button>
              ))}
            </div>
          </div>
          <div>
            <div className="text-[16px] font-extrabold tabular-nums text-white">{Math.round(origFps)} FPS</div>
            <div className="text-[10px] text-slate-400">Original → {targetFps} Target</div>
            <button
              type="button"
              onClick={onOpenInterpolation}
              className="mt-1.5 text-[10px] font-semibold text-cyan-300 hover:underline"
            >
              Inspect Motion ›
            </button>
          </div>
        </div>

        {/* Frame Generation Segmented 2x / 3x / 4x */}
        <div className="space-y-2">
          <div className="text-[12px] font-bold text-slate-200">Frame Generation</div>
          <div className="grid grid-cols-3 gap-2">
            {([2, 3, 4] as const).map((m) => (
              <button
                key={m}
                type="button"
                onClick={() =>
                  onUpdateConfig({
                    ...config,
                    fpsMultiplier: m,
                    targetFpsCap: Math.min(120, Math.max(60, m * 30)) as 60 | 90 | 120,
                  })
                }
                className={`rounded-xl py-2.5 text-[13px] font-extrabold transition ${
                  config.fpsMultiplier === m
                    ? 'mfx-tab-active text-white ring-1 ring-cyan-300/60'
                    : 'border border-blue-500/30 bg-[#0b142d] text-slate-300 hover:border-cyan-400/40'
                }`}
              >
                {m}×
              </button>
            ))}
          </div>
        </div>

        {/* Enhancement Toggle & Inline Sliders */}
        <div className="mfx-glass space-y-3 rounded-2xl p-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-cyan-300" />
              <span className="text-[13px] font-bold text-white">Enhancement</span>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={onOpenEnhancement}
                className="text-[10px] font-semibold text-cyan-300 hover:underline"
              >
                Full Studio ›
              </button>
              <button
                type="button"
                role="switch"
                aria-checked={enhanceEnabled}
                onClick={() => setEnhanceEnabled(!enhanceEnabled)}
                className={`h-6 w-11 rounded-full p-0.5 transition ${enhanceEnabled ? 'bg-blue-500 shadow-[0_0_12px_rgba(41,121,255,0.6)]' : 'bg-slate-700'}`}
              >
                <span className={`block h-5 w-5 rounded-full bg-white transition ${enhanceEnabled ? 'translate-x-5' : ''}`} />
              </button>
            </div>
          </div>

          <div className={enhanceEnabled ? 'space-y-3' : 'space-y-3 opacity-40 pointer-events-none'}>
            <SliderRow
              label="Sharpness"
              value={config.filters.sharpness}
              min={0}
              max={100}
              onChange={(v) => onUpdateConfig({ ...config, filters: { ...config.filters, sharpness: v } })}
            />
            <SliderRow
              label="Denoise"
              value={config.filters.noiseReduction}
              min={0}
              max={100}
              onChange={(v) => onUpdateConfig({ ...config, filters: { ...config.filters, noiseReduction: v } })}
            />
            <SliderRow
              label="Brightness"
              value={config.filters.brightness}
              min={-50}
              max={50}
              display={`${config.filters.brightness + 50}%`}
              onChange={(v) => onUpdateConfig({ ...config, filters: { ...config.filters, brightness: v } })}
            />
          </div>
        </div>

        {/* Codec & Estimated Size */}
        <div className="mfx-glass flex items-center justify-between gap-3 rounded-2xl p-3.5">
          <span className="text-[12px] font-bold text-slate-200">Codec</span>
          <select
            aria-label="Select codec"
            value={config.codec ?? 'avc'}
            onChange={(e) => onUpdateConfig({ ...config, codec: e.target.value as VideoCodecOption })}
            className="rounded-xl border border-blue-400/35 bg-[#070e21] px-3 py-1.5 text-[12px] font-semibold text-white outline-none focus:border-cyan-400"
          >
            <option value="avc">H.264 (Best Quality)</option>
            <option value="hevc">H.265 / HEVC</option>
            <option value="vp9">VP9 (Web Optimized)</option>
            <option value="vp8">VP8 (Compatible)</option>
          </select>
        </div>

        <div className="text-center text-[11px] font-medium text-slate-400">
          Estimated Size: <span className="font-bold text-cyan-300">~{formatBytes(estBytes)}</span> · {outDims.width}×{outDims.height} @ {estBitrate} Mbps
        </div>

        {error && (
          <div className="rounded-xl border border-rose-500/40 bg-rose-500/15 px-3 py-2 text-[11px] text-rose-200">
            {error}
          </div>
        )}

        {processing && progress ? (
          <div className="mfx-glass space-y-2.5 rounded-2xl p-4">
            <div className="flex items-center justify-between text-[12px]">
              <span className="font-bold capitalize text-white">{progress.stage}...</span>
              <span className="font-extrabold tabular-nums text-cyan-300">{progress.progressPct}%</span>
            </div>
            <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-800">
              <div
                className="mfx-cta h-full rounded-full transition-all"
                style={{ width: `${Math.max(4, progress.progressPct)}%` }}
              />
            </div>
            <div className="flex items-center justify-between text-[10px] text-slate-400">
              <span>{progress.framesWritten} frames · {progress.measuredFps.toFixed(1)} FPS</span>
              <button
                type="button"
                onClick={() => abortRef.current?.abort()}
                className="inline-flex items-center gap-1 font-bold text-rose-300 hover:underline"
              >
                <XCircle className="h-3.5 w-3.5" /> Cancel
              </button>
            </div>
          </div>
        ) : (
          <button
            type="button"
            onClick={() => void runExport()}
            className="mfx-cta flex w-full items-center justify-center gap-2 rounded-full py-3.5 text-[15px] font-bold text-white transition"
          >
            <span>Start Processing</span>
            <ChevronsRight className="h-4 w-4" />
          </button>
        )}

        {downloadUrl && (
          <a
            href={downloadUrl}
            download={downloadName}
            className="flex w-full items-center justify-center gap-2 rounded-full border border-emerald-400/50 bg-emerald-500/15 py-3 text-[13px] font-bold text-emerald-300 hover:bg-emerald-500/25"
          >
            <Download className="h-4 w-4" />
            Download {downloadName}
          </a>
        )}
      </div>
    </div>
  );
}

export function FrameInterpolationScreen({
  config,
  onUpdateConfig,
  onBack,
  onStartVideo,
}: {
  config: ProcessingConfig;
  onUpdateConfig: (next: ProcessingConfig) => void;
  onBack: () => void;
  onStartVideo: () => void;
}) {
  const result = useMemo(() => {
    const a = renderSyntheticScene(320, 180, 0);
    const b = renderSyntheticScene(320, 180, 0.35);
    return processFramePair(a, b, { ...config, interpolationMode: 'motion_compensated' }, 0.5);
  }, [config.blockSize, config.searchRadius, config.filters]);

  const [sampleProgress, setSampleProgress] = useState(68);
  useEffect(() => {
    setSampleProgress(config.fpsMultiplier === 2 ? 84 : config.fpsMultiplier === 3 ? 68 : 52);
  }, [config.fpsMultiplier]);

  return (
    <div className="flex flex-col">
      <ScreenHeader title="Frame Interpolation" onBack={onBack} />
      <div className="space-y-4 px-4 py-4">
        <SplitCompareBox
          leftLabel="Original"
          rightLabel="Generated"
          heightClass="h-48"
          beforeContent={<ImageDataCanvas data={result.frameA} />}
          afterContent={<ImageDataCanvas data={result.output} />}
        />

        <div className="grid grid-cols-3 gap-2">
          {([2, 3, 4] as const).map((m) => (
            <button
              key={m}
              type="button"
              onClick={() => onUpdateConfig({ ...config, fpsMultiplier: m })}
              className={`rounded-xl py-2.5 text-[13px] font-extrabold transition ${
                config.fpsMultiplier === m
                  ? 'mfx-tab-active text-white ring-1 ring-cyan-300/60'
                  : 'border border-blue-500/30 bg-[#0b142d] text-slate-300'
              }`}
            >
              {m}×
            </button>
          ))}
        </div>

        <div className="mfx-glass space-y-2.5 rounded-2xl p-3.5">
          <div className="flex items-center justify-between">
            <span className="text-[12px] font-bold text-white">Motion Estimation</span>
            <span className="text-[10px] font-semibold text-cyan-300">
              {result.vectors.length} vectors · {result.processMs} ms
            </span>
          </div>
          <MotionHeatmapCanvas
            vectors={result.vectors}
            width={result.width}
            height={result.height}
            blockSize={config.blockSize}
          />
          <div className="flex items-center gap-2 pt-1">
            {([8, 16] as const).map((bs) => (
              <button
                key={bs}
                type="button"
                onClick={() => onUpdateConfig({ ...config, blockSize: bs })}
                className={`rounded-lg px-2.5 py-1 text-[10px] font-bold ${
                  config.blockSize === bs ? 'bg-violet-500/30 text-violet-200 ring-1 ring-violet-400/50' : 'bg-slate-900/70 text-slate-400'
                }`}
              >
                {bs}×{bs} Block
              </button>
            ))}
            {([4, 8, 12] as const).map((sr) => (
              <button
                key={sr}
                type="button"
                onClick={() => onUpdateConfig({ ...config, searchRadius: sr })}
                className={`rounded-lg px-2.5 py-1 text-[10px] font-bold ${
                  config.searchRadius === sr ? 'bg-cyan-500/25 text-cyan-200 ring-1 ring-cyan-400/50' : 'bg-slate-900/70 text-slate-400'
                }`}
              >
                r={sr}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-1.5">
          <div className="flex justify-between text-[11px] font-semibold">
            <span className="text-slate-300">X-Interpolate Synthesis Load</span>
            <span className="tabular-nums text-cyan-300">{sampleProgress}%</span>
          </div>
          <div className="h-2.5 overflow-hidden rounded-full bg-slate-800">
            <div className="mfx-cta h-full rounded-full" style={{ width: `${sampleProgress}%` }} />
          </div>
        </div>

        <div className="flex items-center justify-between rounded-2xl border border-emerald-400/35 bg-emerald-500/12 px-3.5 py-2.5">
          <StatusPill label="X-Interpolate Engine Ready" tone="green" />
          <button type="button" onClick={onStartVideo} className="text-[11px] font-bold text-cyan-300 hover:underline">
            Process Video ›
          </button>
        </div>
      </div>
    </div>
  );
}

export function VideoEnhancementScreen({
  config,
  onUpdateConfig,
  onBack,
  onApplied,
}: {
  config: ProcessingConfig;
  onUpdateConfig: (next: ProcessingConfig) => void;
  onBack: () => void;
  onApplied: () => void;
}) {
  const [warmth, setWarmth] = useState(20);
  const f = config.filters;

  const setFilter = <K extends keyof FilterParams>(key: K, value: FilterParams[K]) => {
    onUpdateConfig({ ...config, filters: { ...f, [key]: value } });
  };

  // Real live CSS preview filter matching user's exact slider values
  const previewFilter = `brightness(${(1 + f.brightness / 100).toFixed(2)}) contrast(${(1 + f.contrast / 100).toFixed(2)}) saturate(${(1 + f.saturation / 100).toFixed(2)}) sepia(${(warmth / 260).toFixed(2)})`;

  return (
    <div className="flex flex-col">
      <ScreenHeader title="Video Enhancement" onBack={onBack} />
      <div className="space-y-4 px-4 py-4">
        <SplitCompareBox
          leftLabel="Before"
          rightLabel="After"
          heightClass="h-48"
          beforeContent={
            <img
              src="/assets/xengine/illust_enhancement_split.webp"
              alt="Before enhancement"
              className="h-full w-full object-cover brightness-90 contrast-90 saturate-75"
            />
          }
          afterContent={
            <img
              src="/assets/xengine/illust_enhancement_split.webp"
              alt="After enhancement"
              className="h-full w-full object-cover transition-[filter] duration-150"
              style={{ filter: previewFilter }}
            />
          }
        />

        <div className="mfx-glass space-y-3 rounded-2xl p-4">
          <SliderRow label="Brightness" value={f.brightness} min={-50} max={50} display={`${f.brightness + 50}%`} onChange={(v) => setFilter('brightness', v)} />
          <SliderRow label="Contrast" value={f.contrast} min={-50} max={50} display={`${f.contrast + 50}%`} onChange={(v) => setFilter('contrast', v)} />
          <SliderRow label="Saturation" value={f.saturation} min={-50} max={50} display={`${f.saturation + 50}%`} onChange={(v) => setFilter('saturation', v)} />
          <SliderRow label="Sharpness" value={f.sharpness} min={0} max={100} onChange={(v) => setFilter('sharpness', v)} />
          <SliderRow label="Denoise" value={f.noiseReduction} min={0} max={100} onChange={(v) => setFilter('noiseReduction', v)} />
          <SliderRow label="Warmth" value={warmth} min={0} max={100} onChange={setWarmth} />
        </div>

        <div className="grid grid-cols-2 gap-3">
          <button
            type="button"
            onClick={() => {
              onUpdateConfig({
                ...config,
                filters: { brightness: 0, contrast: 0, saturation: 0, sharpness: 0, noiseReduction: 0 },
              });
              setWarmth(0);
            }}
            className="flex items-center justify-center gap-2 rounded-full border border-blue-400/35 bg-[#0c1630] py-3 text-[13px] font-bold text-slate-200 hover:border-cyan-400/50"
          >
            <RotateCcw className="h-4 w-4" />
            Reset
          </button>
          <button
            type="button"
            onClick={onApplied}
            className="mfx-cta flex items-center justify-center gap-2 rounded-full py-3 text-[13px] font-bold text-white"
          >
            Apply <Check className="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  );
}

function SliderRow({
  label,
  value,
  min,
  max,
  display,
  onChange,
}: {
  label: string;
  value: number;
  min: number;
  max: number;
  display?: string;
  onChange: (value: number) => void;
}) {
  return (
    <div className="flex items-center gap-3">
      <span className="w-20 text-[12px] font-semibold text-slate-200">{label}</span>
      <input
        type="range"
        min={min}
        max={max}
        value={value}
        onChange={(e) => onChange(Number(e.target.value))}
        aria-label={label}
        className="fx-slider flex-1"
      />
      <span className="w-10 text-right text-[11px] font-bold tabular-nums text-cyan-300">
        {display ?? `${value}%`}
      </span>
    </div>
  );
}
