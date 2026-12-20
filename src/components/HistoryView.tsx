import React, { useMemo, useState } from 'react';
import { Search, Trash2 } from 'lucide-react';
import type { JobStatus, NavigationSection, ProcessingJob } from '../types/models';
import { formatBytes, interpolationModeLabel } from '../utils/appLogic';

interface HistoryViewProps {
  history: ProcessingJob[];
  onDeleteJob: (id: string) => void;
  onClearHistory: () => void;
  onNavigate: (section: NavigationSection) => void;
}

export function HistoryView({ history, onDeleteJob, onClearHistory, onNavigate }: HistoryViewProps) {
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<'all' | JobStatus>('all');

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return history.filter((job) => {
      if (statusFilter !== 'all' && job.status !== statusFilter) return false;
      if (!q) return true;
      return (
        job.videoName.toLowerCase().includes(q) ||
        job.profileName.toLowerCase().includes(q) ||
        job.outputResolution.toLowerCase().includes(q)
      );
    });
  }, [history, query, statusFilter]);

  return (
    <div className="space-y-6">
      <section className="flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-0.5">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Processing History
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Records of completed, cancelled, and failed video exports stored locally on this device.
          </p>
        </div>
        {history.length > 0 && (
          <button
            type="button"
            onClick={onClearHistory}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-2 text-xs font-medium text-slate-600 dark:text-slate-400 hover:text-red-600 dark:hover:text-red-400 cursor-pointer"
          >
            <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Clear History</span>
          </button>
        )}
      </section>

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="flex items-center gap-1 p-1 rounded-md bg-slate-200/70 dark:bg-slate-800/80 w-fit" role="tablist" aria-label="Filter history by status">
          {(['all', 'completed', 'cancelled', 'failed'] as const).map((st) => (
            <button
              key={st}
              type="button"
              role="tab"
              aria-selected={statusFilter === st}
              onClick={() => setStatusFilter(st)}
              className={`rounded px-3 py-1.5 text-xs font-medium capitalize transition-colors cursor-pointer whitespace-nowrap ${
                statusFilter === st
                  ? 'bg-white dark:bg-slate-950 text-slate-900 dark:text-slate-100'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
              }`}
            >
              {st}
            </button>
          ))}
        </div>

        <label className="relative block sm:w-64">
          <span className="sr-only">Search processing history</span>
          <Search className="h-4 w-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search filename or profile..."
            className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-[#111822] pl-9 pr-3 py-2 text-xs text-slate-900 dark:text-slate-100"
          />
        </label>
      </div>

      {filtered.length === 0 ? (
        <div className="rounded-lg border border-dashed border-slate-300 dark:border-slate-700 px-6 py-12 text-center space-y-3">
          <p className="text-sm text-slate-600 dark:text-slate-400">
            {history.length === 0
              ? 'No processing jobs recorded yet. Export a clip from Video Processing to log measured results here.'
              : 'No jobs match your current search or filter.'}
          </p>
          {history.length === 0 && (
            <button
              type="button"
              onClick={() => onNavigate('video')}
              className="rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
            >
              Open Video Processing
            </button>
          )}
        </div>
      ) : (
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 dark:border-slate-800 text-slate-500 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3 font-medium">Source & Filters</th>
                <th className="px-4 py-3 font-medium">Method</th>
                <th className="px-4 py-3 font-medium">Resolution</th>
                <th className="px-4 py-3 font-medium text-right">Frames / FPS</th>
                <th className="px-4 py-3 font-medium text-right">Size</th>
                <th className="px-4 py-3 font-medium text-right">Status</th>
                <th className="px-4 py-3 font-medium text-right">Remove</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
              {filtered.map((job) => (
                <tr key={job.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/30">
                  <td className="px-4 py-3 max-w-[260px]">
                    <p className="font-medium text-slate-900 dark:text-slate-100 truncate">
                      {job.videoName}
                    </p>
                    <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate mt-0.5">
                      {job.profileName} · {job.filtersSummary}
                    </p>
                    {job.errorMessage && (
                      <p className="text-[11px] text-red-600 dark:text-red-400 mt-0.5">{job.errorMessage}</p>
                    )}
                  </td>
                  <td className="px-4 py-3 text-slate-600 dark:text-slate-400 whitespace-nowrap">
                    {interpolationModeLabel(job.mode)}
                  </td>
                  <td className="px-4 py-3 font-mono tabular-nums text-slate-700 dark:text-slate-300 whitespace-nowrap">
                    {job.inputResolution} → {job.outputResolution}
                  </td>
                  <td className="px-4 py-3 font-mono tabular-nums text-right text-slate-700 dark:text-slate-300 whitespace-nowrap">
                    {job.framesWritten} · {job.measuredProcessingFps} fps
                  </td>
                  <td className="px-4 py-3 font-mono tabular-nums text-right text-slate-700 dark:text-slate-300 whitespace-nowrap">
                    {formatBytes(job.outputSizeBytes)}
                  </td>
                  <td className="px-4 py-3 text-right capitalize font-medium whitespace-nowrap">
                    <span
                      className={
                        job.status === 'completed'
                          ? job.verification && !job.verification.overallPassed
                            ? 'text-amber-700 dark:text-amber-400'
                            : 'text-emerald-700 dark:text-emerald-400'
                          : job.status === 'cancelled'
                          ? 'text-amber-700 dark:text-amber-400'
                          : 'text-red-700 dark:text-red-400'
                      }
                    >
                      {job.status}
                    </span>
                    {job.verification && (
                      <p className="text-[10px] font-mono normal-case text-slate-500 dark:text-slate-400">
                        {job.verification.overallPassed ? 'Verified' : 'Verify failed'}
                      </p>
                    )}
                  </td>
                  <td className="px-4 py-3 text-right">
                    <button
                      type="button"
                      onClick={() => onDeleteJob(job.id)}
                      aria-label={`Delete job ${job.videoName}`}
                      className="rounded p-1.5 text-slate-500 hover:text-red-600 dark:hover:text-red-400 cursor-pointer"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
