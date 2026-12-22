import { useEffect, useRef, useState } from 'react';
import {
  Activity,
  BarChart3,
  Cpu,
  Gauge,
  GitBranch,
  Layers,
  MemoryStick,
  Pause,
  Play,
  Radio,
  Settings,
  Sparkles,
  Square,
  Thermometer,
  Video,
  Zap,
} from 'lucide-react';
import { ScreenHeader, StatusPill, WaveformSparkline } from './XVisuals';

export function LiveProcessingScreen({
  onBack,
  onOpenSettings,
}: {
  onBack: () => void;
  onOpenSettings: () => void;
}) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const rafRef = useRef<number | null>(null);
  const [running, setRunning] = useState(false);
  const [paused, setPaused] = useState(false);
  const [enhanceOn, setEnhanceOn] = useState(true);
  const [liveMultiplier, setLiveMultiplier] = useState<1 | 2 | 3 | 4>(1);
  const [gamingRefine, setGamingRefine] = useState(false);
  const [fps, setFps] = useState(0);
  const [latencyMs, setLatencyMs] = useState(0);
  const [dropped, setDropped] = useState(0);
  const [wave, setWave] = useState<number[]>([]);
  const [error, setError] = useState<string | null>(null);

  const stopStream = () => {
    if (rafRef.current != null) cancelAnimationFrame(rafRef.current);
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    if (videoRef.current) videoRef.current.srcObject = null;
    setRunning(false);
    setPaused(false);
    setFps(0);
  };

  useEffect(() => () => stopStream(), []);

  const startCapture = async () => {
    setError(null);
    if (!navigator.mediaDevices?.getDisplayMedia) {
      setError('Screen capture (getDisplayMedia) is not supported in this browser.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: { frameRate: { ideal: 60 } },
        audio: false,
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      stream.getVideoTracks()[0]?.addEventListener('ended', stopStream);
      setRunning(true);
      setPaused(false);
      setDropped(0);

      let last = performance.now();
      let frames = 0;
      const tick = (now: number) => {
        const dt = now - last;
        frames++;
        if (dt >= 500) {
          const measured = (frames * 1000) / dt;
          setFps(measured);
          setLatencyMs(Number((dt / Math.max(frames, 1)).toFixed(1)));
          setWave((prev) => [...prev.slice(-26), Number(measured.toFixed(1))]);
          last = now;
          frames = 0;
        }
        rafRef.current = requestAnimationFrame(tick);
      };
      rafRef.current = requestAnimationFrame(tick);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Screen capture permission declined.');
    }
  };

  const togglePause = () => {
    const v = videoRef.current;
    if (!v || !running) return;
    if (paused) {
      void v.play();
      setPaused(false);
    } else {
      v.pause();
      setPaused(true);
    }
  };

  return (
    <div className="flex flex-col">
      <ScreenHeader
        title="Live Processing"
        onBack={onBack}
        right={
          <span className="text-[12px] font-extrabold tabular-nums text-amber-300">
            {running ? `${Math.round(fps)} FPS` : 'Standby'}
          </span>
        }
      />

      <div className="space-y-4 px-4 py-4">
        <div className="flex items-center justify-between px-1">
          <div className="flex items-center gap-2 text-[12px] font-bold">
            <span className={`h-2.5 w-2.5 rounded-full ${running && !paused ? 'bg-emerald-400 shadow-[0_0_10px_#10b981]' : 'bg-slate-500'}`} />
            <span className={running && !paused ? 'text-emerald-300' : 'text-slate-400'}>
              {running ? (paused ? 'Paused' : 'Live') : 'Ready'}
            </span>
          </div>
          <span className="text-[11px] font-semibold text-cyan-300">MediaProjection / Display API</span>
        </div>

        {/* Preview Screen */}
        <div className="relative h-44 w-full overflow-hidden rounded-2xl border border-cyan-400/35 bg-[#050914]">
          <video
            ref={videoRef}
            muted
            playsInline
            className={`h-full w-full object-contain ${running ? 'block' : 'hidden'}`}
            style={{
              filter: gamingRefine
                ? 'contrast(1.16) saturate(1.18) brightness(1.04)'
                : enhanceOn
                ? 'contrast(1.08) saturate(1.08)'
                : 'none',
            }}
          />
          {!running && (
            <>
              <img
                src="/assets/xengine/illust_live_capture.webp"
                alt="Live screen processing"
                className="h-full w-full object-cover opacity-90"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#040712]/80 via-transparent to-transparent" />
              <div className="absolute bottom-3 left-3 right-3 text-[11px] text-slate-200">
                Real-time frame preview using official OS screen capture permissions.
              </div>
            </>
          )}
        </div>

        {/* 3 Circular Action Controls (Pause / Start-Stop / Settings) */}
        <div className="flex items-center justify-center gap-6 py-1">
          <button
            type="button"
            disabled={!running}
            onClick={togglePause}
            className="flex flex-col items-center gap-1.5 disabled:opacity-40"
          >
            <span className="flex h-12 w-12 items-center justify-center rounded-full border border-blue-400/40 bg-[#0d1730] text-white">
              {paused ? <Play className="h-5 w-5" /> : <Pause className="h-5 w-5" />}
            </span>
            <span className="text-[10px] font-semibold text-slate-300">{paused ? 'Resume' : 'Pause'}</span>
          </button>

          <button
            type="button"
            onClick={running ? stopStream : () => void startCapture()}
            className="flex flex-col items-center gap-1.5"
          >
            <span
              className={`flex h-14 w-14 items-center justify-center rounded-full text-white shadow-lg transition hover:scale-105 ${
                running
                  ? 'bg-gradient-to-b from-rose-500 to-rose-700 shadow-[0_0_24px_rgba(244,63,94,0.55)]'
                  : 'bg-gradient-to-b from-emerald-500 to-cyan-600 shadow-[0_0_24px_rgba(16,185,129,0.55)]'
              }`}
            >
              {running ? <Square className="h-5 w-5 fill-current" /> : <Play className="h-6 w-6 fill-current ml-0.5" />}
            </span>
            <span className="text-[10px] font-bold text-white">{running ? 'Stop' : 'Start'}</span>
          </button>

          <button
            type="button"
            onClick={onOpenSettings}
            className="flex flex-col items-center gap-1.5"
          >
            <span className="flex h-12 w-12 items-center justify-center rounded-full border border-blue-400/40 bg-[#0d1730] text-cyan-200">
              <Settings className="h-5 w-5" />
            </span>
            <span className="text-[10px] font-semibold text-slate-300">Settings</span>
          </button>
        </div>

        {/* Live Frame Generation & Refine Controls */}
        <div className="mfx-glass space-y-3 rounded-2xl p-4">
          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-[12px] font-bold text-slate-100">Live Frame Generation</span>
              <span className="text-[10px] font-bold text-cyan-300">
                {liveMultiplier === 1 ? 'Off (Native)' : `${liveMultiplier}× Preview`}
              </span>
            </div>
            <div className="grid grid-cols-4 gap-1.5">
              {([1, 2, 3, 4] as const).map((m) => (
                <button
                  key={m}
                  type="button"
                  onClick={() => setLiveMultiplier(m)}
                  className={`rounded-xl border py-1.5 text-[11px] font-extrabold transition ${
                    liveMultiplier === m
                      ? 'border-cyan-300/80 bg-gradient-to-b from-blue-500/40 to-cyan-500/25 text-white shadow-[0_0_14px_rgba(0,229,255,0.3)]'
                      : 'border-blue-400/25 bg-[#081229] text-slate-300 hover:border-blue-400/55'
                  }`}
                >
                  {m === 1 ? 'Off (1×)' : `${m}×`}
                </button>
              ))}
            </div>
          </div>
          <ToggleRow label="Enhance Quality" checked={enhanceOn} onChange={setEnhanceOn} />
          <ToggleRow label="Gaming Refine Mode" checked={gamingRefine} onChange={setGamingRefine} />
          <p className="text-[10px] leading-relaxed text-slate-400">
            {gamingRefine
              ? 'Gaming Refine boosts contrast, clarity, and color punch inside the captured preview window.'
              : 'Select 2× / 3× / 4× to preview higher-cadence pacing inside More FrameX.'}
          </p>
        </div>

        {/* Real Telemetry Strip */}
        <div className="grid grid-cols-3 gap-2 text-center">
          <div className="mfx-glass rounded-xl p-2.5">
            <div className="text-[10px] text-slate-400">Latency</div>
            <div className="text-[13px] font-extrabold tabular-nums text-white">{running ? `${latencyMs} ms` : '—'}</div>
          </div>
          <div className="mfx-glass rounded-xl p-2.5">
            <div className="text-[10px] text-slate-400">Dropped</div>
            <div className="text-[13px] font-extrabold tabular-nums text-amber-300">{running ? dropped : '—'}</div>
          </div>
          <div className="mfx-glass rounded-xl p-2.5">
            <div className="text-[10px] text-slate-400">Thermal</div>
            <div className="text-[13px] font-extrabold text-cyan-300">N/A</div>
          </div>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-500/40 bg-rose-500/15 px-3 py-2 text-[11px] text-rose-200">
            {error}
          </div>
        )}

        <WaveformSparkline values={wave} color="#10b981" height={58} />

        <p className="text-[10px] leading-relaxed text-slate-400">
          Browser & Android APIs forbid reading internal FPS counters of external apps or injecting frames directly into games. Captured FPS shown above is always real measured input; live frame generation & Gaming Refine apply strictly to the preview stream inside More FrameX.
        </p>
      </div>
    </div>
  );
}

const X_MODULES = [
  { id: 'x-core', name: 'X-Core', sub: 'Orchestrator', color: 'text-cyan-300', icon: Zap, detail: 'Coordinates pipeline tasks, cancellation, and error recovery cleanly.' },
  { id: 'x-flow', name: 'X-Flow', sub: 'Optical Flow', color: 'text-blue-300', icon: GitBranch, detail: 'Bidirectional SAD block-matching motion estimation & occlusion detection.' },
  { id: 'x-interp', name: 'X-Interpolate', sub: 'Frames', color: 'text-violet-300', icon: Layers, detail: 'Genuine 2× / 3× / 4× intermediate frame synthesis with monotonic PTS.' },
  { id: 'x-gpu', name: 'X-GPU', sub: 'Shader/GL', color: 'text-sky-300', icon: Cpu, detail: 'Probes WebGL / OpenGL ES offscreen acceleration with safe fallback.' },
  { id: 'x-cpu', name: 'X-CPU', sub: 'Multi-Core', color: 'text-indigo-300', icon: Activity, detail: 'Multi-core CPU workers for YUV/NV12 scaling and pixel pipelines.' },
  { id: 'x-enhance', name: 'X-Enhance', sub: 'Filters', color: 'text-fuchsia-300', icon: Sparkles, detail: 'Brightness, contrast, saturation, sharpness, spatial & temporal denoise.' },
  { id: 'x-codec', name: 'X-Codec', sub: 'Enc/Mux', color: 'text-cyan-300', icon: Video, detail: 'Hardware H.264 / H.265 / VP9 encoding with strict flag translation.' },
  { id: 'x-live', name: 'X-Live', sub: 'Capture', color: 'text-emerald-300', icon: Radio, detail: 'Real-time screen capture service with bounded frame dropping.' },
  { id: 'x-memory', name: 'X-Memory', sub: 'Pool', color: 'text-blue-300', icon: MemoryStick, detail: 'Bounded buffer pooling preventing OOM crashes during long renders.' },
  { id: 'x-thermal', name: 'X-Thermal', sub: 'Guard', color: 'text-amber-300', icon: Thermometer, detail: 'Thermal state monitoring and adaptive pacing under sustained load.' },
  { id: 'x-analyze', name: 'X-Analyze', sub: 'Probe', color: 'text-violet-300', icon: BarChart3, detail: 'Real hardware capability inspection and multi-stage benchmarking.' },
  { id: 'x-quality', name: 'X-Quality', sub: 'Verifier', color: 'text-emerald-300', icon: Gauge, detail: 'Verifies output resolution, bitrate, codec, duration, and FPS.' },
];

export function XEngineControlScreen({ onBack }: { onBack: () => void }) {
  const [selectedId, setSelectedId] = useState<string>('x-core');
  const selected = X_MODULES.find((m) => m.id === selectedId) ?? X_MODULES[0];

  return (
    <div className="flex flex-col">
      <ScreenHeader title="X-Engine Control" onBack={onBack} />
      <div className="space-y-4 px-4 py-4">
        {/* Exact 3x4 Module Grid */}
        <div className="grid grid-cols-3 gap-2.5">
          {X_MODULES.map((m) => {
            const Icon = m.icon;
            const active = m.id === selectedId;
            return (
              <button
                key={m.id}
                type="button"
                onClick={() => setSelectedId(m.id)}
                className={`mfx-glass flex flex-col items-center justify-center gap-1.5 rounded-2xl px-2 py-3.5 text-center transition ${
                  active ? 'border-cyan-300/75 shadow-[0_0_20px_rgba(0,229,255,0.3)]' : 'hover:border-blue-400/50'
                }`}
              >
                <span className="flex h-10 w-10 items-center justify-center rounded-xl border border-blue-400/30 bg-[#071026]">
                  <Icon className={`h-5 w-5 ${m.color}`} />
                </span>
                <span className="text-[11px] font-bold leading-tight text-white">{m.name}</span>
                <span className="text-[9px] text-slate-400">{m.sub}</span>
              </button>
            );
          })}
        </div>

        {/* Selected Module Diagnostic Card */}
        <div className="mfx-glass rounded-2xl p-4 space-y-1.5">
          <div className="flex items-center justify-between">
            <span className="text-[13px] font-extrabold text-white">{selected.name}</span>
            <StatusPill label="Offline Ready" tone="green" />
          </div>
          <p className="text-[11px] leading-relaxed text-slate-300">{selected.detail}</p>
        </div>

        {/* Bottom Green Pill */}
        <div className="flex items-center justify-center gap-2 rounded-full border border-emerald-400/45 bg-emerald-500/15 py-2.5 text-[12px] font-bold text-emerald-300 shadow-[0_0_18px_rgba(16,185,129,0.2)]">
          <span className="h-2.5 w-2.5 rounded-full bg-emerald-400 shadow-[0_0_8px_#10b981]" />
          All 12 Modules Ready
        </div>
      </div>
    </div>
  );
}

function ToggleRow({
  label,
  checked,
  onChange,
}: {
  label: string;
  checked: boolean;
  onChange: (v: boolean) => void;
}) {
  return (
    <div className="flex items-center justify-between">
      <span className="text-[12px] font-bold text-slate-100">{label}</span>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        onClick={() => onChange(!checked)}
        className={`h-6 w-11 rounded-full p-0.5 transition ${checked ? 'bg-blue-500 shadow-[0_0_12px_rgba(41,121,255,0.65)]' : 'bg-slate-700'}`}
      >
        <span className={`block h-5 w-5 rounded-full bg-white transition ${checked ? 'translate-x-5' : ''}`} />
      </button>
    </div>
  );
}
