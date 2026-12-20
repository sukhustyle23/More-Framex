import test from 'node:test';
import assert from 'node:assert/strict';
import {
  applyEnhancementFilters,
  blendFrames,
  computeLumaPlane,
  estimateMotionVectors,
  interpolateFrames,
  NEUTRAL_FILTERS,
} from './motionMath';

function createSyntheticFrame(width: number, height: number, boxX: number, boxY: number): Uint8ClampedArray {
  const data = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const i = (y * width + x) * 4;
      const inBox = x >= boxX && x < boxX + 12 && y >= boxY && y < boxY + 12;
      const val = inBox ? 235 : 24 + ((x ^ y) & 15);
      data[i] = val;
      data[i + 1] = inBox ? 180 : val;
      data[i + 2] = inBox ? 40 : val;
      data[i + 3] = 255;
    }
  }
  return data;
}

test('computeLumaPlane computes expected BT.601 brightness values', () => {
  const rgba = new Uint8ClampedArray([255, 0, 0, 255, 0, 255, 0, 255, 0, 0, 255, 255, 255, 255, 255, 255]);
  const luma = computeLumaPlane(rgba, 2, 2);
  assert.equal(luma.length, 4);
  assert.ok(luma[0] >= 75 && luma[0] <= 77); // Red
  assert.ok(luma[1] >= 148 && luma[1] <= 151); // Green
  assert.ok(luma[2] >= 28 && luma[2] <= 30); // Blue
  assert.ok(luma[3] >= 254 && luma[3] <= 255); // White
});

test('blendFrames produces exact midpoint blend between two frames', () => {
  const a = new Uint8ClampedArray([0, 100, 200, 255]);
  const b = new Uint8ClampedArray([100, 200, 50, 255]);
  const mid = blendFrames(a, b, 0.5);
  assert.equal(mid[0], 50);
  assert.equal(mid[1], 150);
  assert.equal(mid[2], 125);
  assert.equal(mid[3], 255);
});

test('estimateMotionVectors detects horizontal shift on textured block', () => {
  const w = 64;
  const h = 48;
  const frameA = createSyntheticFrame(w, h, 16, 16);
  const frameB = createSyntheticFrame(w, h, 22, 16); // shifted +6 px right
  const lumaA = computeLumaPlane(frameA, w, h);
  const lumaB = computeLumaPlane(frameB, w, h);

  const vectors = estimateMotionVectors(lumaA, lumaB, w, h, { blockSize: 16, searchRadius: 8, step: 2 });
  const targetBlock = vectors.find((v) => v.blockX === 16 && v.blockY === 16);
  assert.ok(targetBlock, 'expected block at (16, 16)');
  assert.ok(targetBlock.dx >= 4 && targetBlock.dx <= 8, `expected positive dx near 6, got ${targetBlock.dx}`);
  assert.ok(Math.abs(targetBlock.dy) <= 1, `expected dy near 0, got ${targetBlock.dy}`);
});

test('interpolateFrames differs measurably from linear blending on moving block', () => {
  const w = 64;
  const h = 48;
  const frameA = createSyntheticFrame(w, h, 16, 16);
  const frameB = createSyntheticFrame(w, h, 24, 16);
  const lumaA = computeLumaPlane(frameA, w, h);
  const lumaB = computeLumaPlane(frameB, w, h);
  const vectors = estimateMotionVectors(lumaA, lumaB, w, h, { blockSize: 16, searchRadius: 8, step: 2 });

  const blended = blendFrames(frameA, frameB, 0.5);
  const interpolated = interpolateFrames(frameA, frameB, vectors, w, h, 16, 0.5);

  let diffPixels = 0;
  for (let i = 0; i < blended.length; i += 4) {
    if (Math.abs(blended[i] - interpolated[i]) > 10) diffPixels++;
  }
  assert.ok(diffPixels > 10, 'motion-compensated interpolation should differ from simple linear blend');
});

test('applyEnhancementFilters preserves pixels when neutral and clamps extreme brightness', () => {
  const src = new Uint8ClampedArray([10, 128, 250, 255, 200, 100, 50, 255]);
  const identity = applyEnhancementFilters(src, 2, 1, NEUTRAL_FILTERS);
  assert.deepEqual(Array.from(identity), Array.from(src));

  const bright = applyEnhancementFilters(src, 2, 1, { ...NEUTRAL_FILTERS, brightness: 100 });
  assert.equal(bright[2], 255); // clamped max
  assert.ok(bright[0] > src[0]);

  const dark = applyEnhancementFilters(src, 2, 1, { ...NEUTRAL_FILTERS, brightness: -100 });
  assert.equal(dark[0], 0); // clamped min
  assert.ok(dark[4] < src[4]);
});
