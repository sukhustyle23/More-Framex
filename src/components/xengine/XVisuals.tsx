import React, { useEffect, useRef, useState } from 'react';
import type { MotionVector } from '../../engine/motionMath';
import { Activity, Cpu, Home, PlaySquare, Radio, Settings } from 'lucide-react';

export type MainTab = 'home' | 'process' | 'live' | 'engine' | 'settings';

export function XBrandWordmark({ size = 'md' }: { size?: 'sm' | 'md' | 'lg' }) {
  const titleCls =
    size === 'lg'
      ? 'text-[34px] leading-[0.95] tracking-[0.04em]'
      : size === 'sm'
      ? 'text-[15px] leading-none tracking-[0.06em]'
      : 'text-[22px] leading-[0.98] tracking-[0.05em]';

  return (
    <div className="flex flex-col items-center text-center select-none">
      <div className={`font-extrabold italic uppercase text-white drop-shadow-[0_0_16px_rgba(0,229,255,0.45)] ${titleCls}`}>
        {size === 'lg' && <div className="text-[20px] font-bold tracking-[0.14em] text-cyan-200">MORE</div>}
        {size === 'md' && <div className="text-[13px] font-bold tracking-[0.14em] text-cyan-200">MORE</div>}
        <span>{size === 'sm' ? 'MORE FRAMEX' : 'FRAMEX'}</span>
      </div>
      <div
        className={`mt-1 font-semibold uppercase text-cyan-200/80 ${
          size === 'lg' ? 'text-[11px] tracking-[0.42em]' : size === 'sm' ? 'text-[8px] tracking-[0.28em]' : 'text-[9px] tracking-[0.34em]'
        }`}
      >
        THEWAYYER
      </div>
    </div>
  );
}

export function XEngineOrbCard({
  statusLabel,
  sublabel,
  active,
}: {
  statusLabel: string;
  sublabel: string;
  active: boolean;
}) {
  return (
    <div className="relative flex flex-col items-center justify-center py-4 overflow-hidden rounded-3xl">
      <div
        className={`pointer-events-none absolute inset-0 rounded-3xl transition-opacity duration-500 ${
          active ? 'opacity-100' : 'opacity-70'
        }`}
        style={{
          background:
            'radial-gradient(circle at 50% 45%, rgba(0,229,255,0.22), rgba(41,121,255,0.14) 38%, rgba(139,92,246,0.12) 60%, transparent 78%)',
        }}
      />
      <div className="relative flex items-center justify-center">
        <div
          className={`absolute h-36 w-36 rounded-full border border-cyan-400/35 ${
            active ? 'animate-spin' : ''
          }`}
          style={{
            animationDuration: '6s',
            background: 'conic-gradient(from 0deg, transparent 0deg, rgba(0,229,255,0.6) 65deg, rgba(139,92,246,0.5) 140deg, transparent 210deg)',
            WebkitMask: 'radial-gradient(farthest-side, transparent calc(100% - 3px), #000 calc(100% - 2px))',
            mask: 'radial-gradient(farthest-side, transparent calc(100% - 3px), #000 calc(100% - 2px))',
          }}
        />
        <img
          src="/assets/xengine/xengine_logo_3d.webp"
          alt="X-Engine 3D Emblem"
          className="relative h-28 w-28 rounded-3xl object-cover shadow-[0_0_32px_rgba(41,121,255,0.55)] ring-1 ring-cyan-300/45"
        />
      </div>
      <div className="relative mt-3 flex flex-col items-center">
        <span className="text-[12px] font-extrabold uppercase tracking-[0.22em] text-cyan-200 drop-shadow-[0_0_10px_rgba(0,229,255,0.5)]">
          X-ENGINE
        </span>
        <span className="mt-0.5 text-[11px] font-medium text-slate-300">
          {statusLabel} · {sublabel}
        </span>
      </div>
    </div>
  );
}

export function NeonCircularGauge({
  valuePct,
  label,
  valueText,
  accentStart = '#00e5ff',
  accentEnd = '#3b82f6',
  size = 86,
  stroke = 7,
}: {
  valuePct: number | null;
  label: string;
  valueText: string;
  accentStart?: string;
  accentEnd?: string;
  size?: number;
  stroke?: number;
}) {
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const clamped = valuePct == null ? 0 : Math.max(0, Math.min(100, valuePct));
  const offset = c - (clamped / 100) * c;
  const gradId = `gauge-${label.replace(/[^a-z0-9]/gi, '')}-${size}`;

  return (
    <div className="flex flex-col items-center gap-1.5">
      <div className="relative flex items-center justify-center" style={{ width: size, height: size }}>
        <svg width={size} height={size} className="-rotate-90">
          <defs>
            <linearGradient id={gradId} x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stopColor={accentStart} />
              <stop offset="100%" stopColor={accentEnd} />
            </linearGradient>
          </defs>
          <circle
            cx={size / 2}
            cy={size / 2}
            r={r}
            fill="none"
            stroke="rgba(51, 78, 128, 0.38)"
            strokeWidth={stroke}
          />
          {valuePct != null && (
            <circle
              cx={size / 2}
              cy={size / 2}
              r={r}
              fill="none"
              stroke={`url(#${gradId})`}
              strokeWidth={stroke}
              strokeDasharray={c}
              strokeDashoffset={offset}
              strokeLinecap="round"
              style={{ filter: `drop-shadow(0 0 6px ${accentStart}88)`, transition: 'stroke-dashoffset 0.5s ease' }}
            />
          )}
        </svg>
        <span className="absolute text-[15px] font-extrabold tabular-nums text-white">{valueText}</span>
      </div>
      <span className="text-[11px] font-semibold uppercase tracking-[0.06em] text-slate-300">{label}</span>
    </div>
  );
}

export function SpeedometerArcGauge({
  value,
  maxValue = 160,
  unit = 'FPS',
  subtitle,
}: {
  value: number | null;
  maxValue?: number;
  unit?: string;
  subtitle: string;
}) {
  const size = 216;
  const stroke = 13;
  const r = 84;
  const cx = size / 2;
  const cy = size / 2;
  const startAngle = 140;
  const sweepAngle = 260;
  const ratio = value == null ? 0 : Math.max(0, Math.min(1, value / maxValue));

  const polar = (angDeg: number) => {
    const rad = ((angDeg - 90) * Math.PI) / 180;
    return { x: cx + r * Math.cos(rad), y: cy + r * Math.sin(rad) };
  };

  const arcPath = (fromDeg: number, toDeg: number) => {
    const s = polar(fromDeg);
    const e = polar(toDeg);
    const largeArc = toDeg - fromDeg > 180 ? 1 : 0;
    return `M ${s.x} ${s.y} A ${r} ${r} 0 ${largeArc} 1 ${e.x} ${e.y}`;
  };

  return (
    <div className="relative flex flex-col items-center justify-center">
      <svg width={size} height={178} viewBox={`0 0 ${size} 184`}>
        <defs>
          <linearGradient id="mfx-speedo-grad" x1="0%" y1="100%" x2="100%" y2="0%">
            <stop offset="0%" stopColor="#00e5ff" />
            <stop offset="50%" stopColor="#2979ff" />
            <stop offset="100%" stopColor="#a855f7" />
          </linearGradient>
        </defs>
        <path
          d={arcPath(startAngle, startAngle + sweepAngle)}
          fill="none"
          stroke="rgba(51,78,128,0.42)"
          strokeWidth={stroke}
          strokeLinecap="round"
        />
        {value != null && ratio > 0 && (
          <path
            d={arcPath(startAngle, startAngle + sweepAngle * ratio)}
            fill="none"
            stroke="url(#mfx-speedo-grad)"
            strokeWidth={stroke}
            strokeLinecap="round"
            style={{ filter: 'drop-shadow(0 0 12px rgba(0,229,255,0.65))', transition: 'all 0.55s ease' }}
          />
        )}
      </svg>
      <div className="absolute top-[58px] flex flex-col items-center">
        <span className="text-[42px] font-extrabold leading-none tracking-tight tabular-nums text-white drop-shadow-[0_0_16px_rgba(0,229,255,0.45)]">
          {value == null ? '—' : value.toFixed(0)}
        </span>
        <span className="mt-1 text-[13px] font-bold uppercase tracking-[0.22em] text-cyan-300">{unit}</span>
        <span className="mt-2 rounded-full border border-emerald-400/40 bg-emerald-500/15 px-3 py-0.5 text-[11px] font-semibold text-emerald-300">
          {subtitle}
        </span>
      </div>
    </div>
  );
}

export function WaveformSparkline({
  values,
  color = '#00e5ff',
  height = 54,
}: {
  values: number[];
  color?: string;
  height?: number;
}) {
  const w = 320;
  if (values.length < 2) {
    return (
      <div
        className="flex items-center justify-center rounded-xl border border-blue-500/20 bg-[#060b18]/70 text-[11px] text-slate-400"
        style={{ height }}
      >
        Awaiting live telemetry samples
      </div>
    );
  }
  const max = Math.max(...values, 1);
  const min = Math.min(...values, 0);
  const span = Math.max(max - min, 1);
  const pts = values.map((v, i) => {
    const x = (i / (values.length - 1)) * w;
    const y = height - 6 - ((v - min) / span) * (height - 14);
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  });
  const lineD = `M ${pts.join(' L ')}`;
  const areaD = `${lineD} L ${w},${height} L 0,${height} Z`;

  return (
    <svg
      viewBox={`0 0 ${w} ${height}`}
      preserveAspectRatio="none"
      className="w-full rounded-xl border border-blue-500/20 bg-[#050914]/80"
      style={{ height }}
    >
      <defs>
        <linearGradient id={`wave-${color.slice(1)}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={color} stopOpacity="0.34" />
          <stop offset="100%" stopColor={color} stopOpacity="0" />
        </linearGradient>
      </defs>
      <path d={areaD} fill={`url(#wave-${color.slice(1)})`} />
      <path
        d={lineD}
        fill="none"
        stroke={color}
        strokeWidth="2.2"
        strokeLinejoin="round"
        strokeLinecap="round"
        style={{ filter: `drop-shadow(0 0 6px ${color}88)` }}
      />
    </svg>
  );
}

export function SplitCompareBox({
  leftLabel,
  rightLabel,
  beforeContent,
  afterContent,
  heightClass = 'h-48',
}: {
  leftLabel: string;
  rightLabel: string;
  beforeContent: React.ReactNode;
  afterContent: React.ReactNode;
  heightClass?: string;
}) {
  const [split, setSplit] = useState(50);

  return (
    <div className="space-y-2">
      <div className={`relative w-full overflow-hidden rounded-2xl border border-cyan-400/35 bg-[#050914] ${heightClass}`}>
        <div className="absolute inset-0">{afterContent}</div>
        <div
          className="absolute inset-0 overflow-hidden"
          style={{ clipPath: `inset(0 ${100 - split}% 0 0)` }}
        >
          {beforeContent}
        </div>
        <div
          className="pointer-events-none absolute top-0 bottom-0 w-0.5 bg-cyan-300 shadow-[0_0_12px_rgba(0,229,255,0.95)]"
          style={{ left: `${split}%` }}
        >
          <div className="absolute left-1/2 top-1/2 flex h-7 w-7 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full border border-white/80 bg-[#081226]/90 text-[10px] font-bold text-cyan-300 shadow-[0_0_12px_rgba(0,229,255,0.7)]">
            ↔
          </div>
        </div>
        <span className="pointer-events-none absolute bottom-2 left-2 rounded-md bg-black/70 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-white">
          {leftLabel}
        </span>
        <span className="pointer-events-none absolute bottom-2 right-2 rounded-md bg-black/70 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-cyan-300">
          {rightLabel}
        </span>
        <input
          type="range"
          min={5}
          max={95}
          value={split}
          onChange={(e) => setSplit(Number(e.target.value))}
          aria-label={`Compare ${leftLabel} and ${rightLabel}`}
          className="absolute inset-0 h-full w-full cursor-ew-resize opacity-0"
        />
      </div>
    </div>
  );
}

/** Genuine block motion-magnitude thermal heatmap from estimated MotionVectors. */
export function MotionHeatmapCanvas({
  vectors,
  width,
  height,
  blockSize,
}: {
  vectors: MotionVector[];
  width: number;
  height: number;
  blockSize: number;
}) {
  const ref = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = ref.current;
    if (!canvas) return;
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const grad = ctx.createLinearGradient(0, 0, width, height);
    grad.addColorStop(0, '#091538');
    grad.addColorStop(1, '#040a1e');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, width, height);

    if (vectors.length === 0) return;

    for (const v of vectors) {
      const mag = Math.hypot(v.dx, v.dy);
      const norm = Math.min(1, mag / 10);
      const hue = 220 - norm * 195; // deep blue (static) -> cyan -> emerald -> yellow -> red (fast motion)
      const alpha = 0.25 + norm * 0.7;
      ctx.fillStyle = `hsla(${hue}, 95%, 54%, ${alpha})`;
      ctx.fillRect(v.blockX, v.blockY, blockSize, blockSize);
    }

    // Crisp vector direction lines for strong motion blocks
    ctx.strokeStyle = 'rgba(255,255,255,0.65)';
    ctx.lineWidth = 1;
    for (const v of vectors) {
      const mag = Math.hypot(v.dx, v.dy);
      if (mag < 1.2) continue;
      const cx = v.blockX + blockSize / 2;
      const cy = v.blockY + blockSize / 2;
      ctx.beginPath();
      ctx.moveTo(cx, cy);
      ctx.lineTo(cx + v.dx * 1.4, cy + v.dy * 1.4);
      ctx.stroke();
    }
  }, [vectors, width, height, blockSize]);

  return (
    <canvas
      ref={ref}
      className="h-24 w-full rounded-xl border border-cyan-400/35 bg-[#060d20] object-cover"
    />
  );
}

export function BottomTabBar({
  active,
  onSelect,
}: {
  active: MainTab;
  onSelect: (tab: MainTab) => void;
}) {
  const items: Array<{ id: MainTab; label: string; icon: React.ReactNode }> = [
    { id: 'home', label: 'Home', icon: <Home className="h-5 w-5" /> },
    { id: 'process', label: 'Process', icon: <PlaySquare className="h-5 w-5" /> },
    { id: 'live', label: 'Live', icon: <Radio className="h-5 w-5" /> },
    { id: 'engine', label: 'Engine', icon: <Cpu className="h-5 w-5" /> },
    { id: 'settings', label: 'Settings', icon: <Settings className="h-5 w-5" /> },
  ];

  return (
    <nav
      aria-label="Primary navigation"
      className="grid grid-cols-5 border-t border-blue-500/25 bg-[#060b19]/95 px-2 py-2 backdrop-blur-xl"
    >
      {items.map((item) => {
        const isActive = active === item.id;
        return (
          <button
            key={item.id}
            type="button"
            onClick={() => onSelect(item.id)}
            className={`flex flex-col items-center gap-1 rounded-xl py-1 text-[10px] font-semibold transition-all ${
              isActive
                ? 'text-cyan-300 drop-shadow-[0_0_8px_rgba(0,229,255,0.65)]'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <span
              className={`flex h-7 w-10 items-center justify-center rounded-xl transition-all ${
                isActive ? 'bg-cyan-400/15 ring-1 ring-cyan-400/40' : ''
              }`}
            >
              {item.icon}
            </span>
            <span>{item.label}</span>
          </button>
        );
      })}
    </nav>
  );
}

export function ScreenHeader({
  title,
  onBack,
  right,
}: {
  title: string;
  onBack?: () => void;
  right?: React.ReactNode;
}) {
  return (
    <div className="flex items-center justify-between px-4 py-3 border-b border-blue-500/15 bg-[#060b19]/80 backdrop-blur-md">
      <div className="flex items-center gap-2 min-w-0">
        {onBack && (
          <button
            type="button"
            onClick={onBack}
            aria-label="Go back"
            className="flex h-8 w-8 items-center justify-center rounded-xl border border-blue-500/25 bg-slate-900/70 text-cyan-200 hover:border-cyan-400/60"
          >
            ‹
          </button>
        )}
        <h1 className="truncate text-[16px] font-extrabold tracking-tight text-white">{title}</h1>
      </div>
      <div className="flex items-center gap-2">{right}</div>
    </div>
  );
}

export function StatusPill({
  label,
  tone = 'cyan',
}: {
  label: string;
  tone?: 'cyan' | 'green' | 'amber' | 'violet' | 'red';
}) {
  const styles = {
    cyan: 'border-cyan-400/45 bg-cyan-500/15 text-cyan-200',
    green: 'border-emerald-400/45 bg-emerald-500/15 text-emerald-300',
    amber: 'border-amber-400/45 bg-amber-500/15 text-amber-200',
    violet: 'border-violet-400/45 bg-violet-500/15 text-violet-200',
    red: 'border-rose-400/45 bg-rose-500/15 text-rose-200',
  }[tone];

  return (
    <span className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wider ${styles}`}>
      <Activity className="h-2.5 w-2.5" />
      {label}
    </span>
  );
}
