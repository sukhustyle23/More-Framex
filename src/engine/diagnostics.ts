import type { BenchmarkMetric, BenchmarkRun, DiagnosticMetricRow } from '../types/models';
import {
  applyEnhancementFilters,
  blendFrames,
  computeLumaPlane,
  estimateMotionVectors,
  interpolateFrames,
} from './motionMath';
import { computeBenchmarkMetric, formatBytes } from '../utils/appLogic';
import { renderSyntheticScene } from './videoPipeline';

interface NavigatorWithExtras extends Navigator {
  deviceMemory?: number;
  getBattery?: () => Promise<{ level: number; charging: boolean; chargingTime: number; dischargingTime: number }>;
  connection?: {
    effectiveType?: string;
    downlink?: number;
    rtt?: number;
    saveData?: boolean;
  };
}

interface PerformanceWithMemory extends Performance {
  memory?: {
    usedJSHeapSize: number;
    totalJSHeapSize: number;
    jsHeapSizeLimit: number;
  };
}

/**
 * Measures actual display refresh rate via consecutive requestAnimationFrame timestamps.
 */
export function measureDisplayRefreshRate(sampleCount = 45): Promise<number | null> {
  if (typeof window === 'undefined' || typeof requestAnimationFrame !== 'function') {
    return Promise.resolve(null);
  }
  return new Promise((resolve) => {
    const deltas: number[] = [];
    let last = 0;
    let frame = 0;

    const tick = (now: number) => {
      if (last > 0) {
        const dt = now - last;
        if (dt > 2 && dt < 100) deltas.push(dt);
      }
      last = now;
      frame++;
      if (frame < sampleCount) {
        requestAnimationFrame(tick);
      } else if (deltas.length >= 10) {
        deltas.sort((a, b) => a - b);
        const median = deltas[Math.floor(deltas.length / 2)];
        resolve(Math.round(1000 / median));
      } else {
        resolve(null);
      }
    };
    requestAnimationFrame(tick);
  });
}

/**
 * Collects strictly real device telemetry exposed by the current runtime.
 * Metrics that require native Android APIs or root are explicitly marked unavailable.
 */
export async function collectBrowserDiagnostics(measuredHz: number | null): Promise<DiagnosticMetricRow[]> {
  const nav = navigator as NavigatorWithExtras;
  const perf = performance as PerformanceWithMemory;
  const rows: DiagnosticMetricRow[] = [];

  rows.push({
    key: 'cpu_cores',
    label: 'Logical CPU Cores',
    value: typeof nav.hardwareConcurrency === 'number' ? `${nav.hardwareConcurrency} threads` : 'Unavailable',
    status: typeof nav.hardwareConcurrency === 'number' ? 'measured' : 'unavailable',
    detail: 'Reported via navigator.hardwareConcurrency. Native Android reads /sys/devices/system/cpu.',
  });

  if (typeof nav.deviceMemory === 'number') {
    rows.push({
      key: 'device_ram',
      label: 'Device Memory (Approx.)',
      value: `${nav.deviceMemory} GB`,
      status: 'limited',
      detail: 'Browser rounds deviceMemory for privacy. Native Android reads ActivityManager.MemoryInfo.',
    });
  } else {
    rows.push({
      key: 'device_ram',
      label: 'Device Memory',
      value: 'Unavailable in this browser',
      status: 'unavailable',
      detail: 'Chromium exposes navigator.deviceMemory; native Android uses ActivityManager.',
    });
  }

  if (perf.memory) {
    rows.push({
      key: 'js_heap',
      label: 'Active JS Heap Usage',
      value: `${formatBytes(perf.memory.usedJSHeapSize)} / ${formatBytes(perf.memory.jsHeapSizeLimit)}`,
      status: 'measured',
      detail: 'Live web runtime heap memory allocated by More FrameX.',
    });
  }

  rows.push({
    key: 'display_hz',
    label: 'Display Refresh Rate',
    value: measuredHz ? `${measuredHz} Hz` : 'Measuring...',
    status: measuredHz ? 'measured' : 'limited',
    detail: 'Measured from live requestAnimationFrame cadence. Native Android queries Display.getRefreshRate().',
  });

  rows.push({
    key: 'screen_res',
    label: 'Display Viewport & DPR',
    value: `${window.screen.width} × ${window.screen.height} (${window.devicePixelRatio}x)`,
    status: 'measured',
    detail: 'Physical CSS screen dimensions reported by window.screen.',
  });

  if (typeof nav.getBattery === 'function') {
    try {
      const bat = await nav.getBattery();
      rows.push({
        key: 'battery_level',
        label: 'Battery Level',
        value: `${Math.round(bat.level * 100)}% (${bat.charging ? 'Charging' : 'On battery'})`,
        status: 'measured',
        detail: 'Reported via Battery Status API.',
      });
    } catch {
      rows.push({
        key: 'battery_level',
        label: 'Battery Level',
        value: 'Blocked by browser',
        status: 'unavailable',
        detail: 'Native Android reads ACTION_BATTERY_CHANGED intent.',
      });
    }
  } else {
    rows.push({
      key: 'battery_level',
      label: 'Battery Level',
      value: 'Unavailable in this browser',
      status: 'unavailable',
      detail: 'Native Android reads BatteryManager.EXTRA_LEVEL.',
    });
  }

  if (navigator.storage && typeof navigator.storage.estimate === 'function') {
    try {
      const est = await navigator.storage.estimate();
      const used = est.usage ?? 0;
      const quota = est.quota ?? 0;
      rows.push({
        key: 'storage',
        label: 'Storage Quota (Origin)',
        value: quota > 0 ? `${formatBytes(used)} used of ${formatBytes(quota)}` : 'Unavailable',
        status: quota > 0 ? 'measured' : 'unavailable',
        detail: 'Native Android inspects internal storage via StatFs.',
      });
    } catch {
      rows.push({
        key: 'storage',
        label: 'Storage',
        value: 'Unavailable',
        status: 'unavailable',
        detail: 'Storage estimate blocked by browser policy.',
      });
    }
  }

  if (nav.connection) {
    const conn = nav.connection;
    const parts = [
      navigator.onLine ? 'Online' : 'Offline',
      conn.effectiveType ? conn.effectiveType.toUpperCase() : null,
      typeof conn.downlink === 'number' ? `${conn.downlink} Mbps` : null,
      typeof conn.rtt === 'number' ? `${conn.rtt} ms RTT` : null,
    ].filter(Boolean);
    rows.push({
      key: 'network',
      label: 'Network Status',
      value: parts.join(' · '),
      status: 'measured',
      detail: 'Reported via navigator.onLine and Network Information API.',
    });
  } else {
    rows.push({
      key: 'network',
      label: 'Network Status',
      value: navigator.onLine ? 'Online' : 'Offline',
      status: 'limited',
      detail: 'Detailed link speed unavailable in this browser.',
    });
  }

  // Strictly honest unavailable rows for native-only / restricted hardware sensors
  rows.push({
    key: 'battery_temp',
    label: 'Battery Temperature',
    value: 'Requires Native Android APK',
    status: 'unavailable',
    detail: 'Web browsers cannot access thermal sensors. Implemented in Android via BatteryManager.EXTRA_TEMPERATURE.',
  });

  rows.push({
    key: 'thermal_status',
    label: 'Thermal Throttling Status',
    value: 'Requires Android 10+ Native API',
    status: 'unavailable',
    detail: 'Implemented in native Kotlin using PowerManager.getCurrentThermalStatus() (API 29+).',
  });

  rows.push({
    key: 'gpu_usage',
    label: 'GPU Utilization (Adreno 505)',
    value: 'Unsupported on Non-Root Android / Web',
    status: 'unavailable',
    detail: 'Android provides no public API for GPU utilization percentage without vendor root access.',
  });

  rows.push({
    key: 'game_fps',
    label: 'External Game FPS Injection',
    value: 'Unsupported by Android OS',
    status: 'unavailable',
    detail: 'Android does not permit injecting interpolated frames into another application’s rendering pipeline.',
  });

  return rows;
}

/**
 * Executes a real, deterministic pixel-processing benchmark across the actual More FrameX engine.
 */
export async function runRealBenchmark(opts: {
  width: number;
  height: number;
  blockSize: 8 | 16;
  searchRadius: 4 | 8 | 12;
  iterations: number;
  profileName: string;
  onStage: (stage: string, pct: number) => void;
}): Promise<BenchmarkRun> {
  const { width, height, blockSize, searchRadius, iterations, profileName, onStage } = opts;
  const frameA = renderSyntheticScene(width, height, 0);
  const frameB = renderSyntheticScene(width, height, 0.35);
  const lumaA = computeLumaPlane(frameA.data, width, height);
  const lumaB = computeLumaPlane(frameB.data, width, height);
  const blendOut = new Uint8ClampedArray(width * height * 4);
  const interpOut = new Uint8ClampedArray(width * height * 4);
  const filterOut = new Uint8ClampedArray(width * height * 4);

  const metrics: BenchmarkMetric[] = [];
  const overallStart = performance.now();

  const yieldUi = () => new Promise((r) => window.setTimeout(r, 16));

  // 1. Motion Estimation
  onStage('Running SAD block-matching motion estimation...', 15);
  await yieldUi();
  const meStart = performance.now();
  let lastVectors = estimateMotionVectors(lumaA, lumaB, width, height, { blockSize, searchRadius, step: blockSize === 16 ? 2 : 1 });
  for (let i = 1; i < iterations; i++) {
    lastVectors = estimateMotionVectors(lumaA, lumaB, width, height, { blockSize, searchRadius, step: blockSize === 16 ? 2 : 1 });
  }
  const meMs = performance.now() - meStart;
  metrics.push(computeBenchmarkMetric('motion_estimation', `Motion Estimation (${blockSize}×${blockSize}, r=${searchRadius})`, meMs, iterations, width, height));

  // 2. Bidirectional Frame Interpolation
  onStage('Running bidirectional motion-compensated interpolation...', 45);
  await yieldUi();
  const intStart = performance.now();
  for (let i = 0; i < iterations; i++) {
    interpolateFrames(frameA.data, frameB.data, lastVectors, width, height, blockSize, 0.5, interpOut);
  }
  const intMs = performance.now() - intStart;
  metrics.push(computeBenchmarkMetric('motion_interpolation', 'Bidirectional Frame Interpolation', intMs, iterations, width, height));

  // 3. Linear Frame Blending Fallback
  onStage('Running linear frame blending fallback...', 70);
  await yieldUi();
  const blendStart = performance.now();
  for (let i = 0; i < iterations; i++) {
    blendFrames(frameA.data, frameB.data, 0.5, blendOut);
  }
  const blendMs = performance.now() - blendStart;
  metrics.push(computeBenchmarkMetric('frame_blending', 'Frame Blending (Fallback)', blendMs, iterations, width, height));

  // 4. Enhancement Filter Chain
  onStage('Running color, denoise, and unsharp mask filter chain...', 90);
  await yieldUi();
  const filtStart = performance.now();
  for (let i = 0; i < iterations; i++) {
    applyEnhancementFilters(
      frameA.data,
      width,
      height,
      { brightness: 8, contrast: 12, saturation: 10, sharpness: 35, noiseReduction: 20 },
      filterOut
    );
  }
  const filtMs = performance.now() - filtStart;
  metrics.push(computeBenchmarkMetric('filter_chain', 'Enhancement Filter Chain', filtMs, iterations, width, height));

  onStage('Complete', 100);
  const totalMs = Number((performance.now() - overallStart).toFixed(1));
  const nav = navigator as NavigatorWithExtras;

  return {
    id: `bench-${Date.now()}`,
    createdAt: new Date().toISOString(),
    width,
    height,
    blockSize,
    searchRadius,
    iterations,
    totalMs,
    metrics,
    profileName,
    hardwareConcurrency: typeof nav.hardwareConcurrency === 'number' ? nav.hardwareConcurrency : null,
    userAgentSummary: navigator.platform || 'Unknown platform',
  };
}
