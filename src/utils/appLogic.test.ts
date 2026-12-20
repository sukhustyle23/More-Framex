import test from 'node:test';
import assert from 'node:assert/strict';
import {
  applyRedmiSafetyClamp,
  buildOutputQualityVerification,
  compareSemver,
  computeBenchmarkMetric,
  computeInterpolationMultiplier,
  createBuiltInProfiles,
  escapeCsvCell,
  estimateRequiredStorageBytes,
  evaluatePresetSupport,
  fitWithinResolution,
  formatBytes,
  formatDuration,
  HIGH_SPEC_PRESETS,
  recommendedBitrateMbps,
  validateHttpsEndpoint,
  validateProfileName,
  validateUpdateManifest,
} from './appLogic';

test('fitWithinResolution preserves aspect ratio and outputs even dimensions', () => {
  const scaled = fitWithinResolution(1920, 1080, 480);
  assert.equal(scaled.height, 480);
  assert.equal(scaled.width % 2, 0);
  assert.ok(Math.abs(scaled.width - 854) <= 2);

  const odd = fitWithinResolution(641, 361, 480);
  assert.equal(odd.width % 2, 0);
  assert.equal(odd.height % 2, 0);

  const uhd = fitWithinResolution(3840, 2160, 2160);
  assert.equal(uhd.width, 3840);
  assert.equal(uhd.height, 2160);
});

test('applyRedmiSafetyClamp enforces low-end safe limits when enabled', () => {
  const perf = createBuiltInProfiles().find((p) => p.id === 'preset-performance')!;
  const clamped = applyRedmiSafetyClamp(perf.config, true);
  assert.equal(clamped.resolutionCap, 480);
  assert.equal(clamped.blockSize, 16);
  assert.equal(clamped.searchRadius, 8);
  assert.equal(clamped.targetFpsCap, 30);
  assert.equal(clamped.thermalSafeGuard, true);

  const raw = applyRedmiSafetyClamp(perf.config, false);
  assert.equal(raw.resolutionCap, 720);
  assert.equal(raw.blockSize, 8);
});

test('compareSemver orders major, minor, and patch versions accurately', () => {
  assert.equal(compareSemver('1.0.0', '1.0.0'), 0);
  assert.equal(compareSemver('1.2.0', '1.10.0'), -1);
  assert.equal(compareSemver('v2.1.0', '2.0.9'), 1);
  assert.equal(compareSemver('1.0.0', '1.0.1-beta'), -1);
});

test('validateHttpsEndpoint rejects non-HTTPS and malformed URLs', () => {
  assert.equal(validateHttpsEndpoint('').valid, false);
  assert.equal(validateHttpsEndpoint('http://example.com/release.json').valid, false);
  assert.equal(validateHttpsEndpoint('not-a-url').valid, false);
  assert.equal(validateHttpsEndpoint('https://api.example.com/moreframex.json').valid, true);
});

test('validateUpdateManifest validates schema and strips non-HTTPS download URLs', () => {
  assert.equal(validateUpdateManifest({ foo: 'bar' }), null);
  const valid = validateUpdateManifest({
    version: 'v1.2.0',
    releaseDate: '2026-12-10',
    releaseNotes: ['Improved block matching', 42],
    downloadUrl: 'http://insecure.example.com/app.apk',
  });
  assert.ok(valid);
  assert.equal(valid.version, '1.2.0');
  assert.deepEqual(valid.releaseNotes, ['Improved block matching']);
  assert.equal(valid.downloadUrl, undefined);
});

test('computeBenchmarkMetric calculates FPS and megapixels per second safely', () => {
  const metric = computeBenchmarkMetric('frame_blending', 'Frame Blending', 100, 10, 320, 180);
  assert.equal(metric.avgMsPerFrame, 10);
  assert.equal(metric.fps, 100);
  assert.ok(metric.megapixelsPerSec > 5 && metric.megapixelsPerSec < 6);
});

test('validateProfileName catches empty, oversized, and duplicate names', () => {
  const names = ['Battery Saver', 'Balanced'];
  assert.ok(validateProfileName('', names));
  assert.ok(validateProfileName('balanced', names));
  assert.equal(validateProfileName('Balanced', names, 'Balanced'), null);
  assert.equal(validateProfileName('Night Mode', names), null);
});

test('formatting and CSV escaping helpers handle edge cases', () => {
  assert.equal(formatBytes(0), '0 B');
  assert.equal(formatBytes(2048), '2.0 KB');
  assert.equal(formatDuration(125), '2:05');
  assert.equal(escapeCsvCell('a, "b"'), '"a, ""b"""');
});

test('computeInterpolationMultiplier maps standard 30/60 to 60/90/120 FPS targets', () => {
  assert.equal(computeInterpolationMultiplier(30, 'original'), 1);
  assert.equal(computeInterpolationMultiplier(30, 60), 2);
  assert.equal(computeInterpolationMultiplier(30, 90), 3);
  assert.equal(computeInterpolationMultiplier(30, 120), 4);
  assert.equal(computeInterpolationMultiplier(60, 120), 2);
});

test('all 7 high-spec presets exist and respect Redmi Y1 gating and offline labeling', () => {
  assert.equal(HIGH_SPEC_PRESETS.length, 7);
  const fhd60 = HIGH_SPEC_PRESETS.find((p) => p.id === 'hs-fhd-60')!;
  const uhd120 = HIGH_SPEC_PRESETS.find((p) => p.id === 'hs-4k-120')!;

  const capsMid = {
    checkedAt: '2026-12-19T00:00:00Z',
    codecs: [
      {
        codec: 'vp9' as const,
        label: 'VP9 (WebM)',
        mimeType: 'video/webm;codecs=vp9',
        webCodecsString: 'vp09.00.51.08',
        mediaRecorderSupported: true,
        webCodecs4k60Supported: false,
        webCodecs4k120Supported: false,
        webCodecs1080p120Supported: false,
        hardwareAccelerated: false,
      },
    ],
    maxSupportedWidth: 1920,
    maxSupportedHeight: 1080,
    maxSupportedFps: 60,
    availableStorageBytes: 5_000_000_000,
    deviceRamGb: 4,
    cpuCores: 4,
    displayHz: 60,
    gpuRenderer: null,
    thermalStatus: 'unavailable' as const,
    webCodecsAvailable: true,
  };

  assert.equal(evaluatePresetSupport(fhd60, capsMid, true).status, 'unsupported');
  assert.equal(evaluatePresetSupport(fhd60, capsMid, false).status, 'supported');
  assert.equal(evaluatePresetSupport(uhd120, capsMid, false).status, 'unsupported');

  const caps4k120 = { ...capsMid, maxSupportedWidth: 3840, maxSupportedHeight: 2160, maxSupportedFps: 120 };
  assert.equal(evaluatePresetSupport(uhd120, caps4k120, false).status, 'offline_slow');
});

test('bitrate heuristic and storage estimation scale with resolution and codec', () => {
  const avc4k60 = recommendedBitrateMbps(2160, 60, 'avc');
  const hevc4k60 = recommendedBitrateMbps(2160, 60, 'hevc');
  assert.ok(avc4k60 > hevc4k60);
  const bytes = estimateRequiredStorageBytes(10, 40);
  assert.ok(bytes > 50_000_000);
});

test('buildOutputQualityVerification never silently passes unverified 120 FPS output', () => {
  const unverified120 = buildOutputQualityVerification({
    expectedWidth: 3840,
    expectedHeight: 2160,
    expectedFps: 120,
    expectedDurationSec: 5,
    actualWidth: 3840,
    actualHeight: 2160,
    actualDurationSec: 5,
    outputSizeBytes: 25_000_000,
    actualCodec: 'video/mp4;codecs=hev1',
    measuredOutputFps: null,
    sourceCapturedFps: 30,
    timestampDeltaMsAvg: null,
    audioSyncStatus: 'preserved',
  });
  assert.equal(unverified120.overallPassed, false);

  const verified120 = buildOutputQualityVerification({
    expectedWidth: 1920,
    expectedHeight: 1080,
    expectedFps: 120,
    expectedDurationSec: 5,
    actualWidth: 1920,
    actualHeight: 1080,
    actualDurationSec: 5,
    outputSizeBytes: 12_000_000,
    actualCodec: 'video/mp4;codecs=hev1',
    measuredOutputFps: 118.5,
    sourceCapturedFps: 30,
    timestampDeltaMsAvg: 8.4,
    audioSyncStatus: 'preserved',
  });
  assert.equal(verified120.overallPassed, true);
});
