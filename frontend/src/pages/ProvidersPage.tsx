import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Cpu, RefreshCw, ShieldCheck, Sliders, XCircle } from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, OperatingProfileBadge } from '../components/ui/Badges';
import { PageHeader } from '../components/ui/PagePrimitives';

export function ProvidersPage() {
  const { isAdmin } = useAuth();
  const { bi, t } = usePreferences();
  const queryClient = useQueryClient();

  const [operatingProfile, setOperatingProfile] = useState('DEMO');
  const [llmProvider, setLlmProvider] = useState('mock');
  const [llmModel, setLlmModel] = useState('deterministic-mock-v1');
  const [forecastProvider, setForecastProvider] = useState('lightgbm');
  const [optimizationProvider, setOptimizationProvider] = useState('ortools');
  const [switchSuccess, setSwitchSuccess] = useState<string | null>(null);

  const providersQuery = useQuery({
    queryKey: ['providers'],
    queryFn: api.getProviders,
  });

  useEffect(() => {
    if (providersQuery.data) {
      setOperatingProfile(providersQuery.data.operatingProfile || 'DEMO');
      const llm = providersQuery.data.providers.find((p) => p.port.toLowerCase().includes('llm'));
      const fc = providersQuery.data.providers.find((p) =>
        p.port.toLowerCase().includes('forecast'),
      );
      const opt = providersQuery.data.providers.find((p) =>
        p.port.toLowerCase().includes('optim'),
      );
      if (llm) setLlmProvider(llm.activeProviderId);
      if (fc) setForecastProvider(fc.activeProviderId);
      if (opt) setOptimizationProvider(opt.activeProviderId);
    }
  }, [providersQuery.data]);

  const switchMutation = useMutation({
    mutationFn: api.switchProviders,
    onSuccess: (updated) => {
      setSwitchSuccess(
        bi(
          `پروفایل فعال سامانه با موفقیت به ${updated.operatingProfile} تغییر یافت.`,
          `Active operating profile switched to ${updated.operatingProfile}.`,
        ),
      );
      queryClient.invalidateQueries({ queryKey: ['providers'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
  });

  const applyProfilePreset = (profile: 'DEMO' | 'LOCAL-AI' | 'TEST') => {
    setOperatingProfile(profile);
    if (profile === 'LOCAL-AI') {
      setLlmProvider('ollama');
      setLlmModel('qwen2.5:7b');
    } else if (profile === 'TEST') {
      setLlmProvider('mock');
      setLlmModel('deterministic-test-v1');
    } else {
      setLlmProvider('mock');
      setLlmModel('deterministic-mock-v1');
    }
  };

  if (providersQuery.isLoading) return <LoadingState />;
  if (providersQuery.isError || !providersQuery.data) {
    return <ErrorBanner error={providersQuery.error} onRetry={() => providersQuery.refetch()} />;
  }

  const report = providersQuery.data;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.providers}
        subtitle={bi(
          'کنسول مدیریت سرویس‌های قابل تعویض (Pluggable Providers)، سلامت پورت‌ها و تضمین حاکمیت آفلاین بدون شبکه خارجی',
          'Pluggable providers health console, offline sovereignty posture & runtime profile switcher (DEMO / LOCAL-AI / TEST)',
        )}
        badge={
          <OperatingProfileBadge
            profile={report.operatingProfile}
            llmProvider={llmProvider}
            llmModel={llmModel}
            deterministicMock={report.operatingProfile !== 'LOCAL-AI'}
            testId="providers-profile-badge"
          />
        }
        actions={
          <button
            type="button"
            onClick={() => providersQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      {/* Sovereign Security Posture Banner */}
      <div className="rounded-2xl border border-emerald-500/35 bg-emerald-950/20 p-4 flex flex-wrap items-center justify-between gap-4 text-xs">
        <div className="flex items-center gap-3">
          <ShieldCheck className="h-5 w-5 text-emerald-400 shrink-0" />
          <div>
            <div className="font-bold text-emerald-200">
              {report.allowExternalNetwork
                ? bi('شبکه خارجی مجاز است (با فهرست سفید)', 'External Network Allowed (Allowlisted)')
                : bi(
                    'حالت حاکمیت کاملاً آفلاین فعال است (ALLOW_EXTERNAL_NETWORK=false)',
                    '100% Air-Gapped Sovereign Mode Active (ALLOW_EXTERNAL_NETWORK=false)',
                  )}
            </div>
            <div className="text-slate-400 font-mono mt-0.5">
              Outbound Allowlist: {(report.outboundAllowlist || []).join(', ') || 'localhost only'}
            </div>
          </div>
        </div>
      </div>

      {switchSuccess && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3.5 text-xs text-emerald-200">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{switchSuccess}</span>
        </div>
      )}

      {switchMutation.isError && <ErrorBanner error={switchMutation.error} />}

      {/* Provider Ports Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        {report.providers.map((p) => (
          <div
            key={p.port}
            className="rounded-2xl border border-slate-800 bg-slate-900/80 p-4 space-y-2.5 text-xs"
          >
            <div className="flex items-center justify-between gap-2">
              <span className="font-mono font-bold text-cyan-300 flex items-center gap-1.5">
                <Cpu className="h-3.5 w-3.5" />
                {p.port}
              </span>
              {p.healthy ? (
                <span className="inline-flex items-center gap-1 rounded-full border border-emerald-500/40 bg-emerald-500/15 px-2 py-0.5 text-[10px] font-bold text-emerald-300">
                  <CheckCircle2 className="h-3 w-3" /> HEALTHY
                </span>
              ) : (
                <span className="inline-flex items-center gap-1 rounded-full border border-rose-500/40 bg-rose-500/15 px-2 py-0.5 text-[10px] font-bold text-rose-300">
                  <XCircle className="h-3 w-3" /> UNHEALTHY
                </span>
              )}
            </div>

            <div className="text-sm font-bold text-slate-100">{p.activeProviderId}</div>

            <div className="flex flex-wrap gap-1.5">
              {p.deterministicMock && (
                <span className="rounded bg-cyan-500/15 px-1.5 py-0.5 text-[10px] text-cyan-300">
                  Deterministic Mock
                </span>
              )}
              <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] text-slate-300">
                {p.externalNetworkRequired
                  ? bi('نیازمند شبکه خارجی', 'External Network')
                  : bi('۱۰۰٪ محلی و آفلاین', '100% Local Offline')}
              </span>
            </div>

            {p.availableOptions?.length > 0 && (
              <div className="text-[11px] text-slate-400 pt-1 border-t border-slate-800/80">
                {bi('گزینه‌های موجود:', 'Options:')}{' '}
                <span className="font-mono text-slate-300">{p.availableOptions.join(', ')}</span>
              </div>
            )}
          </div>
        ))}
      </div>

      {/* Runtime Profile & Provider Switcher */}
      <form
        className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4"
        onSubmit={(e) => {
          e.preventDefault();
          setSwitchSuccess(null);
          switchMutation.mutate({
            operatingProfile,
            llmProvider,
            llmModel,
            forecastProvider,
            optimizationProvider,
          });
        }}
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <Sliders className="h-4 w-4 text-cyan-400" />
            <h2 className="text-sm font-bold text-slate-100">
              {bi('تغییر پروفایل عملیاتی و Providerها در زمان اجرا', 'Runtime Profile & Provider Switcher')}
            </h2>
          </div>

          <div className="flex items-center gap-2">
            {(['DEMO', 'LOCAL-AI', 'TEST'] as const).map((prof) => (
              <button
                key={prof}
                type="button"
                onClick={() => applyProfilePreset(prof)}
                className={`rounded-xl border px-3 py-1.5 text-xs font-bold transition ${
                  operatingProfile === prof
                    ? 'border-cyan-400 bg-cyan-500/20 text-cyan-200'
                    : 'border-slate-700 bg-slate-950 text-slate-300 hover:border-slate-600'
                }`}
              >
                {prof}
              </button>
            ))}
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 text-xs">
          <div>
            <label className="block font-semibold text-slate-300 mb-1">LLM Provider</label>
            <input
              type="text"
              value={llmProvider}
              onChange={(e) => setLlmProvider(e.target.value)}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100 font-mono"
            />
          </div>
          <div>
            <label className="block font-semibold text-slate-300 mb-1">LLM Model</label>
            <input
              type="text"
              value={llmModel}
              onChange={(e) => setLlmModel(e.target.value)}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100 font-mono"
            />
          </div>
          <div>
            <label className="block font-semibold text-slate-300 mb-1">Forecast Provider</label>
            <input
              type="text"
              value={forecastProvider}
              onChange={(e) => setForecastProvider(e.target.value)}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100 font-mono"
            />
          </div>
          <div>
            <label className="block font-semibold text-slate-300 mb-1">Optimization Provider</label>
            <input
              type="text"
              value={optimizationProvider}
              onChange={(e) => setOptimizationProvider(e.target.value)}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100 font-mono"
            />
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 pt-2">
          {!isAdmin ? (
            <span className="text-xs text-amber-300">
              {bi(
                'تغییر Providerها در زمان اجرا نیازمند نقش ADMIN است (از منوی کناری به admin سوئیچ کنید).',
                'Switching runtime providers requires ADMIN role (switch to admin in the sidebar).',
              )}
            </span>
          ) : (
            <span className="text-xs text-emerald-300">
              {bi('دسترسی ADMIN فعال است.', 'ADMIN privileges verified.')}
            </span>
          )}

          <button
            type="submit"
            disabled={!isAdmin || switchMutation.isPending}
            className="rounded-xl bg-cyan-500 px-5 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-40 transition"
          >
            {switchMutation.isPending
              ? bi('در حال اعمال...', 'Applying...')
              : bi('اعمال تغییرات پروفایل', 'Apply Provider Switch')}
          </button>
        </div>
      </form>
    </div>
  );
}
