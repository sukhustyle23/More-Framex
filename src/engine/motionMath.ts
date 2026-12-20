import type { FilterParams } from '../types/models';

export interface MotionVector {
  blockX: number;
  blockY: number;
  dx: number;
  dy: number;
  sad: number;
}

export interface MotionEstimationOptions {
  blockSize: 8 | 16;
  searchRadius: 4 | 8 | 12;
  step?: 1 | 2;
}

export const NEUTRAL_FILTERS: FilterParams = {
  brightness: 0,
  contrast: 0,
  saturation: 0,
  sharpness: 0,
  noiseReduction: 0,
};

function clampByte(value: number): number {
  if (value <= 0) return 0;
  if (value >= 255) return 255;
  return value + 0.5 | 0;
}

/**
 * Converts RGBA pixel buffer to a compact BT.601 luma plane (0..255).
 * Reusable output buffer can be passed to avoid per-frame allocations on low-RAM devices.
 */
export function computeLumaPlane(
  rgba: Uint8ClampedArray | Uint8Array,
  width: number,
  height: number,
  out?: Uint8Array
): Uint8Array {
  const pixelCount = width * height;
  const luma = out && out.length === pixelCount ? out : new Uint8Array(pixelCount);
  for (let i = 0, p = 0; i < pixelCount; i++, p += 4) {
    // Integer approximation of 0.299 R + 0.587 G + 0.114 B
    luma[i] = (77 * rgba[p] + 150 * rgba[p + 1] + 29 * rgba[p + 2]) >> 8;
  }
  return luma;
}

/**
 * Estimates forward block motion vectors (SAD matching) from frame A to frame B.
 * Uses coarse-to-fine search when step=2 to stay responsive on modest CPUs (e.g. Snapdragon 435).
 */
export function estimateMotionVectors(
  lumaA: Uint8Array,
  lumaB: Uint8Array,
  width: number,
  height: number,
  options: MotionEstimationOptions
): MotionVector[] {
  const { blockSize, searchRadius } = options;
  const step = options.step ?? 2;
  const vectors: MotionVector[] = [];

  for (let by = 0; by + blockSize <= height; by += blockSize) {
    for (let bx = 0; bx + blockSize <= width; bx += blockSize) {
      let bestDx = 0;
      let bestDy = 0;
      let bestSad = blockSad(lumaA, lumaB, width, bx, by, bx, by, blockSize);

      // Zero-motion bias prevents spurious vectors on flat/static regions
      if (bestSad <= blockSize * blockSize * 2) {
        vectors.push({ blockX: bx, blockY: by, dx: 0, dy: 0, sad: bestSad });
        continue;
      }

      const maxX = width - blockSize;
      const maxY = height - blockSize;

      // Coarse pass
      for (let dy = -searchRadius; dy <= searchRadius; dy += step) {
        const refY = by + dy;
        if (refY < 0 || refY > maxY) continue;
        for (let dx = -searchRadius; dx <= searchRadius; dx += step) {
          if (dx === 0 && dy === 0) continue;
          const refX = bx + dx;
          if (refX < 0 || refX > maxX) continue;
          const sad = blockSad(lumaA, lumaB, width, bx, by, refX, refY, blockSize);
          if (sad < bestSad) {
            bestSad = sad;
            bestDx = dx;
            bestDy = dy;
          }
        }
      }

      // Single-pixel refinement pass around coarse winner
      if (step > 1) {
        const baseDx = bestDx;
        const baseDy = bestDy;
        for (let dy = -1; dy <= 1; dy++) {
          const candDy = baseDy + dy;
          if (Math.abs(candDy) > searchRadius) continue;
          const refY = by + candDy;
          if (refY < 0 || refY > maxY) continue;
          for (let dx = -1; dx <= 1; dx++) {
            const candDx = baseDx + dx;
            if (Math.abs(candDx) > searchRadius || (dx === 0 && dy === 0)) continue;
            const refX = bx + candDx;
            if (refX < 0 || refX > maxX) continue;
            const sad = blockSad(lumaA, lumaB, width, bx, by, refX, refY, blockSize);
            if (sad < bestSad) {
              bestSad = sad;
              bestDx = candDx;
              bestDy = candDy;
            }
          }
        }
      }

      vectors.push({ blockX: bx, blockY: by, dx: bestDx, dy: bestDy, sad: bestSad });
    }
  }

  return vectors;
}

function blockSad(
  lumaA: Uint8Array,
  lumaB: Uint8Array,
  width: number,
  ax: number,
  ay: number,
  bx: number,
  by: number,
  blockSize: number
): number {
  let sum = 0;
  // Stride 2 inside large 16x16 blocks cuts comparisons by 4x on mobile CPUs
  const innerStride = blockSize === 16 ? 2 : 1;
  for (let y = 0; y < blockSize; y += innerStride) {
    const rowA = (ay + y) * width + ax;
    const rowB = (by + y) * width + bx;
    for (let x = 0; x < blockSize; x += innerStride) {
      const diff = lumaA[rowA + x] - lumaB[rowB + x];
      sum += diff < 0 ? -diff : diff;
    }
  }
  return innerStride === 2 ? sum * 4 : sum;
}

/**
 * Simple linear frame blending fallback.
 * Note: This is NOT motion-compensated interpolation; fast motion will exhibit ghosting.
 */
export function blendFrames(
  frameA: Uint8ClampedArray,
  frameB: Uint8ClampedArray,
  t: number,
  out?: Uint8ClampedArray
): Uint8ClampedArray {
  const len = frameA.length;
  const result = out && out.length === len ? out : new Uint8ClampedArray(len);
  const weightB = Math.max(0, Math.min(1, t));
  const weightA = 1 - weightB;

  for (let i = 0; i < len; i += 4) {
    result[i] = clampByte(frameA[i] * weightA + frameB[i] * weightB);
    result[i + 1] = clampByte(frameA[i + 1] * weightA + frameB[i + 1] * weightB);
    result[i + 2] = clampByte(frameA[i + 2] * weightA + frameB[i + 2] * weightB);
    result[i + 3] = 255;
  }
  return result;
}

/**
 * Bidirectional motion-compensated frame interpolation.
 * Pulls pixels along the estimated block motion vector from frame A (-t * v)
 * and frame B (+(1 - t) * v), falling back cleanly on occlusion / high-SAD blocks.
 */
export function interpolateFrames(
  frameA: Uint8ClampedArray,
  frameB: Uint8ClampedArray,
  vectors: MotionVector[],
  width: number,
  height: number,
  blockSize: 8 | 16,
  t: number,
  out?: Uint8ClampedArray
): Uint8ClampedArray {
  const len = width * height * 4;
  const result = out && out.length === len ? out : new Uint8ClampedArray(len);
  const clampedT = Math.max(0, Math.min(1, t));
  const invT = 1 - clampedT;

  // Start with a linear blend base so partial edge pixels (if dimension not divisible by blockSize) are always valid
  blendFrames(frameA, frameB, clampedT, result);

  const highErrorThreshold = blockSize * blockSize * 45;

  for (let vIdx = 0; vIdx < vectors.length; vIdx++) {
    const vec = vectors[vIdx];
    if (vec.dx === 0 && vec.dy === 0) continue;

    // Occlusion / scene-cut guard: fall back to the blended base if residual error is very high
    const reliability = vec.sad > highErrorThreshold ? 0.35 : 1;
    const shiftAx = Math.round(vec.dx * clampedT * reliability);
    const shiftAy = Math.round(vec.dy * clampedT * reliability);
    const shiftBx = Math.round(vec.dx * invT * reliability);
    const shiftBy = Math.round(vec.dy * invT * reliability);

    for (let y = 0; y < blockSize; y++) {
      const dstY = vec.blockY + y;
      let srcAy = dstY - shiftAy;
      let srcBy = dstY + shiftBy;
      if (srcAy < 0) srcAy = 0;
      else if (srcAy >= height) srcAy = height - 1;
      if (srcBy < 0) srcBy = 0;
      else if (srcBy >= height) srcBy = height - 1;

      const dstRow = dstY * width;
      const srcARow = srcAy * width;
      const srcBRow = srcBy * width;

      for (let x = 0; x < blockSize; x++) {
        const dstX = vec.blockX + x;
        let srcAx = dstX - shiftAx;
        let srcBx = dstX + shiftBx;
        if (srcAx < 0) srcAx = 0;
        else if (srcAx >= width) srcAx = width - 1;
        if (srcBx < 0) srcBx = 0;
        else if (srcBx >= width) srcBx = width - 1;

        const dIdx = (dstRow + dstX) * 4;
        const aIdx = (srcARow + srcAx) * 4;
        const bIdx = (srcBRow + srcBx) * 4;

        result[dIdx] = clampByte(frameA[aIdx] * invT + frameB[bIdx] * clampedT);
        result[dIdx + 1] = clampByte(frameA[aIdx + 1] * invT + frameB[bIdx + 1] * clampedT);
        result[dIdx + 2] = clampByte(frameA[aIdx + 2] * invT + frameB[bIdx + 2] * clampedT);
        result[dIdx + 3] = 255;
      }
    }
  }

  return result;
}

export function hasActiveFilters(filters: FilterParams): boolean {
  return (
    filters.brightness !== 0 ||
    filters.contrast !== 0 ||
    filters.saturation !== 0 ||
    filters.sharpness > 0 ||
    filters.noiseReduction > 0
  );
}

/**
 * Applies brightness, contrast, saturation, optional fast spatial 3x3 noise reduction,
 * and optional unsharp mask sharpening.
 */
export function applyEnhancementFilters(
  src: Uint8ClampedArray,
  width: number,
  height: number,
  filters: FilterParams,
  out?: Uint8ClampedArray
): Uint8ClampedArray {
  const len = width * height * 4;
  const dst = out && out.length === len ? out : new Uint8ClampedArray(len);

  if (!hasActiveFilters(filters)) {
    dst.set(src);
    return dst;
  }

  const brightnessOffset = (filters.brightness / 100) * 85;
  const contrastFactor = Math.pow((filters.contrast + 100) / 100, 1.35);
  const satFactor = Math.max(0, 1 + filters.saturation / 100);
  const applyColor = filters.brightness !== 0 || filters.contrast !== 0 || filters.saturation !== 0;

  // Step 1: Optional color adjustments into dst
  if (applyColor) {
    for (let i = 0; i < len; i += 4) {
      let r = (src[i] - 128) * contrastFactor + 128 + brightnessOffset;
      let g = (src[i + 1] - 128) * contrastFactor + 128 + brightnessOffset;
      let b = (src[i + 2] - 128) * contrastFactor + 128 + brightnessOffset;

      if (filters.saturation !== 0) {
        const lum = 0.299 * r + 0.587 * g + 0.114 * b;
        r = lum + (r - lum) * satFactor;
        g = lum + (g - lum) * satFactor;
        b = lum + (b - lum) * satFactor;
      }

      dst[i] = clampByte(r);
      dst[i + 1] = clampByte(g);
      dst[i + 2] = clampByte(b);
      dst[i + 3] = src[i + 3];
    }
  } else {
    dst.set(src);
  }

  const needsSpatial = filters.noiseReduction > 0 || filters.sharpness > 0;
  if (!needsSpatial || width < 3 || height < 3) {
    return dst;
  }

  // Copy intermediate frame once for spatial neighborhood reads
  const work = new Uint8ClampedArray(dst);
  const denoiseStrength = Math.min(1, filters.noiseReduction / 100);
  const denoiseThreshold = 28 + denoiseStrength * 28;
  const sharpenAmount = (filters.sharpness / 100) * 1.15;

  for (let y = 1; y < height - 1; y++) {
    const row = y * width;
    for (let x = 1; x < width - 1; x++) {
      const idx = (row + x) * 4;
      const up = ((y - 1) * width + x) * 4;
      const dn = ((y + 1) * width + x) * 4;
      const lf = (row + x - 1) * 4;
      const rt = (row + x + 1) * 4;

      for (let c = 0; c < 3; c++) {
        const center = work[idx + c];
        const avgCross = (work[up + c] + work[dn + c] + work[lf + c] + work[rt + c]) * 0.25;
        let val = center;

        if (denoiseStrength > 0) {
          const diff = Math.abs(center - avgCross);
          if (diff < denoiseThreshold) {
            const blend = denoiseStrength * (1 - diff / denoiseThreshold) * 0.65;
            val = center * (1 - blend) + avgCross * blend;
          }
        }

        if (sharpenAmount > 0) {
          val = val + (val - avgCross) * sharpenAmount;
        }

        dst[idx + c] = clampByte(val);
      }
    }
  }

  return dst;
}
