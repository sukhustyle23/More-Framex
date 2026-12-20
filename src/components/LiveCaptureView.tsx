import React, { useEffect, useRef, useState } from 'react';
import { Monitor, Pause, Play, Square } from 'lucide-react';
import { applyEnhancementFilters, blendFrames } from '../engine/motionMath';
import type { PerformanceProfile } from '../types/models';
import { applyRedmiSafetyClamp, fitWithinResolution } from '../utils/appLogic';

interface LiveCaptureViewProps {
  activeProfile: PerformanceProfile;
  redmiSafeMode: boolean;
}

type CaptureState = 'idle' | 'capturing' | 'paused' | 'denied' | 'unsupported' | 'error';

export function LiveCaptureView({ activeProfile, redmiSafeMode }: LiveCaptureViewProps) {
  const effective = applyRedmiSafetyClamp(activeProfile.config, redmiSafeMode);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const rafRef = useRef<number | null>(null);
  const pausedRef = useRef(false);
  const prevBytesRef = useRef<Uint8ClampedArray | null>(null);
  const frameStatsRef = useRef({ frames: 0, dropped: 0, lastWindow: 0 });

  const [state, setState] = useState<CaptureState>(() =>
    typeof navigator !== 'undefined' &&
    'mediaDevices' in navigator &&
    typeof (navigator.mediaDevices as Partial<MediaDevices> | undefined)?.getDisplayMedia === 'function'
      ? 'idle'
      : 'unsupported'
  );
  const [errorText, setErrorText] = useState<string | null>(null);
  const [resolutionLabel, setResolutionLabel] = useState<string>('—');
  const [measuredFps, setMeasuredFps] = useState<number>(0);
  const [droppedFrames, setDroppedFrames] = useState<number>(0);
  const [applyBlend, setApplyBlend] = useState(effective.interpolationMode === 'frame_blend');

  const releaseAllResources = () => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((track) => track.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.pause();
      videoRef.current.srcObject = null;
    }
    prevBytesRef.current = null;
    pausedRef.current = false;
  };

  useEffect(() => {
    return () => releaseAllResources();
  }, []);

  const startRenderLoop = () => {
    const workCanvas = document.createElement('canvas');
    const workCtx = workCanvas.getContext('2d', { willReadFrequently: true });
    let lastDraw = 0;
    const minIntervalMs = 1000 / Math.max(10, effective.targetFpsCap);

    frameStatsRef.current = { frames: 0, dropped: 0, lastWindow: performance.now() };

    const loop = (now: number) => {
      if (!streamRef.current) return;
      rafRef.current = requestAnimationFrame(loop);

      if (pausedRef.current) return;

      const video = videoRef.current;
      const outCanvas = canvasRef.current;
      if (!video || !outCanvas || video.readyState < 2 || !workCtx) return;

      if (now - lastDraw < minIntervalMs) return;
      lastDraw = now;

      const dims = fitWithinResolution(video.videoWidth, video.videoHeight, effective.resolutionCap);
      if (workCanvas.width !== dims.width || workCanvas.height !== dims.height) {
        workCanvas.width = dims.width;
        workCanvas.height = dims.height;
        outCanvas.width = dims.width;
        outCanvas.height = dims.height;
        prevBytesRef.current = null;
        setResolutionLabel(`${dims.width}×${dims.height}`);
      }

      const outCtx = outCanvas.getContext('2d');
      if (!outCtx) return;

      const frameStart = performance.now();
      workCtx.drawImage(video, 0, 0, dims.width, dims.height);
      const image = workCtx.getImageData(0, 0, dims.width, dims.height);
      let processed: Uint8ClampedArray<ArrayBufferLike> = image.data;

      if (applyBlend && prevBytesRef.current && prevBytesRef.current.length === image.data.length) {
        processed = blendFrames(prevBytesRef.current, image.data, 0.5);
      }
      prevBytesRef.current = new Uint8ClampedArray(image.data);

      const filtered = applyEnhancementFilters(processed, dims.width, dims.height, effective.filters);
      outCtx.putImageData(new ImageData(new Uint8ClampedArray(filtered), dims.width, dims.height), 0, 0);

      const frameCost = performance.now() - frameStart;
      if (frameCost > minIntervalMs) frameStatsRef.current.dropped++;
      frameStatsRef.current.frames++;

      if (now - frameStatsRef.current.lastWindow >= 1000) {
        const dt = (now - frameStatsRef.current.lastWindow) / 1000;
        setMeasuredFps(Number((frameStatsRef.current.frames / dt).toFixed(1)));
        setDroppedFrames(frameStatsRef.current.dropped);
        frameStatsRef.current.frames = 0;
        frameStatsRef.current.lastWindow = now;
      }
    };

    rafRef.current = requestAnimationFrame(loop);
  };

  const handleStart = async () => {
    setErrorText(null);
    if (
      !('mediaDevices' in navigator) ||
      typeof (navigator.mediaDevices as Partial<MediaDevices> | undefined)?.getDisplayMedia !== 'function'
    ) {
      setState('unsupported');
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: {
          frameRate: { ideal: effective.targetFpsCap, max: effective.targetFpsCap },
        },
        audio: false,
      });
      streamRef.current = stream;

      const video = videoRef.current;
      if (video) {
        video.srcObject = stream;
        await video.play();
      }

      const track = stream.getVideoTracks()[0];
      if (track) {
        track.onended = () => {
          releaseAllResources();
          setState('idle');
          setMeasuredFps(0);
        };
      }

      pausedRef.current = false;
      setState('capturing');
      setDroppedFrames(0);
      startRenderLoop();
    } catch (err) {
      releaseAllResources();
      const name = err instanceof DOMException ? err.name : '';
      if (name === 'NotAllowedError' || name === 'AbortError') {
        setState('denied');
        setErrorText('Screen capture permission was declined or cancelled by the user.');
      } else {
        setState('error');
        setErrorText(err instanceof Error ? err.message : 'Unable to start screen capture.');
      }
    }
  };

  const handlePauseToggle = () => {
    if (state === 'capturing') {
      pausedRef.current = true;
      setState('paused');
    } else if (state === 'paused') {
      pausedRef.current = false;
      setState('capturing');
    }
  };

  const handleStop = () => {
    releaseAllResources();
    setState('idle');
    setMeasuredFps(0);
    setResolutionLabel('—');
  };

  return (
    <div className="space-y-6">
      <video ref={videoRef} muted playsInline className="hidden" />

      <section className="flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-0.5">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Live Screen Capture & Processing
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Browser capture uses the official getDisplayMedia consent flow. Native Android uses MediaProjection with a foreground service.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {state === 'idle' || state === 'denied' || state === 'error' ? (
            <button
              type="button"
              onClick={handleStart}
              className="inline-flex items-center gap-2 rounded-md bg-sky-600 px-4 py-2 text-sm font-medium text-white hover:bg-sky-700 cursor-pointer whitespace-nowrap"
            >
              <Play className="h-4 w-4" aria-hidden="true" />
              <span>Start Capture</span>
            </button>
          ) : state === 'capturing' || state === 'paused' ? (
            <>
              <button
                type="button"
                onClick={handlePauseToggle}
                className="inline-flex items-center gap-2 rounded-md border border-slate-300 dark:border-slate-700 px-3.5 py-2 text-sm font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
              >
                {state === 'paused' ? <Play className="h-4 w-4" /> : <Pause className="h-4 w-4" />}
                <span>{state === 'paused' ? 'Resume' : 'Pause'}</span>
              </button>
              <button
                type="button"
                onClick={handleStop}
                className="inline-flex items-center gap-2 rounded-md bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700 cursor-pointer"
              >
                <Square className="h-4 w-4" aria-hidden="true" />
                <span>Stop</span>
              </button>
            </>
          ) : null}
        </div>
      </section>

      {/* Android & OS Limitation Banner */}
      <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-4 py-3 text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
        <strong className="text-slate-900 dark:text-slate-100 font-medium">Platform limit:</strong> Neither Android nor web browsers allow an app to inject interpolated frames into another game’s rendering pipeline. Capture processes frames only inside More FrameX’s preview surface and releases all tracks immediately on Stop.
      </div>

      {errorText && (
        <div role="alert" className="rounded-md border border-amber-300 dark:border-amber-900/70 bg-amber-50 dark:bg-amber-950/30 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
          {errorText}
        </div>
      )}

      {/* Live metrics */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-4 py-3">
          <p className="text-xs text-slate-500 dark:text-slate-400">Capture State</p>
          <p className="mt-1 text-sm font-semibold capitalize text-slate-900 dark:text-slate-100">{state}</p>
        </div>
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-4 py-3">
          <p className="text-xs text-slate-500 dark:text-slate-400">Processing Resolution</p>
          <p className="mt-1 font-mono text-sm tabular-nums font-semibold text-slate-900 dark:text-slate-100">{resolutionLabel}</p>
        </div>
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-4 py-3">
          <p className="text-xs text-slate-500 dark:text-slate-400">Measured Rate</p>
          <p className="mt-1 font-mono text-sm tabular-nums font-semibold text-slate-900 dark:text-slate-100">{measuredFps} fps</p>
        </div>
        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-4 py-3">
          <p className="text-xs text-slate-500 dark:text-slate-400">Over-Budget Frames</p>
          <p className="mt-1 font-mono text-sm tabular-nums font-semibold text-slate-900 dark:text-slate-100">{droppedFrames}</p>
        </div>
      </div>

      {/* Preview surface */}
      <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-2 px-4 py-3 border-b border-slate-200 dark:border-slate-800 text-xs">
          <span className="text-slate-600 dark:text-slate-400">
            Active profile: <strong className="text-slate-900 dark:text-slate-100">{activeProfile.name}</strong> · Cap {effective.resolutionCap}p @ {effective.targetFpsCap} fps
          </span>
          <label className="inline-flex items-center gap-2 text-slate-700 dark:text-slate-300 cursor-pointer">
            <input
              type="checkbox"
              checked={applyBlend}
              onChange={(e) => setApplyBlend(e.target.checked)}
              className="h-4 w-4 rounded border-slate-300 text-sky-600"
            />
            <span>Apply linear frame blend (fallback)</span>
          </label>
        </div>

        <div className="relative bg-slate-950 min-h-[300px] flex items-center justify-center">
          <canvas
            ref={canvasRef}
            data-testid="live-capture-canvas"
            className={`w-full h-auto max-h-[500px] object-contain ${state === 'capturing' || state === 'paused' ? 'block' : 'hidden'}`}
          />
          {state !== 'capturing' && state !== 'paused' && (
            <div className="text-center px-6 py-16 space-y-3">
              <Monitor className="h-10 w-10 text-slate-500 mx-auto" aria-hidden="true" />
              <div className="space-y-1 max-w-md mx-auto">
                <p className="text-sm font-medium text-slate-100">
                  {state === 'unsupported'
                    ? 'Screen capture is not supported in this browser environment'
                    : 'Ready to capture a screen, window, or tab'}
                </p>
                <p className="text-xs text-slate-400 leading-relaxed">
                  {state === 'unsupported'
                    ? 'Use Chrome, Edge, or Firefox on desktop, or build the native Android APK using ScreenCaptureService.kt (MediaProjection API).'
                    : 'Clicking Start Capture asks your browser for temporary permission. No frames are uploaded or recorded in the background.'}
                </p>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
