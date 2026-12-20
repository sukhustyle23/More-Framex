import React, { useState } from 'react';
import { Check, Copy, Pencil, Plus, RotateCcw, Trash2 } from 'lucide-react';
import type {
  InterpolationMode,
  PerformanceProfile,
  ProcessingConfig,
  ResolutionCap,
} from '../types/models';
import { NEUTRAL_FILTERS } from '../engine/motionMath';
import {
  applyRedmiSafetyClamp,
  createBuiltInProfiles,
  interpolationModeLabel,
  validateProfileName,
} from '../utils/appLogic';

interface ProfilesViewProps {
  profiles: PerformanceProfile[];
  activeProfileId: string;
  redmiSafeMode: boolean;
  onApplyProfile: (id: string) => void;
  onSaveProfiles: (next: PerformanceProfile[]) => void;
}

export function ProfilesView({
  profiles,
  activeProfileId,
  redmiSafeMode,
  onApplyProfile,
  onSaveProfiles,
}: ProfilesViewProps) {
  const [editingId, setEditingId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);

  const [formName, setFormName] = useState('');
  const [formDescription, setFormDescription] = useState('');
  const [formConfig, setFormConfig] = useState<ProcessingConfig>({
    interpolationMode: 'motion_compensated',
    fpsMultiplier: 2,
    targetFpsCap: 30,
    resolutionCap: 480,
    blockSize: 16,
    searchRadius: 8,
    thermalSafeGuard: true,
    filters: { ...NEUTRAL_FILTERS },
  });
  const [formError, setFormError] = useState<string | null>(null);

  const openCreate = () => {
    setEditingId(null);
    setCreating(true);
    setFormName('');
    setFormDescription('');
    setFormConfig({
      interpolationMode: 'motion_compensated',
      fpsMultiplier: 2,
      targetFpsCap: 30,
      resolutionCap: 480,
      blockSize: 16,
      searchRadius: 8,
      thermalSafeGuard: true,
      filters: { ...NEUTRAL_FILTERS, sharpness: 15 },
    });
    setFormError(null);
  };

  const openEdit = (profile: PerformanceProfile) => {
    setCreating(false);
    setEditingId(profile.id);
    setFormName(profile.name);
    setFormDescription(profile.description);
    setFormConfig({
      ...profile.config,
      filters: { ...profile.config.filters },
    });
    setFormError(null);
  };

  const closeEditor = () => {
    setCreating(false);
    setEditingId(null);
    setFormError(null);
  };

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    const editingProfile = profiles.find((p) => p.id === editingId);
    const err = validateProfileName(
      formName,
      profiles.map((p) => p.name),
      editingProfile?.name
    );
    if (err) {
      setFormError(err);
      return;
    }

    const now = new Date().toISOString();
    if (creating) {
      const created: PerformanceProfile = {
        id: `custom-${Date.now()}`,
        name: formName.trim(),
        description: formDescription.trim() || 'Custom More FrameX processing profile.',
        isBuiltIn: false,
        config: { ...formConfig, filters: { ...formConfig.filters } },
        updatedAt: now,
      };
      onSaveProfiles([...profiles, created]);
      onApplyProfile(created.id);
    } else if (editingId) {
      onSaveProfiles(
        profiles.map((p) =>
          p.id === editingId
            ? {
                ...p,
                name: p.isBuiltIn ? p.name : formName.trim(),
                description: formDescription.trim() || p.description,
                config: { ...formConfig, filters: { ...formConfig.filters } },
                updatedAt: now,
              }
            : p
        )
      );
    }
    closeEditor();
  };

  const handleDuplicate = (profile: PerformanceProfile) => {
    const copy: PerformanceProfile = {
      id: `custom-${Date.now()}`,
      name: `${profile.name} Copy`.slice(0, 36),
      description: profile.description,
      isBuiltIn: false,
      config: { ...profile.config, filters: { ...profile.config.filters } },
      updatedAt: new Date().toISOString(),
    };
    onSaveProfiles([...profiles, copy]);
  };

  const handleDelete = (id: string) => {
    const target = profiles.find((p) => p.id === id);
    if (!target || target.isBuiltIn) return;
    const next = profiles.filter((p) => p.id !== id);
    onSaveProfiles(next);
    if (activeProfileId === id) {
      onApplyProfile('preset-balanced');
    }
  };

  const handleResetBuiltIns = () => {
    const defaults = createBuiltInProfiles();
    const customs = profiles.filter((p) => !p.isBuiltIn);
    onSaveProfiles([...defaults, ...customs]);
  };

  const isEditorOpen = creating || editingId !== null;
  const editingBuiltIn = editingId ? profiles.find((p) => p.id === editingId)?.isBuiltIn : false;

  return (
    <div className="space-y-6">
      <section className="flex flex-wrap items-center justify-between gap-3">
        <div className="space-y-0.5">
          <h2 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            Performance Profiles & Presets
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Every profile alters real More FrameX processing settings. Profiles cannot alter Android OS CPU governors or other apps without root.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleResetBuiltIns}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 dark:border-slate-700 px-3 py-2 text-xs font-medium text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
          >
            <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Reset Presets</span>
          </button>
          <button
            type="button"
            onClick={openCreate}
            className="inline-flex items-center gap-1.5 rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
          >
            <Plus className="h-3.5 w-3.5" aria-hidden="true" />
            <span>New Custom Profile</span>
          </button>
        </div>
      </section>

      {isEditorOpen && (
        <form
          onSubmit={handleSave}
          className="rounded-lg border border-sky-300 dark:border-sky-800 bg-white dark:bg-[#111822] p-5 space-y-4"
        >
          <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
            {creating ? 'Create Custom Profile' : `Edit Profile: ${formName}`}
          </h3>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <label className="block space-y-1 text-xs">
              <span className="text-slate-600 dark:text-slate-400">Profile Name</span>
              <input
                type="text"
                value={formName}
                disabled={Boolean(editingBuiltIn)}
                onChange={(e) => setFormName(e.target.value)}
                placeholder="e.g. Low Heat Export"
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100 disabled:opacity-60"
              />
            </label>
            <label className="block space-y-1 text-xs">
              <span className="text-slate-600 dark:text-slate-400">Description</span>
              <input
                type="text"
                value={formDescription}
                onChange={(e) => setFormDescription(e.target.value)}
                placeholder="Notes on when to use this profile"
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-3 py-2 text-xs text-slate-900 dark:text-slate-100"
              />
            </label>
          </div>

          <div className="grid grid-cols-2 md:grid-cols-5 gap-3">
            <label className="block space-y-1 text-xs col-span-2 md:col-span-1">
              <span className="text-slate-600 dark:text-slate-400">Mode</span>
              <select
                value={formConfig.interpolationMode}
                onChange={(e) =>
                  setFormConfig((p) => ({ ...p, interpolationMode: e.target.value as InterpolationMode }))
                }
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2 py-2 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value="motion_compensated">Motion Interp.</option>
                <option value="frame_blend">Frame Blend</option>
                <option value="off">Off</option>
              </select>
            </label>
            <label className="block space-y-1 text-xs">
              <span className="text-slate-600 dark:text-slate-400">Max Res</span>
              <select
                value={formConfig.resolutionCap}
                onChange={(e) =>
                  setFormConfig((p) => ({ ...p, resolutionCap: Number(e.target.value) as ResolutionCap }))
                }
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2 py-2 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value={360}>360p</option>
                <option value={480}>480p</option>
                <option value={720}>720p HD</option>
                <option value={1080}>1080p Full HD</option>
                <option value={1440}>1440p QHD</option>
                <option value={2160}>2160p 4K UHD</option>
              </select>
            </label>
            <label className="block space-y-1 text-xs">
              <span className="text-slate-600 dark:text-slate-400">FPS Cap</span>
              <select
                value={formConfig.targetFpsCap}
                onChange={(e) =>
                  setFormConfig((p) => ({
                    ...p,
                    targetFpsCap: Number(e.target.value) as 24 | 30 | 60 | 90 | 120,
                  }))
                }
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2 py-2 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value={24}>24 fps</option>
                <option value={30}>30 fps</option>
                <option value={60}>60 fps</option>
                <option value={90}>90 fps</option>
                <option value={120}>120 fps</option>
              </select>
            </label>
            <label className="block space-y-1 text-xs">
              <span className="text-slate-600 dark:text-slate-400">Block Size</span>
              <select
                value={formConfig.blockSize}
                onChange={(e) =>
                  setFormConfig((p) => ({ ...p, blockSize: Number(e.target.value) as 8 | 16 }))
                }
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2 py-2 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value={16}>16×16</option>
                <option value={8}>8×8</option>
              </select>
            </label>
            <label className="block space-y-1 text-xs">
              <span className="text-slate-600 dark:text-slate-400">Search Radius</span>
              <select
                value={formConfig.searchRadius}
                onChange={(e) =>
                  setFormConfig((p) => ({ ...p, searchRadius: Number(e.target.value) as 4 | 8 | 12 }))
                }
                className="w-full rounded-md border border-slate-300 dark:border-slate-700 bg-white dark:bg-slate-900 px-2 py-2 text-xs text-slate-900 dark:text-slate-100"
              >
                <option value={4}>±4 px</option>
                <option value={8}>±8 px</option>
                <option value={12}>±12 px</option>
              </select>
            </label>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 pt-2 border-t border-slate-100 dark:border-slate-800/70">
            {([
              ['brightness', 'Brightness', -100, 100],
              ['contrast', 'Contrast', -100, 100],
              ['saturation', 'Saturation', -100, 100],
              ['sharpness', 'Sharpness', 0, 100],
              ['noiseReduction', 'Denoise', 0, 100],
            ] as const).map(([key, label, min, max]) => (
              <label key={key} className="block space-y-1 text-xs">
                <span className="flex justify-between text-slate-600 dark:text-slate-400">
                  <span>{label}</span>
                  <span className="font-mono tabular-nums">{formConfig.filters[key]}</span>
                </span>
                <input
                  type="range"
                  min={min}
                  max={max}
                  value={formConfig.filters[key]}
                  onChange={(e) =>
                    setFormConfig((p) => ({
                      ...p,
                      filters: { ...p.filters, [key]: Number(e.target.value) },
                    }))
                  }
                  className="fx-slider w-full"
                />
              </label>
            ))}
          </div>

          {formError && (
            <p role="alert" className="text-xs text-red-600 dark:text-red-400">
              {formError}
            </p>
          )}

          <div className="flex items-center justify-end gap-2">
            <button
              type="button"
              onClick={closeEditor}
              className="rounded-md border border-slate-300 dark:border-slate-700 px-4 py-2 text-xs font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded-md bg-sky-600 px-4 py-2 text-xs font-medium text-white hover:bg-sky-700 cursor-pointer"
            >
              Save Profile
            </button>
          </div>
        </form>
      )}

      {/* Profile Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 items-stretch">
        {profiles.map((profile) => {
          const isActive = profile.id === activeProfileId;
          const eff = applyRedmiSafetyClamp(profile.config, redmiSafeMode);
          const wasClamped =
            redmiSafeMode &&
            (eff.resolutionCap !== profile.config.resolutionCap ||
              eff.blockSize !== profile.config.blockSize ||
              eff.targetFpsCap !== profile.config.targetFpsCap);

          return (
            <article
              key={profile.id}
              className={`rounded-lg border p-5 flex flex-col justify-between gap-4 bg-white dark:bg-[#111822] ${
                isActive
                  ? 'border-sky-600 dark:border-sky-500'
                  : 'border-slate-200 dark:border-slate-800'
              }`}
            >
              <div className="space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
                      {profile.name}
                    </h3>
                    <p className="text-[11px] text-slate-500 dark:text-slate-400">
                      {profile.isBuiltIn ? 'Built-in preset' : 'Custom profile'}
                      {isActive ? ' · Active' : ''}
                    </p>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      onClick={() => openEdit(profile)}
                      aria-label={`Edit ${profile.name}`}
                      className="rounded p-1.5 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100 cursor-pointer"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDuplicate(profile)}
                      aria-label={`Duplicate ${profile.name}`}
                      className="rounded p-1.5 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100 cursor-pointer"
                    >
                      <Copy className="h-3.5 w-3.5" />
                    </button>
                    {!profile.isBuiltIn && (
                      <button
                        type="button"
                        onClick={() => handleDelete(profile.id)}
                        aria-label={`Delete ${profile.name}`}
                        className="rounded p-1.5 text-slate-500 hover:bg-red-50 dark:hover:bg-red-950/40 hover:text-red-600 dark:hover:text-red-400 cursor-pointer"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                </div>

                <p className="text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                  {profile.description}
                </p>

                <dl className="grid grid-cols-2 gap-2 pt-3 border-t border-slate-100 dark:border-slate-800/70 text-xs">
                  <div>
                    <dt className="text-slate-500 dark:text-slate-400">Method</dt>
                    <dd className="font-medium text-slate-900 dark:text-slate-100 truncate">
                      {interpolationModeLabel(profile.config.interpolationMode).split(' ')[0]}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-slate-500 dark:text-slate-400">Resolution Cap</dt>
                    <dd className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                      {eff.resolutionCap}p{wasClamped ? ` (was ${profile.config.resolutionCap}p)` : ''}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-slate-500 dark:text-slate-400">Block / Radius</dt>
                    <dd className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                      {eff.blockSize}×{eff.blockSize} · r={eff.searchRadius}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-slate-500 dark:text-slate-400">FPS Cap</dt>
                    <dd className="font-mono tabular-nums text-slate-900 dark:text-slate-100">
                      {eff.targetFpsCap} fps
                    </dd>
                  </div>
                </dl>
              </div>

              <button
                type="button"
                onClick={() => onApplyProfile(profile.id)}
                disabled={isActive}
                className={`w-full inline-flex items-center justify-center gap-1.5 rounded-md px-3 py-2 text-xs font-medium transition-colors cursor-pointer ${
                  isActive
                    ? 'bg-sky-50 text-sky-700 dark:bg-sky-500/15 dark:text-sky-300 cursor-default'
                    : 'border border-slate-300 dark:border-slate-700 text-slate-800 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`}
              >
                {isActive && <Check className="h-3.5 w-3.5" aria-hidden="true" />}
                <span>{isActive ? 'Applied' : 'Apply Profile'}</span>
              </button>
            </article>
          );
        })}
      </div>
    </div>
  );
}
