import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Clock,
  FastForward,
  Pause,
  Play,
  RefreshCw,
  RotateCcw,
  Sparkles,
} from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import type { SimulationAction } from '../types/api';
import { ErrorBanner, LoadingState } from '../components/ui/Badges';
import { KpiCard, PageHeader } from '../components/ui/PagePrimitives';

export function SimulationPage() {
  const { bi, t, fmtDate, fmtNumber } = usePreferences();
  const queryClient = useQueryClient();
  const [seedInput, setSeedInput] = useState(42);
  const [lastActionMsg, setLastActionMsg] = useState<string | null>(null);

  const simQuery = useQuery({
    queryKey: ['simulation-status'],
    queryFn: api.getSimulationStatus,
    refetchInterval: 10_000,
  });

  const controlMutation = useMutation({
    mutationFn: api.controlSimulation,
    onSuccess: (status, vars) => {
      setLastActionMsg(
        bi(
          `فرمان ${vars.action} اجرا شد — ساعت شبیه‌سازی: ${fmtDate(status.simulatedTime)}`,
          `Action ${vars.action} executed — Simulated Time: ${fmtDate(status.simulatedTime)}`,
        ),
      );
      queryClient.invalidateQueries({ queryKey: ['simulation-status'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
      queryClient.invalidateQueries({ queryKey: ['alerts'] });
      queryClient.invalidateQueries({ queryKey: ['inventory'] });
    },
  });

  const runAction = (action: SimulationAction, extra?: { hours?: number; seed?: number }) => {
    setLastActionMsg(null);
    controlMutation.mutate({ action, ...extra });
  };

  if (simQuery.isLoading) return <LoadingState />;
  if (simQuery.isError || !simQuery.data) {
    return <ErrorBanner error={simQuery.error} onRetry={() => simQuery.refetch()} />;
  }

  const sim = simQuery.data;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.simulation}
        subtitle={bi(
          'مرکز کنترل موتور شبیه‌سازی و ساعت مصنوعی (ClockProvider) — جلو بردن زمان، تزریق بحران مشهد و بازنشانی دمو',
          'Simulation & ClockProvider control center — start, pause, advance +24h, inject Mashhad crisis, replay & reset',
        )}
        actions={
          <button
            type="button"
            onClick={() => simQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      {controlMutation.isError && <ErrorBanner error={controlMutation.error} />}

      {lastActionMsg && (
        <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3.5 text-xs text-emerald-200">
          {lastActionMsg}
        </div>
      )}

      {/* Telemetry KPIs */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <KpiCard
          label={bi('ساعت شبیه‌سازی فعلی', 'Simulated Clock')}
          value={fmtDate(sim.simulatedTime)}
          hint={sim.running ? bi('موتور در حال اجرا', 'Running') : bi('متوقف (Paused)', 'Paused')}
          icon={<Clock className="h-4 w-4" />}
          tone={sim.running ? 'emerald' : 'cyan'}
        />
        <KpiCard
          label={bi('بحران فعال', 'Active Crisis')}
          value={sim.activeCrisis || bi('ندارد (پایدار)', 'None (Nominal)')}
          icon={<AlertTriangle className="h-4 w-4" />}
          tone={sim.activeCrisis ? 'rose' : 'emerald'}
        />
        <KpiCard
          label={bi('پروفایل و بذر تصادفی', 'Profile & Seed')}
          value={`${sim.demoProfile} · #${sim.randomSeed}`}
          hint={`Speed: ${sim.speedMultiplier}x`}
          tone="indigo"
        />
        <KpiCard
          label={bi('تعداد تیک‌های شبیه‌سازی', 'Simulation Ticks')}
          value={fmtNumber(sim.tickCount, 0)}
          tone="amber"
        />
      </div>

      {/* Action Control Panels */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Clock Controls */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4">
          <h2 className="text-sm font-bold text-slate-100">
            {bi('کنترل زمان و حرکت شبیه‌سازی', 'Clock & Time Progression Controls')}
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('START')}
              className="inline-flex items-center justify-center gap-2 rounded-xl bg-emerald-500 px-4 py-3 text-xs font-bold text-slate-950 hover:bg-emerald-400 disabled:opacity-50 transition"
            >
              <Play className="h-4 w-4" />
              <span>{bi('شروع (Start)', 'Start')}</span>
            </button>
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('PAUSE')}
              className="inline-flex items-center justify-center gap-2 rounded-xl border border-amber-500/40 bg-amber-500/15 px-4 py-3 text-xs font-bold text-amber-200 hover:bg-amber-500/25 disabled:opacity-50 transition"
            >
              <Pause className="h-4 w-4" />
              <span>{bi('توقف (Pause)', 'Pause')}</span>
            </button>
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('ADVANCE_HOURS', { hours: 24 })}
              className="inline-flex items-center justify-center gap-2 rounded-xl border border-cyan-500/40 bg-cyan-500/15 px-4 py-3 text-xs font-bold text-cyan-200 hover:bg-cyan-500/25 disabled:opacity-50 transition"
            >
              <FastForward className="h-4 w-4" />
              <span>{bi('جلو بردن ۲۴+ ساعت', 'Advance +24h')}</span>
            </button>
          </div>
        </div>

        {/* Crisis Injection & Reset Controls */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4">
          <h2 className="text-sm font-bold text-slate-100">
            {bi('تزریق بحران، بازپخش و بازنشانی دمو', 'Crisis Injection, Replay & Deterministic Reset')}
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('TRIGGER_MASHHAD_CRISIS')}
              className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-rose-500 px-3 py-3 text-xs font-bold text-white hover:bg-rose-400 disabled:opacity-50 transition"
            >
              <AlertTriangle className="h-4 w-4" />
              <span>{bi('تزریق بحران مشهد', 'Trigger Mashhad Crisis')}</span>
            </button>
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('REPLAY_INCIDENT')}
              className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-indigo-500/40 bg-indigo-500/15 px-3 py-3 text-xs font-bold text-indigo-200 hover:bg-indigo-500/25 disabled:opacity-50 transition"
            >
              <Sparkles className="h-4 w-4" />
              <span>{bi('بازپخش حادثه', 'Replay Incident')}</span>
            </button>
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('RESET')}
              className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-slate-700 bg-slate-950 px-3 py-3 text-xs font-bold text-slate-200 hover:border-cyan-500/50 disabled:opacity-50 transition"
            >
              <RotateCcw className="h-4 w-4" />
              <span>{bi('بازنشانی (Reset)', 'Reset')}</span>
            </button>
          </div>

          {/* Reseed Row */}
          <div className="flex flex-wrap items-center gap-2 pt-2 border-t border-slate-800">
            <label className="text-xs text-slate-400">{bi('بذر تصادفی (Seed):', 'Random Seed:')}</label>
            <input
              type="number"
              value={seedInput}
              onChange={(e) => setSeedInput(Number(e.target.value))}
              className="w-28 rounded-xl border border-slate-700 bg-slate-950 px-3 py-1.5 text-xs text-slate-100 font-mono"
            />
            <button
              type="button"
              disabled={controlMutation.isPending}
              onClick={() => runAction('RESEED', { seed: seedInput })}
              className="rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-1.5 text-xs font-semibold text-cyan-300 hover:border-cyan-500/50 disabled:opacity-50"
            >
              {bi('بازتولید داده‌ها (Reseed)', 'Reseed Synthetic Data')}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
