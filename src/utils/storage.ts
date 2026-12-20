import type {
  AppSettings,
  BenchmarkRun,
  GameLaunchProfile,
  PerformanceProfile,
  ProcessingJob,
} from '../types/models';
import { createBuiltInProfiles, DEFAULT_SETTINGS } from './appLogic';

const KEYS = {
  settings: 'moreframex.settings.v1',
  profiles: 'moreframex.profiles.v1',
  activeProfileId: 'moreframex.activeProfileId.v1',
  history: 'moreframex.history.v1',
  benchmarks: 'moreframex.benchmarks.v1',
  gameProfiles: 'moreframex.gameProfiles.v1',
} as const;

function safeReadJson<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function safeWriteJson(key: string, value: unknown): boolean {
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
    return true;
  } catch {
    return false;
  }
}

export function loadSettings(): AppSettings {
  const stored = safeReadJson<Partial<AppSettings>>(KEYS.settings, {});
  return { ...DEFAULT_SETTINGS, ...stored };
}

export function saveSettings(settings: AppSettings): boolean {
  return safeWriteJson(KEYS.settings, settings);
}

export function loadProfiles(): PerformanceProfile[] {
  const builtIns = createBuiltInProfiles();
  const stored = safeReadJson<PerformanceProfile[]>(KEYS.profiles, []);
  if (!Array.isArray(stored) || stored.length === 0) {
    return builtIns;
  }
  // Ensure built-ins are always present even if storage was partially edited
  const byId = new Map<string, PerformanceProfile>();
  for (const p of builtIns) byId.set(p.id, p);
  for (const p of stored) {
    if (p && typeof p.id === 'string' && p.config) {
      byId.set(p.id, p);
    }
  }
  return Array.from(byId.values());
}

export function saveProfiles(profiles: PerformanceProfile[]): boolean {
  return safeWriteJson(KEYS.profiles, profiles);
}

export function loadActiveProfileId(): string {
  try {
    return window.localStorage.getItem(KEYS.activeProfileId) || 'preset-balanced';
  } catch {
    return 'preset-balanced';
  }
}

export function saveActiveProfileId(id: string): void {
  try {
    window.localStorage.setItem(KEYS.activeProfileId, id);
  } catch {
    // Ignore storage restriction
  }
}

export function loadHistory(): ProcessingJob[] {
  const stored = safeReadJson<ProcessingJob[]>(KEYS.history, []);
  return Array.isArray(stored) ? stored : [];
}

export function saveHistory(history: ProcessingJob[]): boolean {
  return safeWriteJson(KEYS.history, history.slice(0, 100));
}

export function loadBenchmarks(): BenchmarkRun[] {
  const stored = safeReadJson<BenchmarkRun[]>(KEYS.benchmarks, []);
  return Array.isArray(stored) ? stored : [];
}

export function saveBenchmarks(runs: BenchmarkRun[]): boolean {
  return safeWriteJson(KEYS.benchmarks, runs.slice(0, 50));
}

export function loadGameProfiles(): GameLaunchProfile[] {
  const stored = safeReadJson<GameLaunchProfile[]>(KEYS.gameProfiles, []);
  return Array.isArray(stored) ? stored : [];
}

export function saveGameProfiles(profiles: GameLaunchProfile[]): boolean {
  return safeWriteJson(KEYS.gameProfiles, profiles);
}

export function clearAllLocalData(): void {
  try {
    Object.values(KEYS).forEach((k) => window.localStorage.removeItem(k));
  } catch {
    // Ignore storage restriction
  }
}
