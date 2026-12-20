export type NavigationSection =
  | 'dashboard'
  | 'video'
  | 'capture'
  | 'gaming'
  | 'profiles'
  | 'benchmark'
  | 'history'
  | 'settings'
  | 'about';

export type InterpolationMode = 'motion_compensated' | 'frame_blend' | 'off';

export type ResolutionCap = 360 | 480 | 720 | 1080 | 1440 | 2160;

export type TargetFpsOption = 'original' | 24 | 30 | 60 | 90 | 120;

export type VideoCodecOption = 'avc' | 'hevc' | 'vp9' | 'vp8';

export type PresetSupportStatus = 'supported' | 'offline_slow' | 'unsupported';

export type ThemeMode = 'dark' | 'light' | 'system';

export interface FilterParams {
  brightness: number; // -100..100 (0 = neutral)
  contrast: number; // -100..100 (0 = neutral)
  saturation: number; // -100..100 (0 = neutral)
  sharpness: number; // 0..100 (0 = off)
  noiseReduction: number; // 0..100 (0 = off)
}

export interface ProcessingConfig {
  interpolationMode: InterpolationMode;
  fpsMultiplier: 1 | 2 | 3 | 4;
  targetFpsCap: 24 | 30 | 60 | 90 | 120;
  targetFpsOption?: TargetFpsOption;
  resolutionCap: ResolutionCap;
  codec?: VideoCodecOption;
  bitrateMbps?: number;
  blockSize: 8 | 16;
  searchRadius: 4 | 8 | 12;
  thermalSafeGuard: boolean;
  filters: FilterParams;
}

export interface PerformanceProfile {
  id: string;
  name: string;
  description: string;
  isBuiltIn: boolean;
  config: ProcessingConfig;
  updatedAt: string;
}

export interface VideoMetadata {
  name: string;
  sizeBytes: number;
  mimeType: string;
  width: number;
  height: number;
  durationSec: number;
  sourceFps: number | null;
  sourceFpsMethod: 'sampled' | 'estimated' | 'synthetic' | 'unknown';
  isSyntheticTest: boolean;
}

export type JobStatus = 'completed' | 'cancelled' | 'failed';

export interface OutputQualityCheck {
  label: string;
  expected: string;
  actual: string;
  passed: boolean;
  note?: string;
}

export interface OutputQualityVerification {
  overallPassed: boolean;
  actualWidth: number;
  actualHeight: number;
  actualDurationSec: number;
  actualBitrateMbps: number;
  actualCodec: string;
  measuredOutputFps: number | null;
  sourceCapturedFps: number | null;
  generatedFrameRateTarget: number;
  timestampDeltaMsAvg: number | null;
  audioSyncStatus: 'preserved' | 'video_only' | 'unverified';
  checks: OutputQualityCheck[];
}

export interface CodecCapabilityInfo {
  codec: VideoCodecOption;
  label: string;
  mimeType: string;
  webCodecsString: string;
  mediaRecorderSupported: boolean;
  webCodecs4k60Supported: boolean | null;
  webCodecs4k120Supported: boolean | null;
  webCodecs1080p120Supported: boolean | null;
  hardwareAccelerated: boolean | null;
}

export interface HardwareVideoCapabilities {
  checkedAt: string;
  codecs: CodecCapabilityInfo[];
  maxSupportedWidth: number;
  maxSupportedHeight: number;
  maxSupportedFps: number;
  availableStorageBytes: number | null;
  deviceRamGb: number | null;
  cpuCores: number | null;
  displayHz: number | null;
  gpuRenderer: string | null;
  thermalStatus: 'nominal' | 'unavailable';
  webCodecsAvailable: boolean;
}

export interface HighSpecPreset {
  id: string;
  name: string;
  resolutionCap: ResolutionCap;
  targetWidth: number;
  targetHeight: number;
  targetFps: 30 | 60 | 120;
  recommendedBitrateMbps: number;
  recommendedCodec: VideoCodecOption;
  description: string;
}

export interface PresetEvaluation {
  status: PresetSupportStatus;
  reason: string;
  selectedCodec: VideoCodecOption | null;
}

export interface ProcessingJob {
  id: string;
  videoName: string;
  createdAt: string;
  status: JobStatus;
  mode: InterpolationMode;
  inputResolution: string;
  outputResolution: string;
  fpsMultiplier: number;
  outputFpsTarget: number;
  sourceFps?: number | null;
  measuredProcessingFps: number;
  framesWritten: number;
  durationSec: number;
  elapsedMs: number;
  outputSizeBytes: number;
  outputMimeType: string;
  profileName: string;
  filtersSummary: string;
  errorMessage?: string;
  verification?: OutputQualityVerification;
}

export interface BenchmarkMetric {
  id: 'motion_estimation' | 'motion_interpolation' | 'frame_blending' | 'filter_chain';
  label: string;
  avgMsPerFrame: number;
  fps: number;
  megapixelsPerSec: number;
  iterations: number;
}

export interface BenchmarkRun {
  id: string;
  createdAt: string;
  width: number;
  height: number;
  blockSize: 8 | 16;
  searchRadius: 4 | 8 | 12;
  iterations: number;
  totalMs: number;
  metrics: BenchmarkMetric[];
  profileName: string;
  hardwareConcurrency: number | null;
  userAgentSummary: string;
}

export interface DiagnosticMetricRow {
  key: string;
  label: string;
  value: string;
  status: 'measured' | 'limited' | 'unavailable';
  detail: string;
}

export interface GameLaunchProfile {
  id: string;
  gameName: string;
  packageName: string;
  linkedProfileId: string;
  notes: string;
}

export interface AppSettings {
  theme: ThemeMode;
  redmiSafeMode: boolean;
  defaultOutputFpsCap: 24 | 30 | 60 | 90 | 120;
  updateEndpointUrl: string;
  showMotionVectorsDefault: boolean;
  preserveAudioOnExport: boolean;
}

export interface UpdateManifest {
  version: string;
  releaseDate: string;
  releaseNotes: string[];
  downloadUrl?: string;
  minAndroidApi?: number;
}

export interface UpdateCheckState {
  status: 'idle' | 'checking' | 'up_to_date' | 'update_available' | 'error';
  checkedAt?: string;
  manifest?: UpdateManifest;
  errorMessage?: string;
}
