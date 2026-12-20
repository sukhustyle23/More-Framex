import React, { useState } from 'react';
import { Download, Play, Trash2 } from 'lucide-react';
import { runRealBenchmark } from '../engine/diagnostics';
import type { BenchmarkRun, PerformanceProfile } from '../types/models';
import { applyRedmiSafetyClamp } from '../utils/appLogic';

interface BenchmarkViewProps {
  activeProfile: PerformanceProfile;
  redmiSafeMode: boolean;
  benchmarks: BenchmarkRun[];
  onAddBenchmark: (run: BenchmarkRun) => void;
  onClearBenchmarks: () => void;
}

const RESOLUTIONS = [
  { label: '320 × 180 (Fast)', width: 320, height: 180 },
  { label: '480 × 270 (Redmi Y1 Target)', width: 480, height: 270 },
  { label: '640 × 360 (Medium CPU Load)', width: 640, height: 360 },
];

export function BenchmarkView({
  activeProfile,
  redmiSafeMode,
  benchmarks,
  onAddBenchmark,
  onClearBenchmarks,
}: BenchmarkViewProps) {
  const effective = applyRedmiSafetyClamp(activeProfile.config, redmiSafeMode);
  const [resIndex, setResIndex] = useState(0);
  const [iterations, setIterations] = useState(4);
  const [running, setRunning] = useState(false);
  const [stageText, setStageText] = useState('');
  const [progressPct, setProgressPct] = useState(0);
  const [errorText, setErrorText] = useState<string | null>(null);

  const latest = benchmarks[0] ?? null;

  const handleRun = async () => {
    setRunning(true);
    setErrorText(null);
    setProgressPct(0);
    setStageText('Preparing synthetic benchmark buffers...');
    try {
      const target = RESOLUTIONS[resIndex];
      const result = await runRealBenchmark({
        width: target.width,
        height: target.height,
        blockSize: effective.blockSize,
        searchRadius: effective.searchRadius,
        iterations,
        profileName: activeProfile.name,
        onStage: (stage, pct) => {
          setStageText(stage);
          setProgressPct(pct);
        },
      });
      onAddBenchmark(result);
    } catch (err) {
      setErrorText(err instanceof Error ? err.message : 'Benchmark failed.');
    } finally {
      setRunning(false);
    }
  };

  const handleExportJson = () => {
    const blob = new Blob([JSON.stringify(benchmarks, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `moreframex-benchmarks-${Date.now()}.json`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const maxFps = latest ? Math.max(...latest.metrics.map((m) => m.fps), 1) : 1;

  return (
    <div className="space-y-6">
      <section className="flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-0.5">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Frame Processing Benchmark
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Runs actual pixel buffers through the real motion estimation, interpolation, blending, and filter pipeline. Zero synthetic scores.
          </p>
        </div>
        {benchmarks.length > 0 && (
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={handleExportJson}
              className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-2 text-xs font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
            >
              <Download className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Export JSON</span>
            </button>
            <button
              type="button"
              onClick={onClearBenchmarks}
              className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-2 text-xs font-medium text-slate-600 dark:text-slate-400 hover:text-red-600 dark:hover:text-red-400 cursor-pointer"
            >
              <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Clear History</span>
            </button>
          </div>
        )}
      </section>

      {/* Benchmark configuration */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-4">
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4 items-end">
          <label className="block space-y-1.5 text-xs">
            <span className="text-slate-600 dark:text-slate-400">Test Resolution</span>
            <select
              value={resIndex}
              onChange={(e) => setResIndex(Number(e.target.value))}
              disabled={running}
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
            >
              {RESOLUTIONS.map((r, i) => (
                <option key={r.label} value={i}>
                  {r.label}
                </option>
              ))}
            </select>
          </label>
          <label className="block space-y-1.5 text-xs">
            <span className="text-slate-600 dark:text-slate-400">Iterations per Stage</span>
            <select
              value={iterations}
              onChange={(e) => setIterations(Number(e.target.value))}
              disabled={running}
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
            >
              <option value={2}>2 frames (Quick)</option>
              <option value={4}>4 frames (Standard)</option>
              <option value={8}>8 frames (Extended)</option>
            </select>
          </label>
          <button
            type="button"
            onClick={handleRun}
            disabled={running}
            className="inline-flex items-center justify-center gap-2 rounded-md bg-sky-600 px-4 py-2 text-sm font-medium text-white hover:bg-sky-700 disabled:opacity-60 cursor-pointer"
          >
            <Play className="h-4 w-4" aria-hidden="true" />
            <span>{running ? 'Running Benchmark...' : 'Run Benchmark'}</span>
          </button>
        </div>

        <p className="text-xs text-slate-500 dark:text-slate-400">
          Using profile <strong className="text-slate-800 dark:text-slate-200">{activeProfile.name}</strong> ({effective.blockSize}×{effective.blockSize} blocks, ±{effective.searchRadius} px radius).
        </p>

        {running && (
          <div className="space-y-1.5">
            <div className="h-2 w-full rounded-full bg-slate-200 dark:bg-slate-800 overflow-hidden">
              <div
                className="h-full bg-sky-600 dark:bg-sky-400 transition-[width] duration-150"
                style={{ width: `${progressPct}%` }}
              />
            </div>
            <p className="text-xs font-mono text-slate-600 dark:text-slate-400">{stageText}</p>
          </div>
        )}

        {errorText && (
          <p role="alert" className="text-xs text-red-600 dark:text-red-400">
            {errorText}
          </p>
        )}
      </section>

      {/* Latest Benchmark Results */}
      {latest ? (
        <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-5">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <div>
              <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                Latest Measured Throughput
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400 font-mono tabular-nums mt-0.5">
                {latest.width}×{latest.height} · {latest.iterations} iterations · {latest.totalMs} ms total · {latest.profileName}
              </p>
            </div>
            <span className="text-xs text-slate-500 dark:text-slate-400">
              {new Date(latest.createdAt).toLocaleString()}
            </span>
          </div>

          <div className="space-y-3.5">
            {latest.metrics.map((m) => (
              <div key={m.id} className="space-y-1">
                <div className="flex flex-wrap justify-between gap-2 text-xs">
                  <span className="font-medium text-slate-800 dark:text-slate-200">{m.label}</span>
                  <span className="font-mono tabular-nums text-slate-600 dark:text-slate-300">
                    {m.avgMsPerFrame} ms/frame · {m.fps} fps · {m.megapixelsPerSec} MP/s
                  </span>
                </div>
                <div className="h-2.5 w-full rounded bg-slate-100 dark:bg-slate-800 overflow-hidden">
                  <div
                    className="h-full bg-sky-600 dark:bg-sky-400"
                    style={{ width: `${Math.max(4, Math.round((m.fps / maxFps) * 100))}%` }}
                  />
                </div>
              </div>
            ))}
          </div>
        </section>
      ) : (
        <div className="rounded-lg border border-dashed border-slate-300 dark:border-slate-700 px-6 py-12 text-center text-sm text-slate-500 dark:text-slate-400">
          No benchmark results yet. Click Run Benchmark above to measure actual frame throughput on this device.
        </div>
      )}

      {/* Benchmark History Table */}
      {benchmarks.length > 0 && (
        <section className="space-y-3">
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Benchmark History ({benchmarks.length})
          </h3>
          <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-slate-200 dark:border-slate-800 text-slate-500 dark:text-slate-400">
                <tr>
                  <th className="px-4 py-3 font-medium">Timestamp</th>
                  <th className="px-4 py-3 font-medium">Resolution</th>
                  <th className="px-4 py-3 font-medium">Profile</th>
                  <th className="px-4 py-3 font-medium text-right">Motion Est.</th>
                  <th className="px-4 py-3 font-medium text-right">Interp.</th>
                  <th className="px-4 py-3 font-medium text-right">Blend</th>
                  <th className="px-4 py-3 font-medium text-right">Filters</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70 font-mono tabular-nums">
                {benchmarks.map((run) => {
                  const getFps = (id: string) => run.metrics.find((m) => m.id === id)?.fps ?? '—';
                  return (
                    <tr key={run.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/30">
                      <td className="px-4 py-2.5 font-sans text-slate-600 dark:text-slate-400 whitespace-nowrap">
                        {new Date(run.createdAt).toLocaleString()}
                      </td>
                      <td className="px-4 py-2.5 text-slate-900 dark:text-slate-100 whitespace-nowrap">
                        {run.width}×{run.height}
                      </td>
                      <td className="px-4 py-2.5 font-sans text-slate-700 dark:text-slate-300 whitespace-nowrap">
                        {run.profileName}
                      </td>
                      <td className="px-4 py-2.5 text-right text-slate-800 dark:text-slate-200">{getFps('motion_estimation')} fps</td>
                      <td className="px-4 py-2.5 text-right text-slate-800 dark:text-slate-200">{getFps('motion_interpolation')} fps</td>
                      <td className="px-4 py-2.5 text-right text-slate-800 dark:text-slate-200">{getFps('frame_blending')} fps</td>
                      <td className="px-4 py-2.5 text-right text-slate-800 dark:text-slate-200">{getFps('filter_chain')} fps</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </div>
  );
}
