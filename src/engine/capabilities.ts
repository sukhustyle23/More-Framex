import type {
  CodecCapabilityInfo,
  HardwareVideoCapabilities,
  VideoCodecOption,
} from '../types/models';
import { codecDisplayLabel } from '../utils/appLogic';

interface VideoEncoderStatic {
  isConfigSupported: (config: {
    codec: string;
    width: number;
    height: number;
    bitrate: number;
    framerate: number;
    hardwareAcceleration?: 'prefer-hardware' | 'no-preference';
  }) => Promise<{ supported?: boolean }>;
}

interface NavigatorWithMem extends Navigator {
  deviceMemory?: number;
}

const CODEC_DEFINITIONS: Array<{
  codec: VideoCodecOption;
  recorderMimes: string[];
  webCodecsString: string;
}> = [
  {
    codec: 'avc',
    recorderMimes: ['video/mp4;codecs=avc1.640033', 'video/webm;codecs=h264'],
    webCodecsString: 'avc1.640033', // H.264 High Level 5.1 (supports up to 4K 30-60 on HW)
  },
  {
    codec: 'hevc',
    recorderMimes: ['video/mp4;codecs=hvc1.1.6.L153.B0', 'video/mp4;codecs=hev1.1.6.L153.B0'],
    webCodecsString: 'hev1.1.6.L153.B0', // HEVC Main Level 5.1
  },
  {
    codec: 'vp9',
    recorderMimes: ['video/webm;codecs=vp9', 'video/webm'],
    webCodecsString: 'vp09.00.51.08',
  },
  {
    codec: 'vp8',
    recorderMimes: ['video/webm;codecs=vp8'],
    webCodecsString: 'vp8',
  },
];

function detectBestRecorderMime(candidates: string[]): string {
  if (typeof MediaRecorder === 'undefined') return '';
  for (const mime of candidates) {
    try {
      if (MediaRecorder.isTypeSupported(mime)) return mime;
    } catch {
      // Ignore browser quirks on exotic MIME strings
    }
  }
  return '';
}

function probeGpuRenderer(): string | null {
  try {
    const canvas = document.createElement('canvas');
    const gl = canvas.getContext('webgl2') || canvas.getContext('webgl');
    if (!gl) return null;
    const ext = gl.getExtension('WEBGL_debug_renderer_info');
    if (ext) {
      const renderer = gl.getParameter(ext.UNMASKED_RENDERER_WEBGL);
      return typeof renderer === 'string' ? renderer : null;
    }
    const basic = gl.getParameter(gl.RENDERER);
    return typeof basic === 'string' ? basic : null;
  } catch {
    return null;
  }
}

async function probeEncoderSupport(
  encoderApi: VideoEncoderStatic | undefined,
  codec: string,
  width: number,
  height: number,
  fps: number,
  bitrate: number
): Promise<boolean | null> {
  if (!encoderApi) return null;
  try {
    const res = await encoderApi.isConfigSupported({
      codec,
      width,
      height,
      bitrate,
      framerate: fps,
      hardwareAcceleration: 'no-preference',
    });
    return Boolean(res.supported);
  } catch {
    return false;
  }
}

/**
 * Probes real browser encoder, WebCodecs, storage, RAM, GPU, and display limits.
 * Never fabricates 4K or 120 FPS hardware support.
 */
export async function detectHardwareVideoCapabilities(
  displayHz: number | null
): Promise<HardwareVideoCapabilities> {
  const encoderApi = (globalThis as { VideoEncoder?: VideoEncoderStatic }).VideoEncoder;
  const webCodecsAvailable = Boolean(encoderApi && typeof encoderApi.isConfigSupported === 'function');

  const codecs: CodecCapabilityInfo[] = [];
  let maxW = 1280;
  let maxH = 720;
  let maxFps = 60;

  for (const def of CODEC_DEFINITIONS) {
    const bestMime = detectBestRecorderMime(def.recorderMimes);
    const [wc1080p120, wc4k60, wc4k120] = await Promise.all([
      probeEncoderSupport(encoderApi, def.webCodecsString, 1920, 1080, 120, 20_000_000),
      probeEncoderSupport(encoderApi, def.webCodecsString, 3840, 2160, 60, 50_000_000),
      probeEncoderSupport(encoderApi, def.webCodecsString, 3840, 2160, 120, 90_000_000),
    ]);

    let hwAccel: boolean | null = null;
    if (encoderApi) {
      try {
        const hw = await encoderApi.isConfigSupported({
          codec: def.webCodecsString,
          width: 1920,
          height: 1080,
          bitrate: 10_000_000,
          framerate: 60,
          hardwareAcceleration: 'prefer-hardware',
        });
        hwAccel = Boolean(hw.supported);
      } catch {
        hwAccel = false;
      }
    }

    if (wc4k60 || wc4k120) {
      maxW = Math.max(maxW, 3840);
      maxH = Math.max(maxH, 2160);
    } else if (wc1080p120 || bestMime) {
      maxW = Math.max(maxW, 1920);
      maxH = Math.max(maxH, 1080);
    }
    if (wc1080p120 || wc4k120) {
      maxFps = Math.max(maxFps, 120);
    }

    codecs.push({
      codec: def.codec,
      label: codecDisplayLabel(def.codec),
      mimeType: bestMime,
      webCodecsString: def.webCodecsString,
      mediaRecorderSupported: Boolean(bestMime),
      webCodecs4k60Supported: wc4k60,
      webCodecs4k120Supported: wc4k120,
      webCodecs1080p120Supported: wc1080p120,
      hardwareAccelerated: hwAccel,
    });
  }

  let availableStorageBytes: number | null = null;
  if (navigator.storage && typeof navigator.storage.estimate === 'function') {
    try {
      const est = await navigator.storage.estimate();
      if (typeof est.quota === 'number' && typeof est.usage === 'number') {
        availableStorageBytes = Math.max(0, est.quota - est.usage);
      }
    } catch {
      availableStorageBytes = null;
    }
  }

  const nav = navigator as NavigatorWithMem;
  return {
    checkedAt: new Date().toISOString(),
    codecs,
    maxSupportedWidth: maxW,
    maxSupportedHeight: maxH,
    maxSupportedFps: maxFps,
    availableStorageBytes,
    deviceRamGb: typeof nav.deviceMemory === 'number' ? nav.deviceMemory : null,
    cpuCores: typeof nav.hardwareConcurrency === 'number' ? nav.hardwareConcurrency : null,
    displayHz,
    gpuRenderer: probeGpuRenderer(),
    thermalStatus: 'unavailable',
    webCodecsAvailable,
  };
}
