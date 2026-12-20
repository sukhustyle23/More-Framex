import { useCallback, useEffect, useMemo, useState } from 'react';
import { AboutView } from './components/AboutView';
import { BenchmarkView } from './components/BenchmarkView';
import { DashboardView } from './components/DashboardView';
import { GamingToolsView } from './components/GamingToolsView';
import { HistoryView } from './components/HistoryView';
import { LayoutShell } from './components/LayoutShell';
import { LiveCaptureView } from './components/LiveCaptureView';
import { ProfilesView } from './components/ProfilesView';
import { SettingsView } from './components/SettingsView';
import { VideoProcessingView } from './components/VideoProcessingView';
import { collectBrowserDiagnostics, measureDisplayRefreshRate } from './engine/diagnostics';
import type {
  AppSettings,
  BenchmarkRun,
  DiagnosticMetricRow,
  GameLaunchProfile,
  NavigationSection,
  PerformanceProfile,
  ProcessingJob,
} from './types/models';
import { createBuiltInProfiles, DEFAULT_SETTINGS } from './utils/appLogic';
import {
  clearAllLocalData,
  loadActiveProfileId,
  loadBenchmarks,
  loadGameProfiles,
  loadHistory,
  loadProfiles,
  loadSettings,
  saveActiveProfileId,
  saveBenchmarks,
  saveGameProfiles,
  saveHistory,
  saveProfiles,
  saveSettings,
} from './utils/storage';

function resolveTheme(mode: AppSettings['theme']): 'dark' | 'light' {
  if (mode === 'system') {
    if (typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: light)').matches) {
      return 'light';
    }
    return 'dark';
  }
  return mode;
}

export default function App() {
  const [activeSection, setActiveSection] = useState<NavigationSection>('dashboard');
  const [settings, setSettings] = useState<AppSettings>(() => loadSettings());
  const [profiles, setProfiles] = useState<PerformanceProfile[]>(() => loadProfiles());
  const [activeProfileId, setActiveProfileId] = useState<string>(() => loadActiveProfileId());
  const [history, setHistory] = useState<ProcessingJob[]>(() => loadHistory());
  const [benchmarks, setBenchmarks] = useState<BenchmarkRun[]>(() => loadBenchmarks());
  const [gameProfiles, setGameProfiles] = useState<GameLaunchProfile[]>(() => loadGameProfiles());

  const [diagnostics, setDiagnostics] = useState<DiagnosticMetricRow[]>([]);
  const [isRefreshingDiag, setIsRefreshingDiag] = useState(false);

  const resolvedTheme = resolveTheme(settings.theme);

  // Apply Tailwind v4 `.dark` class on <html>
  useEffect(() => {
    const root = document.documentElement;
    if (resolvedTheme === 'dark') {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [resolvedTheme]);

  // Listen to OS color-scheme changes when theme is set to system
  useEffect(() => {
    if (settings.theme !== 'system' || !window.matchMedia) return;
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => {
      document.documentElement.classList.toggle('dark', mq.matches);
    };
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, [settings.theme]);

  const refreshDiagnostics = useCallback(async () => {
    setIsRefreshingDiag(true);
    try {
      const hz = await measureDisplayRefreshRate(40);
      const rows = await collectBrowserDiagnostics(hz);
      setDiagnostics(rows);
    } finally {
      setIsRefreshingDiag(false);
    }
  }, []);

  useEffect(() => {
    void refreshDiagnostics();
  }, [refreshDiagnostics]);

  const activeProfile = useMemo(() => {
    return profiles.find((p) => p.id === activeProfileId) ?? profiles[0] ?? createBuiltInProfiles()[1];
  }, [profiles, activeProfileId]);

  const handleApplyProfile = (id: string) => {
    setActiveProfileId(id);
    saveActiveProfileId(id);
  };

  const handleSaveProfiles = (next: PerformanceProfile[]) => {
    setProfiles(next);
    saveProfiles(next);
  };

  const handleUpdateSettings = (next: AppSettings) => {
    setSettings(next);
    saveSettings(next);
  };

  const handleToggleTheme = () => {
    const nextTheme = resolvedTheme === 'dark' ? 'light' : 'dark';
    handleUpdateSettings({ ...settings, theme: nextTheme });
  };

  const handleJobRecorded = (job: ProcessingJob) => {
    setHistory((prev) => {
      const next = [job, ...prev];
      saveHistory(next);
      return next;
    });
  };

  const handleDeleteJob = (id: string) => {
    setHistory((prev) => {
      const next = prev.filter((j) => j.id !== id);
      saveHistory(next);
      return next;
    });
  };

  const handleClearHistory = () => {
    setHistory([]);
    saveHistory([]);
  };

  const handleAddBenchmark = (run: BenchmarkRun) => {
    setBenchmarks((prev) => {
      const next = [run, ...prev];
      saveBenchmarks(next);
      return next;
    });
  };

  const handleClearBenchmarks = () => {
    setBenchmarks([]);
    saveBenchmarks([]);
  };

  const handleSaveGameProfiles = (next: GameLaunchProfile[]) => {
    setGameProfiles(next);
    saveGameProfiles(next);
  };

  const handleClearAllData = () => {
    clearAllLocalData();
    const defaults = createBuiltInProfiles();
    setSettings(DEFAULT_SETTINGS);
    setProfiles(defaults);
    setActiveProfileId('preset-balanced');
    setHistory([]);
    setBenchmarks([]);
    setGameProfiles([]);
  };

  const topBarAction =
    activeSection === 'dashboard' ? (
      <button
        type="button"
        onClick={() => setActiveSection('video')}
        className="rounded-md bg-sky-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-sky-700 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
      >
        Process Video
      </button>
    ) : undefined;

  return (
    <LayoutShell
      activeSection={activeSection}
      onSelectSection={setActiveSection}
      activeProfileName={activeProfile.name}
      redmiSafeMode={settings.redmiSafeMode}
      resolvedTheme={resolvedTheme}
      onToggleTheme={handleToggleTheme}
      topBarAction={topBarAction}
    >
      {activeSection === 'dashboard' && (
        <DashboardView
          diagnostics={diagnostics}
          activeProfile={activeProfile}
          profiles={profiles}
          onApplyProfile={handleApplyProfile}
          redmiSafeMode={settings.redmiSafeMode}
          history={history}
          benchmarks={benchmarks}
          onNavigate={setActiveSection}
        />
      )}

      {activeSection === 'video' && (
        <VideoProcessingView
          activeProfile={activeProfile}
          redmiSafeMode={settings.redmiSafeMode}
          showMotionVectorsDefault={settings.showMotionVectorsDefault}
          preserveAudioOnExport={settings.preserveAudioOnExport}
          onJobRecorded={handleJobRecorded}
        />
      )}

      {activeSection === 'capture' && (
        <LiveCaptureView
          activeProfile={activeProfile}
          redmiSafeMode={settings.redmiSafeMode}
        />
      )}

      {activeSection === 'gaming' && (
        <GamingToolsView
          diagnostics={diagnostics}
          isRefreshing={isRefreshingDiag}
          onRefreshDiagnostics={refreshDiagnostics}
          benchmarks={benchmarks}
          profiles={profiles}
          gameProfiles={gameProfiles}
          onSaveGameProfiles={handleSaveGameProfiles}
          onApplyProfile={handleApplyProfile}
        />
      )}

      {activeSection === 'profiles' && (
        <ProfilesView
          profiles={profiles}
          activeProfileId={activeProfile.id}
          redmiSafeMode={settings.redmiSafeMode}
          onApplyProfile={handleApplyProfile}
          onSaveProfiles={handleSaveProfiles}
        />
      )}

      {activeSection === 'benchmark' && (
        <BenchmarkView
          activeProfile={activeProfile}
          redmiSafeMode={settings.redmiSafeMode}
          benchmarks={benchmarks}
          onAddBenchmark={handleAddBenchmark}
          onClearBenchmarks={handleClearBenchmarks}
        />
      )}

      {activeSection === 'history' && (
        <HistoryView
          history={history}
          onDeleteJob={handleDeleteJob}
          onClearHistory={handleClearHistory}
          onNavigate={setActiveSection}
        />
      )}

      {activeSection === 'settings' && (
        <SettingsView
          settings={settings}
          onUpdateSettings={handleUpdateSettings}
          onClearAllData={handleClearAllData}
        />
      )}

      {activeSection === 'about' && <AboutView />}
    </LayoutShell>
  );
}
