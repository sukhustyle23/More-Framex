import type {
  AppSettings,
  BenchmarkMetric,
  BenchmarkRun,
  DiagnosticMetricRow,
  FilterParams,
  HardwareVideoCapabilities,
  HighSpecPreset,
  OutputQualityCheck,
  OutputQualityVerification,
  PerformanceProfile,
  PresetEvaluation,
  ProcessingConfig,
  ResolutionCap,
  TargetFpsOption,
  UpdateManifest,
  VideoCodecOption,
} from '../types/models';
import { NEUTRAL_FILTERS } from '../engine/motionMath';

export const APP_VERSION = '1.0.0';
export const APP_ID = 'com.thewayyer.moreframex';
export const COMPANY_NAME = 'Thewayyer';

export const DEFAULT_SETTINGS: AppSettings = {
  theme: 'dark',
  redmiSafeMode: true,
  defaultOutputFpsCap: 30,
  updateEndpointUrl: '',
  showMotionVectorsDefault: false,
  preserveAudioOnExport: true,
};

export function createBuiltInProfiles(nowIso = new Date().toISOString()): PerformanceProfile[] {
  return [
    {
      id: 'preset-battery-saver',
      name: 'Battery Saver',
      description: 'Caps processing at 360p and uses lightweight linear frame blending to minimize CPU load and heat on Snapdragon 435 devices.',
      isBuiltIn: true,
      updatedAt: nowIso,
      config: {
        interpolationMode: 'frame_blend',
        fpsMultiplier: 2,
        targetFpsCap: 24,
        resolutionCap: 360,
        blockSize: 16,
        searchRadius: 4,
        thermalSafeGuard: true,
        filters: { ...NEUTRAL_FILTERS, sharpness: 10 },
      },
    },
    {
      id: 'preset-balanced',
      name: 'Balanced',
      description: 'Recommended default for Redmi Y1 and Android 12 mid-low hardware. Caps at 480p with coarse-to-fine 16×16 motion estimation.',
      isBuiltIn: true,
      updatedAt: nowIso,
      config: {
        interpolationMode: 'motion_compensated',
        fpsMultiplier: 2,
        targetFpsCap: 30,
        resolutionCap: 480,
        blockSize: 16,
        searchRadius: 8,
        thermalSafeGuard: true,
        filters: { ...NEUTRAL_FILTERS, contrast: 6, sharpness: 20 },
      },
    },
    {
      id: 'preset-performance',
      name: 'Performance',
      description: 'Higher detail 720p cap with 8×8 blocks and wider search radius. May drop below real-time and warm up older SoCs.',
      isBuiltIn: true,
      updatedAt: nowIso,
      config: {
        interpolationMode: 'motion_compensated',
        fpsMultiplier: 2,
        targetFpsCap: 60,
        resolutionCap: 720,
        blockSize: 8,
        searchRadius: 12,
        thermalSafeGuard: false,
        filters: { ...NEUTRAL_FILTERS, contrast: 10, saturation: 8, sharpness: 35, noiseReduction: 15 },
      },
    },
  ];
}

/**
 * Scales source dimensions to fit inside a maximum vertical height cap while preserving
 * aspect ratio and forcing even dimensions required by MediaCodec / H.264 / VP8 encoders.
 */
export function fitWithinResolution(
  srcWidth: number,
  srcHeight: number,
  maxHeight: ResolutionCap
): { width: number; height: number } {
  if (srcWidth <= 0 || srcHeight <= 0) {
    return { width: 320, height: 180 };
  }
  const scale = srcHeight > maxHeight ? maxHeight / srcHeight : 1;
  const rawW = Math.max(16, Math.round(srcWidth * scale));
  const rawH = Math.max(16, Math.round(srcHeight * scale));
  const evenW = rawW % 2 === 0 ? rawW : rawW - 1;
  const evenH = rawH % 2 === 0 ? rawH : rawH - 1;
  return { width: Math.max(16, evenW), height: Math.max(16, evenH) };
}

/**
 * Clamps processing parameters when Redmi Y1 Safe Compatibility Mode is enabled.
 */
export function applyRedmiSafetyClamp(config: ProcessingConfig, safeMode: boolean): ProcessingConfig {
  if (!safeMode) return config;
  return {
    ...config,
    resolutionCap: config.resolutionCap > 480 ? 480 : config.resolutionCap,
    blockSize: 16,
    searchRadius: config.searchRadius > 8 ? 8 : config.searchRadius,
    targetFpsCap: config.targetFpsCap > 30 ? 30 : config.targetFpsCap,
    thermalSafeGuard: true,
    filters: {
      ...config.filters,
      noiseReduction: Math.min(config.filters.noiseReduction, 30),
    },
  };
}

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${Math.round(bytes)} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(1)} KB`;
  const mb = kb / 1024;
  if (mb < 1024) return `${mb.toFixed(2)} MB`;
  return `${(mb / 1024).toFixed(2)} GB`;
}

export function formatDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 0) return '0:00';
  const total = Math.floor(seconds);
  const mins = Math.floor(total / 60);
  const secs = total % 60;
  return `${mins}:${secs.toString().padStart(2, '0')}`;
}

export function summarizeFilters(filters: FilterParams): string {
  const parts: string[] = [];
  if (filters.brightness !== 0) parts.push(`Brightness ${filters.brightness > 0 ? '+' : ''}${filters.brightness}`);
  if (filters.contrast !== 0) parts.push(`Contrast ${filters.contrast > 0 ? '+' : ''}${filters.contrast}`);
  if (filters.saturation !== 0) parts.push(`Saturation ${filters.saturation > 0 ? '+' : ''}${filters.saturation}`);
  if (filters.sharpness > 0) parts.push(`Sharpness ${filters.sharpness}%`);
  if (filters.noiseReduction > 0) parts.push(`Denoise ${filters.noiseReduction}%`);
  return parts.length > 0 ? parts.join(' · ') : 'Unfiltered';
}

export function computeBenchmarkMetric(
  id: BenchmarkMetric['id'],
  label: string,
  totalMs: number,
  iterations: number,
  width: number,
  height: number
): BenchmarkMetric {
  const safeIterations = Math.max(1, iterations);
  const safeMs = Math.max(0.01, totalMs);
  const avgMsPerFrame = safeMs / safeIterations;
  const fps = 1000 / avgMsPerFrame;
  const megapixelsPerSec = (width * height * fps) / 1_000_000;
  return {
    id,
    label,
    avgMsPerFrame: Number(avgMsPerFrame.toFixed(2)),
    fps: Number(fps.toFixed(1)),
    megapixelsPerSec: Number(megapixelsPerSec.toFixed(2)),
    iterations: safeIterations,
  };
}

/**
 * Compares two semantic version strings (e.g. "1.2.0" vs "1.10.0").
 * Returns -1 if a < b, 0 if equal, 1 if a > b.
 */
export function compareSemver(a: string, b: string): -1 | 0 | 1 {
  const clean = (v: string) =>
    v
      .trim()
      .replace(/^v/i, '')
      .split('-')[0]
      .split('.')
      .map((n) => {
        const parsed = parseInt(n, 10);
        return Number.isFinite(parsed) ? parsed : 0;
      });
  const pa = clean(a);
  const pb = clean(b);
  const len = Math.max(pa.length, pb.length, 3);
  for (let i = 0; i < len; i++) {
    const na = pa[i] ?? 0;
    const nb = pb[i] ?? 0;
    if (na < nb) return -1;
    if (na > nb) return 1;
  }
  return 0;
}

export function validateUpdateManifest(payload: unknown): UpdateManifest | null {
  if (!payload || typeof payload !== 'object') return null;
  const data = payload as Record<string, unknown>;
  if (typeof data.version !== 'string' || !/^\d+\.\d+\.\d+/.test(data.version.replace(/^v/i, ''))) {
    return null;
  }
  const releaseDate = typeof data.releaseDate === 'string' ? data.releaseDate : 'Unknown';
  const releaseNotes = Array.isArray(data.releaseNotes)
    ? data.releaseNotes.filter((n): n is string => typeof n === 'string')
    : [];
  const downloadUrl =
    typeof data.downloadUrl === 'string' && data.downloadUrl.startsWith('https://')
      ? data.downloadUrl
      : undefined;
  const minAndroidApi = typeof data.minAndroidApi === 'number' ? data.minAndroidApi : undefined;
  return { version: data.version.replace(/^v/i, ''), releaseDate, releaseNotes, downloadUrl, minAndroidApi };
}

export function validateHttpsEndpoint(url: string): { valid: boolean; reason?: string } {
  const trimmed = url.trim();
  if (!trimmed) {
    return { valid: false, reason: 'Enter an HTTPS release manifest URL first.' };
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') {
      return { valid: false, reason: 'Only HTTPS endpoints are permitted for update checks.' };
    }
    return { valid: true };
  } catch {
    return { valid: false, reason: 'Enter a valid URL starting with https://.' };
  }
}

export function escapeCsvCell(value: string | number): string {
  const str = String(value);
  if (str.includes(',') || str.includes('"') || str.includes('\n')) {
    return `"${str.replace(/"/g, '""')}"`;
  }
  return str;
}

export function buildDiagnosticCsv(rows: DiagnosticMetricRow[], benchmarks: BenchmarkRun[]): string {
  const lines: string[] = ['Section,Key,Value,Status,Detail'];
  for (const row of rows) {
    lines.push(
      ['Diagnostics', row.label, row.value, row.status, row.detail].map(escapeCsvCell).join(',')
    );
  }
  for (const run of benchmarks) {
    for (const metric of run.metrics) {
      lines.push(
        [
          `Benchmark ${run.width}x${run.height}`,
          metric.label,
          `${metric.avgMsPerFrame} ms/frame (${metric.fps} FPS)`,
          'measured',
          `Profile: ${run.profileName} · ${run.createdAt}`,
        ]
          .map(escapeCsvCell)
          .join(',')
      );
    }
  }
  return lines.join('\n');
}

export function interpolationModeLabel(mode: ProcessingConfig['interpolationMode']): string {
  switch (mode) {
    case 'motion_compensated':
      return 'Motion-Compensated Interpolation';
    case 'frame_blend':
      return 'Frame Blending (Fallback)';
    case 'off':
      return 'Off (Enhancement Only)';
  }
}

export function validateProfileName(name: string, existingNames: string[], currentName?: string): string | null {
  const trimmed = name.trim();
  if (!trimmed) return 'Profile name is required.';
  if (trimmed.length > 36) return 'Profile name must be 36 characters or fewer.';
  const duplicate = existingNames.some(
    (n) => n.toLowerCase() === trimmed.toLowerCase() && n.toLowerCase() !== currentName?.toLowerCase()
  );
  if (duplicate) return 'A profile with this name already exists.';
  return null;
}

export const HIGH_SPEC_PRESETS: HighSpecPreset[] = [
  {
    id: 'hs-fhd-60',
    name: 'Full HD 60 FPS',
    resolutionCap: 1080,
    targetWidth: 1920,
    targetHeight: 1080,
    targetFps: 60,
    recommendedBitrateMbps: 12,
    recommendedCodec: 'avc',
    description: '1920×1080 at 60 FPS — ideal baseline for 30→60 motion-compensated output.',
  },
  {
    id: 'hs-fhd-120',
    name: 'Full HD 120 FPS',
    resolutionCap: 1080,
    targetWidth: 1920,
    targetHeight: 1080,
    targetFps: 120,
    recommendedBitrateMbps: 22,
    recommendedCodec: 'hevc',
    description: '1920×1080 at 120 FPS — requires encoder support for high frame rate timestamps.',
  },
  {
    id: 'hs-2k-60',
    name: '2K 60 FPS',
    resolutionCap: 1440,
    targetWidth: 2560,
    targetHeight: 1440,
    targetFps: 60,
    recommendedBitrateMbps: 24,
    recommendedCodec: 'hevc',
    description: '2560×1440 QHD at 60 FPS — crisp high-bitrate offline render.',
  },
  {
    id: 'hs-2k-120',
    name: '2K 120 FPS',
    resolutionCap: 1440,
    targetWidth: 2560,
    targetHeight: 1440,
    targetFps: 120,
    recommendedBitrateMbps: 40,
    recommendedCodec: 'hevc',
    description: '2560×1440 QHD at 120 FPS — heavy memory and encoder load.',
  },
  {
    id: 'hs-4k-30',
    name: '4K 30 FPS',
    resolutionCap: 2160,
    targetWidth: 3840,
    targetHeight: 2160,
    targetFps: 30,
    recommendedBitrateMbps: 35,
    recommendedCodec: 'hevc',
    description: '3840×2160 4K UHD at 30 FPS — detail-first offline processing.',
  },
  {
    id: 'hs-4k-60',
    name: '4K 60 FPS',
    resolutionCap: 2160,
    targetWidth: 3840,
    targetHeight: 2160,
    targetFps: 60,
    recommendedBitrateMbps: 60,
    recommendedCodec: 'hevc',
    description: '3840×2160 4K UHD at 60 FPS — requires flagship hardware or desktop encoder.',
  },
  {
    id: 'hs-4k-120',
    name: '4K 120 FPS',
    resolutionCap: 2160,
    targetWidth: 3840,
    targetHeight: 2160,
    targetFps: 120,
    recommendedBitrateMbps: 100,
    recommendedCodec: 'hevc',
    description: '3840×2160 4K UHD at 120 FPS — extreme throughput; unsupported on Redmi Y1 and most mid-range encoders.',
  },
];

export function computeInterpolationMultiplier(
  sourceFps: number | null,
  target: TargetFpsOption
): 1 | 2 | 3 | 4 {
  if (target === 'original') return 1;
  const base = sourceFps && sourceFps > 0 ? sourceFps : 30;
  const ratio = target / base;
  if (ratio >= 3.5) return 4; // e.g., 30 -> 120
  if (ratio >= 2.5) return 3; // e.g., 30 -> 90
  if (ratio >= 1.5) return 2; // e.g., 30 -> 60 or 60 -> 120
  return 1;
}

export function resolveTargetFpsNumeric(
  sourceFps: number | null,
  target: TargetFpsOption,
  fallbackCap: number
): number {
  if (target === 'original') {
    return sourceFps && sourceFps > 0 ? Math.round(sourceFps) : fallbackCap;
  }
  return target;
}

export function recommendedBitrateMbps(
  height: number,
  fps: number,
  codec: VideoCodecOption
): number {
  // Base H.264 bitrate heuristic (Mbps), HEVC/VP9 ~25% more efficient at similar perceptual quality
  const pixels = (height * 16 / 9) * height;
  const raw = (pixels / (1920 * 1080)) * (fps / 30) * 8;
  const efficiency = codec === 'hevc' || codec === 'vp9' ? 0.78 : 1.0;
  return Math.max(1, Math.min(120, Math.round(raw * efficiency)));
}

export function estimateRequiredStorageBytes(
  durationSec: number,
  bitrateMbps: number
): number {
  const safeDuration = Math.max(1, durationSec);
  const bytesPerSec = (Math.max(1, bitrateMbps) * 1_000_000) / 8;
  // Add 25% container/audio/temp buffer headroom
  return Math.round(safeDuration * bytesPerSec * 1.25);
}

export function codecDisplayLabel(codec: VideoCodecOption): string {
  switch (codec) {
    case 'avc':
      return 'H.264 (AVC)';
    case 'hevc':
      return 'H.265 (HEVC)';
    case 'vp9':
      return 'VP9 (WebM)';
    case 'vp8':
      return 'VP8 (WebM)';
  }
}

export function evaluatePresetSupport(
  preset: HighSpecPreset,
  caps: HardwareVideoCapabilities | null,
  redmiSafeMode: boolean
): PresetEvaluation {
  if (redmiSafeMode && (preset.resolutionCap > 480 || preset.targetFps > 30)) {
    return {
      status: 'unsupported',
      reason: 'Blocked by Redmi Y1 Safe Mode (capped at 480p / 30 FPS). Disable safe mode to inspect device limits.',
      selectedCodec: null,
    };
  }
  if (!caps) {
    return {
      status: 'offline_slow',
      reason: 'Probing encoder capabilities...',
      selectedCodec: null,
    };
  }

  const anyExportable = caps.codecs.find((c) => c.mediaRecorderSupported);
  if (!anyExportable) {
    return {
      status: 'unsupported',
      reason: 'No supported video encoder found in this browser.',
      selectedCodec: null,
    };
  }

  const exceedsRes = preset.targetHeight > caps.maxSupportedHeight;
  const exceedsFps = preset.targetFps > caps.maxSupportedFps;
  if (exceedsRes || exceedsFps) {
    return {
      status: 'unsupported',
      reason: `Device encoder cap reported as ${caps.maxSupportedWidth}×${caps.maxSupportedHeight} @ ${caps.maxSupportedFps} FPS.`,
      selectedCodec: null,
    };
  }

  const preferred =
    caps.codecs.find((c) => c.codec === preset.recommendedCodec && c.mediaRecorderSupported) ??
    anyExportable;

  // High-resolution / high-FPS CPU-bound frame interpolation runs offline (non-real-time) in browsers and modest SoCs
  if (preset.resolutionCap >= 1440 || preset.targetFps >= 90) {
    return {
      status: 'offline_slow',
      reason: `Supported for offline processing (${preferred.label}). Frame synthesis will run slower than real time; verify output timestamps after export.`,
      selectedCodec: preferred.codec,
    };
  }

  return {
    status: 'supported',
    reason: `Supported via ${preferred.label}. Processing speed depends on CPU cores and thermal headroom.`,
    selectedCodec: preferred.codec,
  };
}

export function buildOutputQualityVerification(params: {
  expectedWidth: number;
  expectedHeight: number;
  expectedFps: number;
  expectedDurationSec: number;
  actualWidth: number;
  actualHeight: number;
  actualDurationSec: number;
  outputSizeBytes: number;
  actualCodec: string;
  measuredOutputFps: number | null;
  sourceCapturedFps: number | null;
  timestampDeltaMsAvg: number | null;
  audioSyncStatus: OutputQualityVerification['audioSyncStatus'];
}): OutputQualityVerification {
  const actualBitrateMbps =
    params.actualDurationSec > 0
      ? Number((((params.outputSizeBytes * 8) / params.actualDurationSec) / 1_000_000).toFixed(2))
      : 0;

  const dimsOk =
    params.actualWidth === params.expectedWidth &&
    params.actualHeight === params.expectedHeight;
  const durationOk =
    params.actualDurationSec > 0 &&
    Math.abs(params.actualDurationSec - params.expectedDurationSec) <= Math.max(1.5, params.expectedDurationSec * 0.35);

  const fpsCheckKnown = params.measuredOutputFps !== null && params.measuredOutputFps > 0;
  const fpsOk = fpsCheckKnown
    ? params.measuredOutputFps! >= params.expectedFps * 0.85
    : params.expectedFps < 90; // Strict check: never silently pass unverified 90/120 FPS

  const checks: OutputQualityCheck[] = [
    {
      label: 'Resolution',
      expected: `${params.expectedWidth}×${params.expectedHeight}`,
      actual: `${params.actualWidth}×${params.actualHeight}`,
      passed: dimsOk,
    },
    {
      label: 'Encoded Frame Rate',
      expected: `${params.expectedFps} fps`,
      actual: fpsCheckKnown ? `${params.measuredOutputFps!.toFixed(1)} fps` : 'Unverified by browser player',
      passed: fpsOk,
      note:
        params.expectedFps >= 90 && !fpsCheckKnown
          ? 'Browser playback could not confirm 90/120 FPS frame timestamps; inspect natively via ffprobe or Android MediaExtractor.'
          : undefined,
    },
    {
      label: 'Frame Timestamp Cadence',
      expected: `${(1000 / Math.max(1, params.expectedFps)).toFixed(2)} ms/frame`,
      actual: params.timestampDeltaMsAvg !== null ? `${params.timestampDeltaMsAvg.toFixed(2)} ms/frame` : 'Unavailable',
      passed: params.timestampDeltaMsAvg !== null
        ? Math.abs(params.timestampDeltaMsAvg - 1000 / Math.max(1, params.expectedFps)) <= (1000 / Math.max(1, params.expectedFps)) * 0.25
        : params.expectedFps < 90,
    },
    {
      label: 'Duration',
      expected: `${params.expectedDurationSec.toFixed(2)}s`,
      actual: `${params.actualDurationSec.toFixed(2)}s`,
      passed: durationOk,
    },
    {
      label: 'Video Codec',
      expected: 'Valid encoded stream',
      actual: params.actualCodec || 'Unknown',
      passed: Boolean(params.actualCodec && params.actualCodec !== 'none'),
    },
    {
      label: 'Average Bitrate',
      expected: '> 0.1 Mbps',
      actual: `${actualBitrateMbps} Mbps`,
      passed: actualBitrateMbps > 0.1,
    },
    {
      label: 'Audio Synchronization',
      expected: 'Preserved or noted video-only',
      actual:
        params.audioSyncStatus === 'preserved'
          ? 'Audio track present'
          : params.audioSyncStatus === 'video_only'
          ? 'Video-only (browser frame-step limit)'
          : 'Unverified',
      passed: params.audioSyncStatus !== 'unverified',
    },
  ];

  return {
    overallPassed: checks.every((c) => c.passed),
    actualWidth: params.actualWidth,
    actualHeight: params.actualHeight,
    actualDurationSec: Number(params.actualDurationSec.toFixed(2)),
    actualBitrateMbps,
    actualCodec: params.actualCodec,
    measuredOutputFps: params.measuredOutputFps,
    sourceCapturedFps: params.sourceCapturedFps,
    generatedFrameRateTarget: params.expectedFps,
    timestampDeltaMsAvg: params.timestampDeltaMsAvg,
    audioSyncStatus: params.audioSyncStatus,
    checks,
  };
}
