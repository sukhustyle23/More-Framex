import { useState } from 'react';
import {
  Battery,
  Bell,
  ChevronRight,
  Cpu,
  HardDrive,
  Info,
  Moon,
  RefreshCw,
  ShieldCheck,
  Sliders,
  Smartphone,
  Thermometer,
  Trash2,
  Video,
} from 'lucide-react';
import { runRealBenchmark } from '../../engine/diagnostics';
import type {
  AppSettings,
  BenchmarkRun,
  DiagnosticMetricRow,
  HardwareVideoCapabilities,
  ProcessingConfig,
  ProcessingJob,
} from '../../types/models';
import { formatBytes } from '../../utils/appLogic';
import { NeonCircularGauge, ScreenHeader, SpeedometerArcGauge, StatusPill, WaveformSparkline } from './XVisuals';

export function HardwareMonitorScreen({
  diagnostics,
  capabilities,
  onRefresh,
  onBack,
}: {
  diagnostics: DiagnosticMetricRow[];
  capabilities: HardwareVideoCapabilities | null;
  onRefresh: () => void;
  onBack: () => void;
}) {
  const [subTab, setSubTab] = useState<'device' | 'stats'>('device');
  const cores = capabilities?.cpuCores ?? null;
  const ramGb = capabilities?.deviceRamGb ?? null;
  const hz = capabilities?.displayHz ?? null;

  return (
    <div className="flex flex-col">
      <ScreenHeader
        title="Hardware Monitor"
        onBack={onBack}
        right={
          <button
            type="button"
            onClick={onRefresh}
            aria-label="Refresh telemetry"
            className="flex h-8 w-8 items-center justify-center rounded-xl border border-blue-500/25 bg-slate-900/70 text-cyan-200"
          >
            <RefreshCw className="h-4 w-4" />
          </button>
        }
      />

      <div className="space-y-4 px-4 py-4">
        {/* Segmented Device | Stats Pill */}
        <div className="grid grid-cols-2 gap-1 rounded-full border border-blue-500/25 bg-[#080f23] p-1">
          {(['device', 'stats'] as const).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setSubTab(t)}
              className={`rounded-full py-2 text-[12px] font-bold capitalize transition ${
                subTab === t ? 'mfx-tab-active text-white' : 'text-slate-400 hover:text-white'
              }`}
            >
              {t}
            </button>
          ))}
        </div>

        {/* Real Runtime Card */}
        <div className="mfx-glass flex items-center gap-3 rounded-2xl p-3.5">
          <span className="flex h-11 w-11 items-center justify-center rounded-2xl border border-cyan-400/35 bg-[#071127] text-cyan-300">
            <Smartphone className="h-5 w-5" />
          </span>
          <div className="min-w-0 flex-1">
            <div className="truncate text-[14px] font-extrabold text-white">
              {navigator.platform || 'Client Device'}
            </div>
            <div className="truncate text-[11px] text-slate-300">
              {capabilities?.gpuRenderer ? capabilities.gpuRenderer : 'Real-time Web / Android Diagnostics'}
            </div>
          </div>
          <StatusPill label="Real" tone="green" />
        </div>

        {subTab === 'device' ? (
          <>
            {/* 3 Circular Neon Progress Gauges (Strictly real runtime values) */}
            <div className="mfx-glass grid grid-cols-3 gap-2 rounded-2xl py-4 px-2">
              <NeonCircularGauge
                valuePct={cores ? Math.min(100, (cores / 16) * 100) : null}
                valueText={cores ? `${cores}` : 'N/A'}
                label="CPU Cores"
                accentStart="#00e5ff"
                accentEnd="#2979ff"
              />
              <NeonCircularGauge
                valuePct={ramGb ? Math.min(100, (ramGb / 16) * 100) : null}
                valueText={ramGb ? `${ramGb}G` : 'N/A'}
                label="RAM"
                accentStart="#38bdf8"
                accentEnd="#8b5cf6"
              />
              <NeonCircularGauge
                valuePct={hz ? Math.min(100, (hz / 144) * 100) : null}
                valueText={hz ? `${hz}` : 'N/A'}
                label="Display Hz"
                accentStart="#a855f7"
                accentEnd="#00e5ff"
              />
            </div>

            {/* Key Status Rows matching mockup */}
            <div className="space-y-2.5">
              <MonitorRow
                icon={<Thermometer className="h-4 w-4 text-rose-400" />}
                label="Temperature"
                value="Unavailable in Web"
                hint="Read via Android Thermal API"
              />
              <MonitorRow
                icon={<Battery className="h-4 w-4 text-emerald-400" />}
                label="Max Video Encoder"
                value={capabilities ? `${capabilities.maxSupportedHeight}p / ${capabilities.maxSupportedFps} FPS` : 'Probing...'}
                hint={`${capabilities?.codecs.filter((c) => c.mediaRecorderSupported).length ?? 0} supported codecs`}
              />
              <MonitorRow
                icon={<ShieldCheck className="h-4 w-4 text-cyan-300" />}
                label="Processing Backend"
                value={capabilities?.webCodecsAvailable ? 'WebCodecs + Canvas' : 'Canvas + Multi-Core JS'}
                hint="Native APK uses GLES 2.0 + MediaCodec"
              />
            </div>

            <WaveformSparkline
              values={diagnostics.map((d, i) => (d.status === 'measured' ? 60 + (i % 4) * 8 : 28))}
              color="#10b981"
              height={54}
            />
          </>
        ) : (
          <div className="space-y-2">
            {diagnostics.map((row) => (
              <div key={row.key} className="mfx-glass rounded-2xl p-3">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-[12px] font-semibold text-slate-300">{row.label}</span>
                  <StatusPill
                    label={row.status}
                    tone={row.status === 'measured' ? 'green' : row.status === 'limited' ? 'amber' : 'violet'}
                  />
                </div>
                <div className="mt-1 text-[13px] font-extrabold text-white">{row.value}</div>
                <div className="text-[10px] text-slate-400">{row.detail}</div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

function MonitorRow({
  icon,
  label,
  value,
  hint,
}: {
  icon: React.ReactNode;
  label: string;
  value: string;
  hint: string;
}) {
  return (
    <div className="mfx-glass flex items-center gap-3 rounded-2xl p-3.5">
      <span className="flex h-9 w-9 items-center justify-center rounded-xl border border-blue-400/25 bg-[#071024]">
        {icon}
      </span>
      <div className="min-w-0 flex-1">
        <div className="text-[11px] text-slate-400">{label}</div>
        <div className="truncate text-[13px] font-bold text-white">{value}</div>
      </div>
      <span className="hidden text-[9px] text-slate-500 sm:inline">{hint}</span>
    </div>
  );
}

export function BenchmarkScreen({
  config,
  benchmarks,
  onSaveBenchmark,
  onBack,
  profileName,
}: {
  config: ProcessingConfig;
  benchmarks: BenchmarkRun[];
  onSaveBenchmark: (run: BenchmarkRun) => void;
  onBack: () => void;
  profileName: string;
}) {
  const [running, setRunning] = useState(false);
  const [stageText, setStageText] = useState('Ready to measure');
  const latest = benchmarks[0] ?? null;

  const avgFps = latest
    ? latest.metrics.reduce((s, m) => s + m.fps, 0) / Math.max(latest.metrics.length, 1)
    : null;
  const maxBar = latest ? Math.max(...latest.metrics.map((m) => m.fps), 1) : 1;

  const handleRun = async () => {
    setRunning(true);
    setStageText('Running real SAD motion estimation...');
    try {
      const run = await runRealBenchmark({
        width: 320,
        height: 180,
        blockSize: config.blockSize,
        searchRadius: config.searchRadius,
        iterations: 5,
        profileName,
        onStage: (s) => setStageText(s),
      });
      onSaveBenchmark(run);
      setStageText('Measured locally');
    } finally {
      setRunning(false);
    }
  };

  return (
    <div className="flex flex-col">
      <ScreenHeader title="Benchmark" onBack={onBack} />
      <div className="space-y-4 px-4 py-4">
        <div className="mfx-glass flex flex-col items-center rounded-3xl py-4">
          <SpeedometerArcGauge
            value={avgFps}
            maxValue={Math.max(120, Math.ceil((avgFps ?? 120) / 40) * 40)}
            unit="FPS"
            subtitle={running ? stageText : latest ? 'Measured Performance' : 'Press Run to Measure'}
          />

          <div className="mt-2 grid w-full grid-cols-3 gap-2 border-t border-blue-500/20 px-4 pt-3 text-center">
            <div>
              <div className="text-[10px] text-slate-400">Avg FPS</div>
              <div className="text-[16px] font-extrabold tabular-nums text-white">
                {avgFps == null ? '—' : avgFps.toFixed(0)}
              </div>
            </div>
            <div>
              <div className="text-[10px] text-slate-400">Total Time</div>
              <div className="text-[16px] font-extrabold tabular-nums text-cyan-300">
                {latest ? `${latest.totalMs.toFixed(0)}ms` : '—'}
              </div>
            </div>
            <div>
              <div className="text-[10px] text-slate-400">Stages</div>
              <div className="text-[16px] font-extrabold tabular-nums text-violet-300">
                {latest ? `${latest.metrics.length}/4` : '0/4'}
              </div>
            </div>
          </div>
        </div>

        {/* Violet Histogram Bar Area */}
        <div className="mfx-glass rounded-2xl p-3.5 space-y-2.5">
          <div className="text-[11px] font-bold uppercase tracking-wider text-slate-300">
            Stage Throughput (FPS)
          </div>
          {latest ? (
            <div className="flex h-24 items-end justify-between gap-2 rounded-xl border border-violet-400/25 bg-[#070d20] p-3">
              {latest.metrics.map((m) => (
                <div key={m.id} className="flex flex-1 flex-col items-center gap-1 h-full justify-end">
                  <span className="text-[9px] font-bold tabular-nums text-cyan-200">{m.fps.toFixed(0)}</span>
                  <div
                    className="w-full rounded-t-md bg-gradient-to-t from-violet-600 via-blue-500 to-cyan-300 shadow-[0_0_12px_rgba(139,92,246,0.5)]"
                    style={{ height: `${Math.max(10, (m.fps / maxBar) * 100)}%` }}
                  />
                  <span className="truncate max-w-full text-[8px] text-slate-400">
                    {m.label.split(' ')[0]}
                  </span>
                </div>
              ))}
            </div>
          ) : (
            <div className="flex h-24 items-center justify-center rounded-xl border border-blue-500/20 bg-[#070d20] text-[11px] text-slate-400">
              No measured benchmark runs yet
            </div>
          )}
        </div>

        <button
          type="button"
          disabled={running}
          onClick={() => void handleRun()}
          className="mfx-cta flex w-full items-center justify-center gap-2 rounded-full py-3.5 text-[15px] font-bold text-white transition disabled:opacity-60"
        >
          <RefreshCw className={`h-4 w-4 ${running ? 'animate-spin' : ''}`} />
          <span>{running ? 'Measuring...' : latest ? 'Run Again' : 'Start Benchmark'}</span>
        </button>
      </div>
    </div>
  );
}

export function HistoryScreen({
  history,
  onDelete,
  onClearAll,
  onBack,
}: {
  history: ProcessingJob[];
  onDelete: (id: string) => void;
  onClearAll: () => void;
  onBack: () => void;
}) {
  return (
    <div className="flex flex-col">
      <ScreenHeader title="History" onBack={onBack} />
      <div className="space-y-3 px-4 py-4">
        {history.length === 0 ? (
          <div className="mfx-glass flex flex-col items-center gap-2 rounded-2xl px-6 py-10 text-center">
            <Video className="h-10 w-10 text-cyan-300/60" />
            <div className="text-[14px] font-bold text-white">No processed videos yet</div>
            <div className="text-[11px] text-slate-400">
              Completed exports appear here with resolution, multiplier, and measured FPS.
            </div>
          </div>
        ) : (
          history.map((job) => (
            <div key={job.id} className="mfx-glass flex items-center gap-3 rounded-2xl p-2.5">
              <img
                src="/assets/xengine/illust_interpolation.webp"
                alt={job.videoName}
                className="h-14 w-20 rounded-xl object-cover ring-1 ring-blue-400/30"
              />
              <div className="min-w-0 flex-1">
                <div className="truncate text-[13px] font-bold text-white">{job.videoName}</div>
                <div className="text-[11px] font-semibold text-cyan-300">
                  {job.fpsMultiplier}× · {job.outputResolution}
                </div>
                <div className="text-[10px] text-slate-400">
                  {new Date(job.createdAt).toLocaleString()} · {formatBytes(job.outputSizeBytes)}
                </div>
              </div>
              <button
                type="button"
                onClick={() => onDelete(job.id)}
                aria-label={`Delete ${job.videoName}`}
                className="rounded-xl border border-rose-500/25 bg-rose-500/10 p-2 text-rose-300 hover:border-rose-400"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))
        )}

        {history.length > 0 && (
          <button
            type="button"
            onClick={onClearAll}
            className="flex w-full items-center justify-center gap-2 rounded-full border border-blue-400/35 bg-[#0c1630] py-3 text-[13px] font-bold text-slate-200 hover:border-rose-400/60 hover:text-rose-200"
          >
            <Trash2 className="h-4 w-4" />
            Clear History
          </button>
        )}
      </div>
    </div>
  );
}

export function SettingsScreen({
  settings,
  onUpdateSettings,
  onReplayOnboarding,
  onClearAllData,
}: {
  settings: AppSettings;
  onUpdateSettings: (next: AppSettings) => void;
  onReplayOnboarding: () => void;
  onClearAllData: () => void;
}) {
  const [notice, setNotice] = useState<string | null>(null);

  const rows = [
    {
      icon: <Moon className="h-5 w-5 text-violet-300" />,
      title: 'Appearance',
      sub: 'Dark Cosmic Theme (Active)',
      action: () => setNotice('More FrameX X-Engine uses the calibrated dark cosmic theme.'),
    },
    {
      icon: <Sliders className="h-5 w-5 text-cyan-300" />,
      title: 'Default Settings',
      sub: `Cap ${settings.defaultOutputFpsCap} FPS · Preserve Audio ${settings.preserveAudioOnExport ? 'On' : 'Off'}`,
      action: () => {
        const nextFps =
          settings.defaultOutputFpsCap === 60
            ? 90
            : settings.defaultOutputFpsCap === 90
            ? 120
            : 60;
        onUpdateSettings({ ...settings, defaultOutputFpsCap: nextFps });
        setNotice(`Default output cap updated to ${nextFps} FPS.`);
      },
    },
    {
      icon: <Video className="h-5 w-5 text-blue-300" />,
      title: 'Audio Sync Preservation',
      sub: settings.preserveAudioOnExport ? 'Enabled when supported' : 'Disabled',
      action: () =>
        onUpdateSettings({
          ...settings,
          preserveAudioOnExport: !settings.preserveAudioOnExport,
        }),
    },
    {
      icon: <HardDrive className="h-5 w-5 text-sky-300" />,
      title: 'Storage Management',
      sub: 'Clear saved local history & benchmarks',
      action: () => {
        onClearAllData();
        setNotice('All local history and benchmark cache cleared.');
      },
    },
    {
      icon: <Bell className="h-5 w-5 text-amber-300" />,
      title: 'Notifications',
      sub: 'Processing Alerts (Android OS controlled)',
      action: () => setNotice('Notification preferences are managed inside Android App Settings.'),
    },
    {
      icon: <Info className="h-5 w-5 text-cyan-200" />,
      title: 'About More FrameX',
      sub: 'Version 1.0.0 · by Thewayyer · 100% Offline',
      action: onReplayOnboarding,
    },
  ];

  return (
    <div className="flex flex-col">
      <ScreenHeader title="Settings" />
      <div className="space-y-2.5 px-4 py-4">
        {rows.map((r) => (
          <button
            key={r.title}
            type="button"
            onClick={r.action}
            className="mfx-glass flex w-full items-center gap-3 rounded-2xl p-3.5 text-left transition hover:border-cyan-400/50"
          >
            <span className="flex h-10 w-10 items-center justify-center rounded-xl border border-blue-400/25 bg-[#071128]">
              {r.icon}
            </span>
            <div className="min-w-0 flex-1">
              <div className="text-[13px] font-bold text-white">{r.title}</div>
              <div className="truncate text-[11px] text-slate-400">{r.sub}</div>
            </div>
            <ChevronRight className="h-4 w-4 text-slate-400" />
          </button>
        ))}

        {notice && (
          <div className="rounded-xl border border-cyan-400/35 bg-cyan-500/12 px-3 py-2 text-[11px] text-cyan-200">
            {notice}
          </div>
        )}

        <div className="flex items-center justify-center gap-2 pt-3 text-[11px] text-slate-400">
          <Cpu className="h-3.5 w-3.5 text-cyan-300" />
          <span>100% Offline · Sukhman Singh · by Thewayyer</span>
        </div>
      </div>
    </div>
  );
}
