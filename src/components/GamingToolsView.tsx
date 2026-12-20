import React, { useState } from 'react';
import { Download, Plus, RefreshCw, Trash2 } from 'lucide-react';
import type {
  BenchmarkRun,
  DiagnosticMetricRow,
  GameLaunchProfile,
  PerformanceProfile,
} from '../types/models';
import { buildDiagnosticCsv } from '../utils/appLogic';

interface GamingToolsViewProps {
  diagnostics: DiagnosticMetricRow[];
  isRefreshing: boolean;
  onRefreshDiagnostics: () => void;
  benchmarks: BenchmarkRun[];
  profiles: PerformanceProfile[];
  gameProfiles: GameLaunchProfile[];
  onSaveGameProfiles: (next: GameLaunchProfile[]) => void;
  onApplyProfile: (id: string) => void;
}

export function GamingToolsView({
  diagnostics,
  isRefreshing,
  onRefreshDiagnostics,
  benchmarks,
  profiles,
  gameProfiles,
  onSaveGameProfiles,
  onApplyProfile,
}: GamingToolsViewProps) {
  const [gameName, setGameName] = useState('');
  const [packageName, setPackageName] = useState('');
  const [linkedProfileId, setLinkedProfileId] = useState(profiles[0]?.id ?? 'preset-balanced');
  const [notes, setNotes] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  const downloadFile = (filename: string, content: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const handleExportJson = () => {
    const report = {
      app: 'More FrameX',
      company: 'Thewayyer',
      generatedAt: new Date().toISOString(),
      runtime: 'web-companion',
      diagnostics,
      benchmarkHistory: benchmarks,
      gameLaunchProfiles: gameProfiles,
    };
    downloadFile(
      `moreframex-diagnostics-${Date.now()}.json`,
      JSON.stringify(report, null, 2),
      'application/json'
    );
  };

  const handleExportCsv = () => {
    downloadFile(
      `moreframex-diagnostics-${Date.now()}.csv`,
      buildDiagnosticCsv(diagnostics, benchmarks),
      'text/csv;charset=utf-8'
    );
  };

  const handleAddGameProfile = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmedName = gameName.trim();
    if (!trimmedName) {
      setFormError('Enter an app or game name.');
      return;
    }
    setFormError(null);
    const entry: GameLaunchProfile = {
      id: `gp-${Date.now()}`,
      gameName: trimmedName,
      packageName: packageName.trim() || 'Unspecified',
      linkedProfileId,
      notes: notes.trim(),
    };
    onSaveGameProfiles([entry, ...gameProfiles]);
    setGameName('');
    setPackageName('');
    setNotes('');
  };

  const handleDeleteGameProfile = (id: string) => {
    onSaveGameProfiles(gameProfiles.filter((g) => g.id !== id));
  };

  return (
    <div className="space-y-8">
      <section className="flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-0.5">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Gaming Performance Monitoring & Diagnostics
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Strictly measured runtime metrics. Sensors blocked by the browser or Android OS are marked unavailable — never invented.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onRefreshDiagnostics}
            disabled={isRefreshing}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-2 text-xs font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 disabled:opacity-60 cursor-pointer"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isRefreshing ? 'animate-spin' : ''}`} aria-hidden="true" />
            <span>Refresh</span>
          </button>
          <button
            type="button"
            onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-2 text-xs font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Export CSV</span>
          </button>
          <button
            type="button"
            onClick={handleExportJson}
            className="inline-flex items-center gap-1.5 rounded-md bg-sky-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Export JSON Report</span>
          </button>
        </div>
      </section>

      {/* Diagnostics table */}
      <section className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
            <tr>
              <th className="px-4 py-3 font-medium">Metric</th>
              <th className="px-4 py-3 font-medium">Measured Value</th>
              <th className="px-4 py-3 font-medium">Availability</th>
              <th className="px-4 py-3 font-medium">Source & Android Equivalent</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
            {diagnostics.map((row) => (
              <tr key={row.key} className="hover:bg-slate-50 dark:hover:bg-slate-800/30">
                <td className="px-4 py-3 font-medium text-slate-900 dark:text-slate-100 whitespace-nowrap">
                  {row.label}
                </td>
                <td className="px-4 py-3 font-mono text-xs tabular-nums text-slate-800 dark:text-slate-200">
                  {row.value}
                </td>
                <td className="px-4 py-3 text-xs whitespace-nowrap font-medium">
                  <span
                    className={
                      row.status === 'measured'
                        ? 'text-emerald-700 dark:text-emerald-400'
                        : row.status === 'limited'
                        ? 'text-amber-700 dark:text-amber-400'
                        : 'text-slate-500 dark:text-slate-400'
                    }
                  >
                    {row.status === 'measured'
                      ? 'Measured'
                      : row.status === 'limited'
                      ? 'Limited'
                      : 'Unavailable'}
                  </span>
                </td>
                <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-400 leading-relaxed min-w-[260px]">
                  {row.detail}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      {/* App Launch Profiles */}
      <section className="space-y-4">
        <div className="space-y-1">
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            App Launch Profiles
          </h3>
          <p className="text-xs text-slate-500 dark:text-slate-400 max-w-2xl">
            Associate your favorite games with a More FrameX processing profile before launching captures or benchmarks. Note: More FrameX does not modify third-party game binaries or claim to boost external game FPS.
          </p>
        </div>

        <form
          onSubmit={handleAddGameProfile}
          className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-4 grid grid-cols-1 md:grid-cols-4 gap-3 items-end"
        >
          <label className="block space-y-1 text-xs">
            <span className="text-slate-600 dark:text-slate-400">App / Game Name</span>
            <input
              type="text"
              value={gameName}
              onChange={(e) => setGameName(e.target.value)}
              placeholder="e.g. Call of Duty Mobile"
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
            />
          </label>
          <label className="block space-y-1 text-xs">
            <span className="text-slate-600 dark:text-slate-400">Android Package (Optional)</span>
            <input
              type="text"
              value={packageName}
              onChange={(e) => setPackageName(e.target.value)}
              placeholder="com.example.game"
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs font-mono text-slate-900 dark:text-slate-100"
            />
          </label>
          <label className="block space-y-1 text-xs">
            <span className="text-slate-600 dark:text-slate-400">Linked More FrameX Profile</span>
            <select
              value={linkedProfileId}
              onChange={(e) => setLinkedProfileId(e.target.value)}
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
            >
              {profiles.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          </label>
          <button
            type="submit"
            className="inline-flex items-center justify-center gap-1.5 rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Add Launch Profile</span>
          </button>
          {formError && (
            <p className="md:col-span-4 text-xs text-red-600 dark:text-red-400">{formError}</p>
          )}
        </form>

        {gameProfiles.length === 0 ? (
          <div className="rounded-lg border border-dashed border-slate-300 dark:border-slate-700 px-6 py-8 text-center text-xs text-slate-500 dark:text-slate-400">
            No app launch profiles configured yet. Add one above to switch More FrameX settings quickly for specific titles.
          </div>
        ) : (
          <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
                <tr>
                  <th className="px-4 py-3 font-medium">Game / App</th>
                  <th className="px-4 py-3 font-medium">Package</th>
                  <th className="px-4 py-3 font-medium">Linked Profile</th>
                  <th className="px-4 py-3 font-medium text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
                {gameProfiles.map((g) => {
                  const prof = profiles.find((p) => p.id === g.linkedProfileId);
                  return (
                    <tr key={g.id}>
                      <td className="px-4 py-2.5 font-medium text-slate-900 dark:text-slate-100">
                        {g.gameName}
                      </td>
                      <td className="px-4 py-2.5 font-mono text-xs text-slate-600 dark:text-slate-400">
                        {g.packageName}
                      </td>
                      <td className="px-4 py-2.5 text-xs text-slate-700 dark:text-slate-300">
                        {prof ? prof.name : 'Balanced (default)'}
                      </td>
                      <td className="px-4 py-2.5 text-right whitespace-nowrap space-x-2">
                        <button
                          type="button"
                          onClick={() => onApplyProfile(prof?.id ?? 'preset-balanced')}
                          className="text-xs font-medium text-sky-700 dark:text-sky-400 hover:underline cursor-pointer"
                        >
                          Apply Profile
                        </button>
                        <button
                          type="button"
                          onClick={() => handleDeleteGameProfile(g.id)}
                          aria-label={`Remove ${g.gameName}`}
                          className="inline-flex items-center p-1 text-slate-500 hover:text-red-600 dark:hover:text-red-400 cursor-pointer"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
