import React from 'react';
import {
  ANDROID_REPO_FILES,
  COMPATIBILITY_MATRIX,
  GITHUB_CI_SUMMARY,
} from '../data/androidRepoCatalog';
import { APP_ID, APP_VERSION, COMPANY_NAME } from '../utils/appLogic';

export function AboutView() {
  return (
    <div className="space-y-8">
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-6 space-y-3">
        <p className="text-xs font-medium text-sky-700 dark:text-sky-400">
          {COMPANY_NAME} · Native Android & Web Companion
        </p>
        <h2 className="text-2xl font-semibold tracking-tight text-slate-900 dark:text-slate-100">
          More FrameX v{APP_VERSION}
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-400 max-w-3xl leading-relaxed">
          Built around real pixel-processing algorithms, transparent hardware diagnostics, and conservative stability limits for the <strong className="font-medium text-slate-800 dark:text-slate-200">Xiaomi Redmi Y1</strong> (Snapdragon 435, Adreno 505, 4 GB RAM, Android 12 custom ROM).
        </p>
        <dl className="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-4 border-t border-slate-100 dark:border-slate-800/70 text-xs">
          <div>
            <dt className="text-slate-500 dark:text-slate-400">Application ID</dt>
            <dd className="font-mono mt-1 text-slate-900 dark:text-slate-100">{APP_ID}</dd>
          </div>
          <div>
            <dt className="text-slate-500 dark:text-slate-400">Target Android SDK</dt>
            <dd className="font-mono mt-1 text-slate-900 dark:text-slate-100">API 26 (8.0) – API 35</dd>
          </div>
          <div>
            <dt className="text-slate-500 dark:text-slate-400">APK Build Status (This Sandbox)</dt>
            <dd className="mt-1 font-medium text-amber-700 dark:text-amber-400">
              Source ready — build via GitHub Actions
            </dd>
          </div>
        </dl>
      </section>

      {/* Capability matrix */}
      <section className="space-y-3">
        <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          Honest Capability & Compatibility Matrix
        </h3>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 dark:border-slate-800 text-slate-500 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3 font-medium">Capability</th>
                <th className="px-4 py-3 font-medium">Web Workbench</th>
                <th className="px-4 py-3 font-medium">Native Android APK</th>
                <th className="px-4 py-3 font-medium">Redmi Y1 Notes</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
              {COMPATIBILITY_MATRIX.map((row) => (
                <tr key={row.feature}>
                  <td className="px-4 py-3 font-medium text-slate-900 dark:text-slate-100">
                    {row.feature}
                  </td>
                  <td className="px-4 py-3 text-slate-600 dark:text-slate-400">{row.web}</td>
                  <td className="px-4 py-3 text-slate-700 dark:text-slate-300">{row.android}</td>
                  <td className="px-4 py-3 text-slate-600 dark:text-slate-400">{row.redmiY1}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* GitHub Actions build instructions */}
      <section className="rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822] p-5 space-y-3">
        <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          GitHub Actions APK Build Pipeline
        </h3>
        <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
          Push the contents of <code className="font-mono text-slate-800 dark:text-slate-200">android-app/</code> as a standalone repository (or copy its <code className="font-mono">.github/workflows/android-build.yml</code> to your repository root). Every push executes:
        </p>
        <ol className="list-decimal pl-5 space-y-1.5 text-xs text-slate-700 dark:text-slate-300">
          {GITHUB_CI_SUMMARY.map((step) => (
            <li key={step}>{step}</li>
          ))}
        </ol>
      </section>

      {/* Native Android Repository Files */}
      <section className="space-y-3">
        <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
          Included Native Android Repository (<code className="font-mono text-sm">android-app/</code>)
        </h3>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#111822]">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 dark:border-slate-800 text-slate-500 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3 font-medium">File Path</th>
                <th className="px-4 py-3 font-medium">Module</th>
                <th className="px-4 py-3 font-medium">Responsibility</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800/70">
              {ANDROID_REPO_FILES.map((file) => (
                <tr key={file.path}>
                  <td className="px-4 py-2.5 font-mono text-[11px] text-slate-800 dark:text-slate-200 whitespace-nowrap">
                    {file.path}
                  </td>
                  <td className="px-4 py-2.5 text-slate-600 dark:text-slate-400 whitespace-nowrap">
                    {file.module}
                  </td>
                  <td className="px-4 py-2.5 text-slate-600 dark:text-slate-400 min-w-[260px]">
                    {file.responsibility}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
