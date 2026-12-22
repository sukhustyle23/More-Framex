import { useCallback, useEffect, useState } from 'react';
import { Cpu, Gem, Gamepad2, ShieldCheck, Zap } from 'lucide-react';
import { HomeDashboardView } from './components/xengine/HomeDashboard';
import { LiveProcessingScreen, XEngineControlScreen } from './components/xengine/LiveAndEngineViews';
import {
  BenchmarkScreen,
  HardwareMonitorScreen,
  HistoryScreen,
  SettingsScreen,
} from './components/xengine/MonitorBenchmarkHistorySettings';
import {
  FrameInterpolationScreen,
  VideoEnhancementScreen,
  VideoProcessScreen,
} from './components/xengine/ProcessViews';
import { OnboardingView, SplashView } from './components/xengine/SplashOnboarding';
import { BottomTabBar, type MainTab } from './components/xengine/XVisuals';
import { detectHardwareVideoCapabilities } from './engine/capabilities';
import { collectBrowserDiagnostics, measureDisplayRefreshRate } from './engine/diagnostics';
import type {
  AppSettings,
  BenchmarkRun,
  DiagnosticMetricRow,
  HardwareVideoCapabilities,
  ProcessingConfig,
  ProcessingJob,
} from './types/models';
import { createBuiltInProfiles } from './utils/appLogic';
import {
  clearAllLocalData,
  loadBenchmarks,
  loadHistory,
  loadSettings,
  saveBenchmarks,
  saveHistory,
  saveSettings,
} from './utils/storage';

type ScreenId =
  | 'splash'
  | 'onboarding'
  | 'home'
  | 'video'
  | 'interpolation'
  | 'enhancement'
  | 'live'
  | 'engine'
  | 'monitor'
  | 'benchmark'
  | 'history'
  | 'settings';

const ONBOARD_KEY = 'mfx_onboarding_done_v2';

export default function App() {
  const [screen, setScreen] = useState<ScreenId>(() => {
    try {
      return localStorage.getItem(ONBOARD_KEY) === '1' ? 'home' : 'splash';
    } catch {
      return 'splash';
    }
  });
  const [settings, setSettings] = useState<AppSettings>(() => loadSettings());
  const [history, setHistory] = useState<ProcessingJob[]>(() => loadHistory());
  const [benchmarks, setBenchmarks] = useState<BenchmarkRun[]>(() => loadBenchmarks());
  const [diagnostics, setDiagnostics] = useState<DiagnosticMetricRow[]>([]);
  const [capabilities, setCapabilities] = useState<HardwareVideoCapabilities | null>(null);
  const [config, setConfig] = useState<ProcessingConfig>(() => {
    const builtIns = createBuiltInProfiles();
    return {
      ...builtIns[1].config,
      resolutionCap: 1080,
      fpsMultiplier: 3,
      targetFpsCap: 90,
      codec: 'avc',
    };
  });

  const refreshDiagnostics = useCallback(async () => {
    const hz = await measureDisplayRefreshRate(35);
    const [rows, caps] = await Promise.all([
      collectBrowserDiagnostics(hz),
      detectHardwareVideoCapabilities(hz),
    ]);
    setDiagnostics(rows);
    setCapabilities(caps);
  }, []);

  useEffect(() => {
    void refreshDiagnostics();
  }, [refreshDiagnostics]);

  const finishOnboarding = () => {
    try {
      localStorage.setItem(ONBOARD_KEY, '1');
    } catch {
      // Ignore storage errors in private mode
    }
    setScreen('home');
  };

  const activeMainTab: MainTab =
    screen === 'video' || screen === 'interpolation' || screen === 'enhancement' || screen === 'history'
      ? 'process'
      : screen === 'live'
      ? 'live'
      : screen === 'engine' || screen === 'monitor' || screen === 'benchmark'
      ? 'engine'
      : screen === 'settings'
      ? 'settings'
      : 'home';

  const handleTabSelect = (tab: MainTab) => {
    if (tab === 'home') setScreen('home');
    else if (tab === 'process') setScreen('video');
    else if (tab === 'live') setScreen('live');
    else if (tab === 'engine') setScreen('engine');
    else setScreen('settings');
  };

  const handleSaveJob = (job: ProcessingJob) => {
    const next = [job, ...history].slice(0, 30);
    setHistory(next);
    saveHistory(next);
  };

  const handleDeleteJob = (id: string) => {
    const next = history.filter((j) => j.id !== id);
    setHistory(next);
    saveHistory(next);
  };

  const handleClearHistory = () => {
    setHistory([]);
    saveHistory([]);
  };

  const handleSaveBenchmark = (run: BenchmarkRun) => {
    const next = [run, ...benchmarks].slice(0, 20);
    setBenchmarks(next);
    saveBenchmarks(next);
  };

  const handleUpdateSettings = (next: AppSettings) => {
    setSettings(next);
    saveSettings(next);
  };

  const handleClearAll = () => {
    clearAllLocalData();
    setHistory([]);
    setBenchmarks([]);
  };

  const showChrome = screen !== 'splash' && screen !== 'onboarding';

  const quickNav: Array<{ id: ScreenId; label: string }> = [
    { id: 'splash', label: 'Splash' },
    { id: 'onboarding', label: 'Onboarding' },
    { id: 'home', label: 'Home' },
    { id: 'video', label: 'Video Process' },
    { id: 'interpolation', label: 'Interpolation' },
    { id: 'enhancement', label: 'Enhancement' },
    { id: 'live', label: 'Live Capture' },
    { id: 'engine', label: 'X-Engine' },
    { id: 'monitor', label: 'Monitor' },
    { id: 'benchmark', label: 'Benchmark' },
    { id: 'history', label: 'History' },
    { id: 'settings', label: 'Settings' },
  ];

  return (
    <div className="mfx-ambient-bg min-h-screen w-full text-white flex flex-col lg:flex-row lg:items-center lg:justify-center lg:gap-12 lg:px-8 lg:py-6">
      {/* Desktop Showcase Side Panel matching the left branding column of the reference image */}
      <aside className="hidden lg:flex lg:w-[340px] flex-col gap-6 select-none">
        <div className="flex flex-col items-start gap-3">
          <div className="relative">
            <div className="absolute -inset-4 rounded-full bg-cyan-500/20 blur-2xl" />
            <img
              src="/assets/xengine/xengine_logo_3d.webp"
              alt="More FrameX 3D Logo"
              className="relative h-24 w-24 rounded-3xl object-cover shadow-[0_0_36px_rgba(41,121,255,0.6)] ring-1 ring-cyan-300/45"
            />
          </div>
          <div>
            <div className="text-[16px] font-extrabold italic tracking-[0.18em] text-cyan-200">MORE</div>
            <h1 className="text-[44px] font-extrabold italic leading-[0.92] tracking-tight text-white drop-shadow-[0_0_24px_rgba(0,229,255,0.4)]">
              FRAMEX
            </h1>
            <div className="mt-1.5 text-[11px] font-semibold uppercase tracking-[0.46em] text-cyan-200/80">
              THEWAYYER
            </div>
          </div>
          <p className="text-[14px] font-semibold text-slate-200">
            Next-Gen Frame Processing with X-Engine
          </p>
        </div>

        <ul className="space-y-3 text-[13px] font-semibold text-slate-100">
          <li className="flex items-center gap-3">
            <Zap className="h-4 w-4 text-amber-300" />
            <span>2× / 3× / 4× Frame Generation</span>
          </li>
          <li className="flex items-center gap-3">
            <Gem className="h-4 w-4 text-cyan-300" />
            <span>Video Enhancement Studio</span>
          </li>
          <li className="flex items-center gap-3">
            <Gamepad2 className="h-4 w-4 text-blue-300" />
            <span>Live Screen Processing</span>
          </li>
          <li className="flex items-center gap-3">
            <Cpu className="h-4 w-4 text-violet-300" />
            <span>Full Hardware Power</span>
          </li>
          <li className="flex items-center gap-3">
            <ShieldCheck className="h-4 w-4 text-emerald-300" />
            <span>100% Offline · Sukhman Singh</span>
          </li>
        </ul>

        <div className="text-[13px] font-extrabold italic text-cyan-300 tracking-wide">
          Smarter. Faster. Smoother.
        </div>

        {/* Quick Screen Explorer */}
        <div className="space-y-2 border-t border-blue-500/20 pt-4">
          <div className="text-[10px] font-bold uppercase tracking-[0.18em] text-slate-400">
            Jump to Screen
          </div>
          <div className="flex flex-wrap gap-1.5">
            {quickNav.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setScreen(item.id)}
                className={`rounded-full px-2.5 py-1 text-[10px] font-bold transition ${
                  screen === item.id
                    ? 'mfx-tab-active text-white'
                    : 'border border-blue-500/25 bg-[#0a132a]/80 text-slate-300 hover:border-cyan-400/50 hover:text-white'
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>
      </aside>

      {/* Main App Viewport (Mobile edge-to-edge, Desktop sleek phone frame matching mockup) */}
      <div className="relative flex min-h-screen w-full flex-col bg-[#040712] lg:min-h-0 lg:h-[812px] lg:w-[390px] lg:rounded-[2.6rem] lg:border lg:border-cyan-400/35 lg:shadow-[0_0_60px_rgba(41,121,255,0.28)] overflow-hidden">
        {/* Scrollable Screen Content */}
        <main className="flex-1 overflow-y-auto overflow-x-hidden">
          {screen === 'splash' && <SplashView onEnter={() => setScreen('onboarding')} />}
          {screen === 'onboarding' && <OnboardingView onComplete={finishOnboarding} />}
          {screen === 'home' && (
            <HomeDashboardView
              history={history}
              capabilities={capabilities}
              activeProfileName="X-Engine Pro"
              onStartProcessing={() => setScreen('video')}
              onOpenLive={() => setScreen('live')}
              onOpenEnhancement={() => setScreen('enhancement')}
              onOpenMonitor={() => setScreen('monitor')}
              onOpenHistory={() => setScreen('history')}
              onOpenSettings={() => setScreen('settings')}
              onOpenEngine={() => setScreen('engine')}
            />
          )}
          {screen === 'video' && (
            <VideoProcessScreen
              config={config}
              onUpdateConfig={setConfig}
              onBack={() => setScreen('home')}
              onOpenSettings={() => setScreen('settings')}
              onOpenInterpolation={() => setScreen('interpolation')}
              onOpenEnhancement={() => setScreen('enhancement')}
              onJobComplete={handleSaveJob}
              profileName="X-Engine Pro"
              preserveAudio={settings.preserveAudioOnExport}
            />
          )}
          {screen === 'interpolation' && (
            <FrameInterpolationScreen
              config={config}
              onUpdateConfig={setConfig}
              onBack={() => setScreen('video')}
              onStartVideo={() => setScreen('video')}
            />
          )}
          {screen === 'enhancement' && (
            <VideoEnhancementScreen
              config={config}
              onUpdateConfig={setConfig}
              onBack={() => setScreen('video')}
              onApplied={() => setScreen('video')}
            />
          )}
          {screen === 'live' && (
            <LiveProcessingScreen
              onBack={() => setScreen('home')}
              onOpenSettings={() => setScreen('settings')}
            />
          )}
          {screen === 'engine' && (
            <XEngineControlScreen onBack={() => setScreen('home')} />
          )}
          {screen === 'monitor' && (
            <HardwareMonitorScreen
              diagnostics={diagnostics}
              capabilities={capabilities}
              onRefresh={() => void refreshDiagnostics()}
              onBack={() => setScreen('home')}
            />
          )}
          {screen === 'benchmark' && (
            <BenchmarkScreen
              config={config}
              benchmarks={benchmarks}
              onSaveBenchmark={handleSaveBenchmark}
              onBack={() => setScreen('engine')}
              profileName="X-Engine Pro"
            />
          )}
          {screen === 'history' && (
            <HistoryScreen
              history={history}
              onDelete={handleDeleteJob}
              onClearAll={handleClearHistory}
              onBack={() => setScreen('home')}
            />
          )}
          {screen === 'settings' && (
            <SettingsScreen
              settings={settings}
              onUpdateSettings={handleUpdateSettings}
              onReplayOnboarding={() => setScreen('onboarding')}
              onClearAllData={handleClearAll}
            />
          )}
        </main>

        {/* Exact 5-Item Bottom Navigation Bar */}
        {showChrome && <BottomTabBar active={activeMainTab} onSelect={handleTabSelect} />}
      </div>
    </div>
  );
}
