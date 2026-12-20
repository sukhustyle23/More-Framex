import React, { useState } from 'react';
import { RefreshCw, ShieldCheck, Trash2 } from 'lucide-react';
import type { AppSettings, ThemeMode, UpdateCheckState } from '../types/models';
import {
  APP_VERSION,
  compareSemver,
  validateHttpsEndpoint,
  validateUpdateManifest,
} from '../utils/appLogic';

interface SettingsViewProps {
  settings: AppSettings;
  onUpdateSettings: (next: AppSettings) => void;
  onClearAllData: () => void;
}

export function SettingsView({ settings, onUpdateSettings, onClearAllData }: SettingsViewProps) {
  const [updateState, setUpdateState] = useState<UpdateCheckState>({ status: 'idle' });
  const [confirmClear, setConfirmClear] = useState(false);

  const handleCheckUpdates = async () => {
    const check = validateHttpsEndpoint(settings.updateEndpointUrl);
    if (!check.valid) {
      setUpdateState({
        status: 'error',
        checkedAt: new Date().toISOString(),
        errorMessage: check.reason,
      });
      return;
    }

    if (!navigator.onLine) {
      setUpdateState({
        status: 'error',
        checkedAt: new Date().toISOString(),
        errorMessage: 'You appear to be offline. Connect to the internet and try again.',
      });
      return;
    }

    setUpdateState({ status: 'checking' });
    try {
      const response = await fetch(settings.updateEndpointUrl.trim(), {
        method: 'GET',
        headers: { Accept: 'application/json' },
      });
      if (!response.ok) {
        throw new Error(`Endpoint responded with HTTP ${response.status}.`);
      }
      const json: unknown = await response.json();
      const manifest = validateUpdateManifest(json);
      if (!manifest) {
        throw new Error('Response JSON does not match the documented More FrameX release manifest schema.');
      }

      const cmp = compareSemver(APP_VERSION, manifest.version);
      setUpdateState({
        status: cmp < 0 ? 'update_available' : 'up_to_date',
        checkedAt: new Date().toISOString(),
        manifest,
      });
    } catch (err) {
      setUpdateState({
        status: 'error',
        checkedAt: new Date().toISOString(),
        errorMessage:
          err instanceof Error
            ? `Update check failed: ${err.message}`
            : 'Unable to reach the configured HTTPS release endpoint.',
      });
    }
  };

  return (
    <div className="space-y-6 max-w-3xl">
      {/* Appearance & Engine Safety */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-5">
        <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          Appearance & Hardware Safety
        </h2>

        <div className="space-y-2">
          <span className="text-xs font-medium text-slate-700 dark:text-slate-300 block">
            Theme Preference
          </span>
          <div className="flex items-center gap-1 p-1 rounded-md bg-slate-100 dark:bg-slate-800/80 w-fit" role="group" aria-label="Theme mode">
            {(['dark', 'light', 'system'] as ThemeMode[]).map((mode) => (
              <button
                key={mode}
                type="button"
                onClick={() => onUpdateSettings({ ...settings, theme: mode })}
                className={`rounded px-3.5 py-1.5 text-xs font-medium capitalize transition-colors cursor-pointer ${
                  settings.theme === mode
                    ? 'bg-white dark:bg-slate-950 text-slate-900 dark:text-slate-100'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100'
                }`}
              >
                {mode}
              </button>
            ))}
          </div>
        </div>

        <div className="divide-y divide-slate-100 dark:divide-slate-800/70">
          <label className="flex items-start justify-between gap-4 py-3 cursor-pointer">
            <div>
              <p className="text-sm font-medium text-slate-900 dark:text-slate-100">
                Redmi Y1 Safe Compatibility Mode
              </p>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                Automatically clamps resolution to 480p, block size to 16×16, FPS cap to 30 fps, and spatial denoise to 30% to protect 4 GB RAM / Snapdragon 435 devices.
              </p>
            </div>
            <input
              type="checkbox"
              checked={settings.redmiSafeMode}
              onChange={(e) => onUpdateSettings({ ...settings, redmiSafeMode: e.target.checked })}
              className="mt-1 h-4 w-4 rounded border-slate-300 text-sky-600 shrink-0"
            />
          </label>

          <label className="flex items-start justify-between gap-4 py-3 cursor-pointer">
            <div>
              <p className="text-sm font-medium text-slate-900 dark:text-slate-100">
                Show Motion Vectors by Default
              </p>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                Enables the directional motion vector overlay whenever a clip is opened in Video Processing.
              </p>
            </div>
            <input
              type="checkbox"
              checked={settings.showMotionVectorsDefault}
              onChange={(e) =>
                onUpdateSettings({ ...settings, showMotionVectorsDefault: e.target.checked })
              }
              className="mt-1 h-4 w-4 rounded border-slate-300 text-sky-600 shrink-0"
            />
          </label>

          <label className="flex items-start justify-between gap-4 py-3 cursor-pointer">
            <div>
              <p className="text-sm font-medium text-slate-900 dark:text-slate-100">
                Attempt Audio Preservation on Export
              </p>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                Preserves audio tracks where supported (full synchronized audio muxing is handled natively via Android MediaMuxer).
              </p>
            </div>
            <input
              type="checkbox"
              checked={settings.preserveAudioOnExport}
              onChange={(e) =>
                onUpdateSettings({ ...settings, preserveAudioOnExport: e.target.checked })
              }
              className="mt-1 h-4 w-4 rounded border-slate-300 text-sky-600 shrink-0"
            />
          </label>
        </div>
      </section>

      {/* Online Update System */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-4">
        <div className="space-y-0.5">
          <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Online Update Architecture
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Current version: <span className="font-mono">{APP_VERSION}</span>. No fake update alerts are hardcoded — configure your own HTTPS release manifest JSON endpoint below.
          </p>
        </div>

        <div className="flex flex-col sm:flex-row gap-2.5">
          <label className="flex-1">
            <span className="sr-only">HTTPS update manifest URL</span>
            <input
              type="url"
              value={settings.updateEndpointUrl}
              onChange={(e) =>
                onUpdateSettings({ ...settings, updateEndpointUrl: e.target.value })
              }
              placeholder="https://releases.yourdomain.com/moreframex/latest.json"
              className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs font-mono text-slate-900 dark:text-slate-100"
            />
          </label>
          <button
            type="button"
            onClick={handleCheckUpdates}
            disabled={updateState.status === 'checking'}
            className="inline-flex items-center justify-center gap-1.5 rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 disabled:opacity-60 cursor-pointer whitespace-nowrap"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${updateState.status === 'checking' ? 'animate-spin' : ''}`} aria-hidden="true" />
            <span>Check for Updates</span>
          </button>
        </div>

        {updateState.status === 'error' && (
          <p role="alert" className="text-xs text-amber-700 dark:text-amber-400">
            {updateState.errorMessage}
          </p>
        )}

        {updateState.status === 'up_to_date' && updateState.manifest && (
          <p className="text-xs text-emerald-700 dark:text-emerald-400">
            You are up to date (remote reports v{updateState.manifest.version}, released {updateState.manifest.releaseDate}).
          </p>
        )}

        {updateState.status === 'update_available' && updateState.manifest && (
          <div className="rounded-md border border-sky-200 dark:border-sky-800 bg-sky-50 dark:bg-sky-950/30 p-3 space-y-2 text-xs">
            <p className="font-semibold text-slate-900 dark:text-slate-100">
              Update available: v{updateState.manifest.version} ({updateState.manifest.releaseDate})
            </p>
            {updateState.manifest.releaseNotes.length > 0 && (
              <ul className="list-disc pl-4 space-y-1 text-slate-700 dark:text-slate-300">
                {updateState.manifest.releaseNotes.map((note, idx) => (
                  <li key={idx}>{note}</li>
                ))}
              </ul>
            )}
            <p className="text-slate-500 dark:text-slate-400">
              More FrameX never auto-installs APKs without explicit Android user consent.
            </p>
          </div>
        )}

        <div className="text-[11px] font-mono text-slate-500 dark:text-slate-400 bg-slate-50 dark:bg-slate-900/70 rounded-md px-3 py-2.5 overflow-x-auto">
          {'Expected JSON: { "version": "1.1.0", "releaseDate": "2026-12-20", "releaseNotes": ["..."], "downloadUrl": "https://..." }'}
        </div>
      </section>

      {/* Security & Privacy */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-4">
        <div className="flex items-center gap-2">
          <ShieldCheck className="h-4 w-4 text-sky-600 dark:text-sky-400" aria-hidden="true" />
          <h2 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Security, Privacy & Local Data
          </h2>
        </div>
        <ul className="space-y-1.5 text-xs text-slate-600 dark:text-slate-400 leading-relaxed list-disc pl-5">
          <li>Videos and captured screen frames stay strictly on your device — nothing is uploaded anywhere.</li>
          <li>No analytics, tracking SDKs, hidden background recording, or remote control services are included.</li>
          <li>Android permissions are requested only when launching Live Capture (MediaProjection + foreground notification).</li>
        </ul>

        <div className="pt-3 border-t border-slate-100 dark:border-slate-800/70 flex flex-wrap items-center justify-between gap-3">
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Clears custom profiles, processing history, benchmarks, and settings from localStorage.
          </p>
          {confirmClear ? (
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => setConfirmClear(false)}
                className="rounded-md border border-slate-300 dark:border-slate-700 px-3 py-1.5 text-xs font-medium text-slate-700 dark:text-slate-300 cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  onClearAllData();
                  setConfirmClear(false);
                }}
                className="rounded-md bg-red-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-red-700 cursor-pointer"
              >
                Confirm Reset
              </button>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => setConfirmClear(true)}
              className="inline-flex items-center gap-1.5 rounded-md border border-red-300 dark:border-red-900 px-3 py-1.5 text-xs font-medium text-red-700 dark:text-red-400 hover:bg-red-50 dark:hover:bg-red-950/30 cursor-pointer"
            >
              <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Clear Local Data</span>
            </button>
          )}
        </div>
      </section>
    </div>
  );
}
