import { useState } from 'react';
import { ArrowRight, Power } from 'lucide-react';
import { XBrandWordmark } from './XVisuals';

export function SplashView({ onEnter }: { onEnter: () => void }) {
  return (
    <div
      onClick={onEnter}
      className="mfx-ambient-bg relative flex min-h-full flex-col items-center justify-between px-6 py-12 text-center cursor-pointer overflow-hidden"
    >
      <img
        src="/assets/xengine/hero_xengine_bg.webp"
        alt=""
        className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-35"
      />
      <div className="h-4" />
      <div className="relative z-10 flex flex-col items-center gap-6">
        <div className="relative">
          <div className="absolute -inset-6 rounded-full bg-cyan-500/20 blur-2xl" />
          <img
            src="/assets/xengine/xengine_logo_3d.webp"
            alt="More FrameX 3D X Logo"
            className="relative h-36 w-36 rounded-[2rem] object-cover shadow-[0_0_42px_rgba(41,121,255,0.65)] ring-1 ring-cyan-300/50"
          />
        </div>
        <XBrandWordmark size="lg" />
        <div className="space-y-1 pt-2">
          <div className="text-[14px] font-bold tracking-wide text-white">X-Engine</div>
          <div className="text-[12px] text-cyan-200/80">Powered by You</div>
        </div>
      </div>

      <div className="relative z-10 flex flex-col items-center gap-3">
        <button
          type="button"
          onClick={(e) => {
            e.stopPropagation();
            onEnter();
          }}
          aria-label="Enter More FrameX"
          className="flex h-16 w-16 items-center justify-center rounded-full border-2 border-cyan-300/70 bg-cyan-500/15 text-cyan-200 shadow-[0_0_32px_rgba(0,229,255,0.55)] transition hover:scale-105"
        >
          <Power className="h-7 w-7" />
        </button>
        <span className="text-[10px] uppercase tracking-[0.22em] text-slate-400">Tap to Launch</span>
      </div>
    </div>
  );
}

const SLIDES = [
  {
    title: 'Advanced\nVideo Processing',
    subtitle: 'Experience next-level frame generation and enhancement.',
    image: '/assets/xengine/illust_enhancement_split.webp',
    badges: [],
    cta: 'Next',
  },
  {
    title: 'Frame Interpolation\n2× 3× 4×',
    subtitle: 'Generate smooth frames with genuine motion-compensated interpolation.',
    image: '/assets/xengine/illust_interpolation.webp',
    badges: ['2×', '3×', '4×'],
    cta: 'Next',
  },
  {
    title: 'Hardware-Powered\nEnhancement',
    subtitle: "Unlock your device's full GPU & CPU power — 100% offline.",
    image: '/assets/xengine/illust_gpu_cpu_core.webp',
    badges: [],
    cta: 'Get Started',
  },
];

export function OnboardingView({ onComplete }: { onComplete: () => void }) {
  const [step, setStep] = useState(0);
  const slide = SLIDES[step];

  return (
    <div className="mfx-ambient-bg relative flex min-h-full flex-col justify-between px-6 py-8 overflow-hidden">
      <img
        src="/assets/xengine/hero_xengine_bg.webp"
        alt=""
        className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-22"
      />
      <div className="relative z-10 flex justify-end">
        <button
          type="button"
          onClick={onComplete}
          className="rounded-lg px-2 py-1 text-[12px] font-semibold text-slate-300 hover:text-cyan-300"
        >
          Skip
        </button>
      </div>

      <div className="relative z-10 flex flex-col items-center text-center">
        <h2 className="whitespace-pre-line text-[26px] font-extrabold leading-tight tracking-tight text-white">
          {slide.title}
        </h2>
        <p className="mt-3 max-w-[270px] text-[13px] leading-relaxed text-slate-300">
          {slide.subtitle}
        </p>

        <div className="relative mt-7 w-full overflow-hidden rounded-3xl border border-cyan-400/35 shadow-[0_0_32px_rgba(41,121,255,0.3)]">
          <img src={slide.image} alt={slide.title} className="h-52 w-full object-cover" />
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-[#040712]/70 via-transparent to-transparent" />
        </div>

        {slide.badges.length > 0 && (
          <div className="mt-5 flex items-center justify-center gap-4">
            {slide.badges.map((b) => (
              <span
                key={b}
                className="flex h-11 w-14 items-center justify-center rounded-xl border border-cyan-300/50 bg-[#0d1935]/90 text-[16px] font-extrabold italic text-white shadow-[0_0_16px_rgba(0,229,255,0.35)]"
              >
                {b}
              </span>
            ))}
          </div>
        )}
      </div>

      <div className="relative z-10 flex flex-col items-center gap-5">
        <div className="flex items-center gap-2">
          {SLIDES.map((_, i) => (
            <span
              key={i}
              className={`h-2 rounded-full transition-all ${
                i === step ? 'w-6 bg-cyan-300 shadow-[0_0_10px_rgba(0,229,255,0.8)]' : 'w-2 bg-slate-600'
              }`}
            />
          ))}
        </div>
        <button
          type="button"
          onClick={() => (step < SLIDES.length - 1 ? setStep(step + 1) : onComplete())}
          className="mfx-cta flex w-full items-center justify-center gap-2 rounded-full py-3.5 text-[15px] font-bold text-white transition"
        >
          <span>{slide.cta}</span>
          <ArrowRight className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
