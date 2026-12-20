import React from 'react';
import { ArrowRight, Film, Gauge, Monitor, SlidersHorizontal } from 'lucide-react';
import type {
  BenchmarkRun,
  DiagnosticMetricRow,
  NavigationSection,
  PerformanceProfile,
  ProcessingJob,
} from '../types/models';
import { applyRedmiSafetyClamp, formatBytes, interpolationModeLabel } from '../utils/appLogic';

interface DashboardViewProps {
  diagnostics: DiagnosticMetricRow[];
  activeProfile: PerformanceProfile;
  profiles: PerformanceProfile[];
  onApplyProfile: (id: string) => void;
  redmiSafeMode: boolean;
  history: ProcessingJob[];
  benchmarks: BenchmarkRun[];
  onNavigate: (section: NavigationSection) => void;
}

export function DashboardView({
  diagnostics,
  activeProfile,
  profiles,
  onApplyProfile,
  redmiSafeMode,
  history,
  benchmarks,
  onNavigate,
}: DashboardViewProps) {
  const effectiveConfig = applyRedmiSafetyClamp(activeProfile.config, redmiSafeMode);
  const findMetric = (key: string) => diagnostics.find((d) => d.key === key);

  const cpu = findMetric('cpu_cores');
  const ram = findMetric('device_ram');
  const hz = findMetric('display_hz');
  const battery = findMetric('battery_level');
  const latestBench = benchmarks[0];
  const recentJobs = history.slice(0, 4);

  return (
    <div className="space-y-6">
      {/* Intro summary + primary workspace actions */}
      <section className="flex flex-col md:flex-row md:items-end md:justify-between gap-4 pb-5 border-b border-slate-200 dark:border-slate-800/80">
        <div className="max-w-2xl space-y-1.5">
          <p className="text-xs font-medium text-sky-700 dark:text-sky-400">
            Thewayyer · Application ID com.thewayyer.moreframex
          </p>
          <h2 className="text-2xl sm:text-3xl font-semibold tracking-tight text-slate-900 dark:text-slate-50 text-balance">
            Frame interpolation, live capture, and honest hardware diagnostics.
          </h2>
          <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-400">
            Process real video frames with motion estimation or linear blending fallback, monitor hardware APIs accurately, and inspect the complete native Android Gradle repository prepared under <code className="font-mono text-xs text-slate-800 dark:text-slate-200">/android-app/</code>.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5 shrink-0">
          <button
            type="button"
            onClick={() => onNavigate('video')}
            className="inline-flex items-center gap-2 rounded-md bg-sky-600 px-4 py-2 text-sm font-medium text-white hover:bg-sky-700 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Film className="h-4 w-4" aria-hidden="true" />
            <span>Open Video Engine</span>
          </button>
          <button
            type="button"
            onClick={() => onNavigate('benchmark')}
            className="inline-flex items-center gap-2 rounded-md border border-slate-300 dark:border-slate-700 px-4 py-2 text-sm font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Gauge className="h-4 w-4" aria-hidden="true" />
            <span>Run Benchmark</span>
          </button>
        </div>
      </section>

      {/* Honest runtime notice */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-5 py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="space-y-0.5 text-sm">
          <p className="font-medium text-slate-900 dark:text-slate-100">
            Runtime Environment Notice: Live Web Workbench + Native Android Repository
          </p>
          <p className="text-slate-600 dark:text-slate-400 text-xs leading-relaxed">
            This browser container does not include the Android SDK, JDK, or Gradle, so an installable APK cannot be compiled directly here. All web processing runs live on your CPU, and the complete Kotlin/Compose Android project plus GitHub Actions APK workflow are included in <code className="font-mono">/android-app/</code>.
          </p>
        </div>
        <button
          type="button"
          onClick={() => onNavigate('about')}
          className="inline-flex items-center gap-1.5 text-xs font-medium text-sky-700 dark:text-sky-400 hover:underline whitespace-nowrap shrink-0 cursor-pointer"
        >
          <span>View Android Repo</span>
          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
        </button>
      </section>

      {/* Real measured runtime metrics strip */}
      <section aria-label="Measured runtime metrics">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[
            { label: 'Logical CPU Cores', row: cpu },
            { label: 'Display Refresh Rate', row: hz },
            { label: 'Device Memory', row: ram },
            { label: 'Battery Status', row: battery },
          ].map(({ label, row }) => (
            <div
              key={label}
              className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] px-5 py-4 space-y-1.5"
            >
              <p className="text-xs text-slate-500 dark:text-slate-400">{label}</p>
              <p className="font-mono text-lg font-medium tabular-nums text-slate-900 dark:text-slate-100 truncate">
                {row ? row.value : 'Reading...'}
              </p>
              <p className="text-[11px] text-slate-500 dark:text-slate-400">
                Status: {row ? row.status : 'checking'}
              </p>
            </div>
          ))}
        </div>
      </section>

      {/* Active profile selector + core workspace launchers */}
      <section className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-stretch">
        <div className="lg:col-span-2 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                Active Processing Profile
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                Switching profiles immediately updates resolution caps, block matching, and filter limits.
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('profiles')}
              className="inline-flex items-center gap-1.5 text-xs font-medium text-sky-700 dark:text-sky-400 hover:underline whitespace-nowrap shrink-0 cursor-pointer"
            >
              <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Manage Profiles</span>
            </button>
          </div>

          <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Quick profile selector">
            {profiles.map((p) => {
              const selected = p.id === activeProfile.id;
              return (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => onApplyProfile(p.id)}
                  className={`rounded-md px-3 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    selected
                      ? 'bg-sky-600 text-white'
                      : 'bg-slate-100 text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
                  }`}
                >
                  {p.name}
                </button>
              );
            })}
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 pt-3 border-t border-slate-100 dark:border-slate-800/70 text-xs">
            <div>
              <p className="text-slate-500 dark:text-slate-400">Engine Mode</p>
              <p className="mt-1 font-medium text-slate-900 dark:text-slate-100">
                {effectiveConfig.interpolationMode === 'motion_compensated'
                  ? 'Motion Interp.'
                  : effectiveConfig.interpolationMode === 'frame_blend'
                  ? 'Blending Fallback'
                  : 'Filters Only'}
              </p>
            </div>
            <div>
              <p className="text-slate-500 dark:text-slate-400">Resolution Cap</p>
              <p className="mt-1 font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100">
                {effectiveConfig.resolutionCap}p
              </p>
            </div>
            <div>
              <p className="text-slate-500 dark:text-slate-400">Block / Radius</p>
              <p className="mt-1 font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100">
                {effectiveConfig.blockSize}×{effectiveConfig.blockSize} · r={effectiveConfig.searchRadius}
              </p>
            </div>
            <div>
              <p className="text-slate-500 dark:text-slate-400">Output FPS Cap</p>
              <p className="mt-1 font-mono tabular-nums font-medium text-slate-900 dark:text-slate-100">
                {effectiveConfig.targetFpsCap} fps
              </p>
            </div>
          </div>
          {redmiSafeMode && (
            <p className="text-xs text-amber-700 dark:text-amber-400">
              Redmi Y1 Safe Compatibility Mode is active — clamping resolution to 480p, 16×16 blocks, and 30 fps cap to prevent memory pressure and throttling.
            </p>
          )}
        </div>

        <div className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 flex flex-col justify-between gap-4">
          <div className="space-y-2">
            <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
              Quick Launch
            </h3>
            <div className="divide-y divide-slate-100 dark:divide-slate-800/70">
              <button
                type="button"
                onClick={() => onNavigate('capture')}
                className="flex w-full items-center justify-between py-2.5 text-sm text-slate-700 dark:text-slate-300 hover:text-sky-600 dark:hover:text-sky-400 cursor-pointer"
              >
                <span className="inline-flex items-center gap-2.5">
                  <Monitor className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  <span>Live Screen Capture</span>
                </span>
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
              <button
                type="button"
                onClick={() => onNavigate('gaming')}
                className="flex w-full items-center justify-between py-2.5 text-sm text-slate-700 dark:text-slate-300 hover:text-sky-600 dark:hover:text-sky-400 cursor-pointer"
              >
                <span className="inline-flex items-center gap-2.5">
                  <Gauge className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  <span>Diagnostics & Reports</span>
                </span>
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
              <button
                type="button"
                onClick={() => onNavigate('settings')}
                className="flex w-full items-center justify-between py-2.5 text-sm text-slate-700 dark:text-slate-300 hover:text-sky-600 dark:hover:text-sky-400 cursor-pointer"
              >
                <span className="inline-flex items-center gap-2.5">
                  <SlidersHorizontal className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  <span>Update Checker & Safety</span>
                </span>
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          </div>

          <div className="pt-3 border-t border-slate-100 dark:border-slate-800/70 text-xs">
            <p className="text-slate-500 dark:text-slate-400">Latest Benchmark</p>
            {latestBench ? (
              <p className="mt-1 font-mono tabular-nums text-slate-900 dark:text-slate-100">
                {latestBench.width}×{latestBench.height} ·{' '}
                {latestBench.metrics.find((m) => m.id === 'motion_interpolation')?.fps ?? '—'} interp. fps
              </p>
            ) : (
              <p className="mt-1 text-slate-600 dark:text-slate-400">No benchmark runs recorded yet.</p>
            )}
          </div>
        </div>
      </section>

      {/* Recent processing jobs */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Recent Processing Jobs
          </h3>
          {history.length > 0 && (
            <button
              type="button"
              onClick={() => onNavigate('history')}
              className="text-xs font-medium text-sky-700 dark:text-sky-400 hover:underline cursor-pointer"
            >
              View all ({history.length})
            </button>
          )}
        </div>

        {recentJobs.length === 0 ? (
          <div className="rounded-lg border border-dashed border-slate-300 dark:border-slate-700 px-6 py-8 text-center space-y-3">
            <p className="text-sm text-slate-600 dark:text-slate-400">
              No videos have been processed yet. Import a video file or load the built-in moving test scene to run frame interpolation.
            </p>
            <button
              type="button"
              onClick={() => onNavigate('video')}
              className="inline-flex items-center gap-2 rounded-md border border-slate-300 dark:border-slate-700 px-4 py-2 text-xs font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
            >
              Go to Video Processing
            </button>
          </div>
        ) : (
          <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
                <tr>
                  <th className="px-4 py-3 font-medium">Source</th>
                  <th className="px-4 py-3 font-medium">Method</th>
                  <th className="px-4 py-3 font-medium">Output</th>
                  <th className="px-4 py-3 font-medium text-right">Speed</th>
                  <th className="px-4 py-3 font-medium text-right">Size</th>
                  <th className="px-4 py-3 font-medium text-right">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
                {recentJobs.map((job) => (
                  <tr key={job.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/30">
                    <td className="px-4 py-2.5 font-medium text-slate-900 dark:text-slate-100 max-w-[200px] truncate">
                      {job.videoName}
                    </td>
                    <td className="px-4 py-2.5 text-xs text-slate-600 dark:text-slate-400 whitespace-nowrap">
                      {interpolationModeLabel(job.mode)}
                    </td>
                    <td className="px-4 py-2.5 font-mono text-xs tabular-nums text-slate-700 dark:text-slate-300 whitespace-nowrap">
                      {job.outputResolution}
                    </td>
                    <td className="px-4 py-2.5 font-mono text-xs tabular-nums text-right text-slate-700 dark:text-slate-300 whitespace-nowrap">
                      {job.measuredProcessingFps} fps
                    </td>
                    <td className="px-4 py-2.5 font-mono text-xs tabular-nums text-right text-slate-700 dark:text-slate-300 whitespace-nowrap">
                      {formatBytes(job.outputSizeBytes)}
                    </td>
                    <td className="px-4 py-2.5 text-xs text-right capitalize font-medium whitespace-nowrap">
                      <span
                        className={
                          job.status === 'completed'
                            ? 'text-emerald-700 dark:text-emerald-400'
                            : job.status === 'cancelled'
                            ? 'text-amber-700 dark:text-amber-400'
                            : 'text-red-700 dark:text-red-400'
                        }
                      >
                        {job.status}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
