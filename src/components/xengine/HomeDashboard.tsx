import { ChevronRight, Cpu, Film, Monitor, Play, Settings, Sparkles } from 'lucide-react';
import type { HardwareVideoCapabilities, ProcessingJob } from '../../types/models';
import { XEngineOrbCard } from './XVisuals';

export function HomeDashboardView({
  history,
  capabilities,
  activeProfileName,
  onStartProcessing,
  onOpenLive,
  onOpenEnhancement,
  onOpenMonitor,
  onOpenHistory,
  onOpenSettings,
  onOpenEngine,
}: {
  history: ProcessingJob[];
  capabilities: HardwareVideoCapabilities | null;
  activeProfileName: string;
  onStartProcessing: () => void;
  onOpenLive: () => void;
  onOpenEnhancement: () => void;
  onOpenMonitor: () => void;
  onOpenHistory: () => void;
  onOpenSettings: () => void;
  onOpenEngine: () => void;
}) {
  const recent = history.slice(0, 3);

  const tiles = [
    {
      label: 'Video\nProcess',
      icon: <Film className="h-6 w-6 text-cyan-300" />,
      glow: 'hover:border-cyan-400/60',
      onClick: onStartProcessing,
    },
    {
      label: 'Live\nProcessing',
      icon: <Monitor className="h-6 w-6 text-blue-300" />,
      glow: 'hover:border-blue-400/60',
      onClick: onOpenLive,
    },
    {
      label: 'Enhancement',
      icon: <Sparkles className="h-6 w-6 text-violet-300" />,
      glow: 'hover:border-violet-400/60',
      onClick: onOpenEnhancement,
    },
    {
      label: 'Monitor',
      icon: <Cpu className="h-6 w-6 text-emerald-300" />,
      glow: 'hover:border-emerald-400/60',
      onClick: onOpenMonitor,
    },
  ];

  return (
    <div className="flex flex-col gap-4 px-4 py-4">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-[20px] font-extrabold tracking-tight text-white">Hello, User!</h1>
          <p className="text-[12px] text-slate-300">Welcome to More FrameX · {activeProfileName}</p>
        </div>
        <button
          type="button"
          onClick={onOpenSettings}
          aria-label="Open settings"
          className="flex h-10 w-10 items-center justify-center rounded-2xl border border-blue-500/30 bg-[#0d1730]/85 text-cyan-200 hover:border-cyan-400/60"
        >
          <Settings className="h-5 w-5" />
        </button>
      </div>

      {/* Central X-ENGINE Hero */}
      <button
        type="button"
        onClick={onOpenEngine}
        className="w-full rounded-3xl border border-blue-500/30 bg-[#070e22]/85 p-1 transition hover:border-cyan-400/50"
      >
        <XEngineOrbCard
          statusLabel={capabilities ? `${capabilities.maxSupportedHeight}p / ${capabilities.maxSupportedFps} FPS` : 'Ready'}
          sublabel="Offline Core"
          active={false}
        />
      </button>

      {/* Primary Gradient Start Processing Button */}
      <button
        type="button"
        onClick={onStartProcessing}
        className="mfx-cta flex w-full items-center justify-center gap-2 rounded-full py-3.5 text-[15px] font-bold text-white transition"
      >
        <span>Start Processing</span>
        <Play className="h-4 w-4 fill-current" />
      </button>

      {/* 2x2 Feature Card Grid */}
      <div className="grid grid-cols-2 gap-3">
        {tiles.map((t) => (
          <button
            key={t.label}
            type="button"
            onClick={t.onClick}
            className={`mfx-glass flex flex-col items-center justify-center gap-2 rounded-2xl py-5 text-center transition ${t.glow}`}
          >
            <span className="flex h-11 w-11 items-center justify-center rounded-2xl border border-blue-400/25 bg-[#081229]/90 shadow-[0_0_16px_rgba(41,121,255,0.22)]">
              {t.icon}
            </span>
            <span className="whitespace-pre-line text-[12px] font-bold leading-tight text-slate-100">
              {t.label}
            </span>
          </button>
        ))}
      </div>

      {/* Recent Projects */}
      <div className="space-y-2 pt-1">
        <div className="flex items-center justify-between">
          <span className="text-[13px] font-bold text-white">Recent Projects</span>
          <button
            type="button"
            onClick={onOpenHistory}
            className="text-[11px] font-semibold text-cyan-300 hover:underline"
          >
            See All ›
          </button>
        </div>
        {recent.length === 0 ? (
          <button
            type="button"
            onClick={onStartProcessing}
            className="mfx-glass flex w-full items-center gap-3 rounded-2xl p-3 text-left transition hover:border-cyan-400/45"
          >
            <img
              src="/assets/xengine/illust_interpolation.webp"
              alt="Start project"
              className="h-12 w-16 rounded-xl object-cover ring-1 ring-blue-400/30"
            />
            <div className="min-w-0 flex-1">
              <div className="text-[13px] font-bold text-white">No processed videos yet</div>
              <div className="text-[11px] text-slate-400">Import a clip or test synthetic 2×/3×/4×</div>
            </div>
            <ChevronRight className="h-4 w-4 text-slate-400" />
          </button>
        ) : (
          recent.map((job) => (
            <button
              key={job.id}
              type="button"
              onClick={onOpenHistory}
              className="mfx-glass flex w-full items-center gap-3 rounded-2xl p-2.5 text-left transition hover:border-cyan-400/45"
            >
              <img
                src="/assets/xengine/illust_enhancement_split.webp"
                alt={job.videoName}
                className="h-12 w-16 rounded-xl object-cover ring-1 ring-blue-400/30"
              />
              <div className="min-w-0 flex-1">
                <div className="truncate text-[13px] font-bold text-white">{job.videoName}</div>
                <div className="text-[11px] text-cyan-300">
                  {job.fpsMultiplier}× · {job.outputResolution} · {job.measuredProcessingFps.toFixed(1)} FPS
                </div>
              </div>
              <ChevronRight className="h-4 w-4 text-slate-400" />
            </button>
          ))
        )}
      </div>
    </div>
  );
}
