import React from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { GitCompare, RefreshCw } from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, SolverStatusBadge } from '../components/ui/Badges';
import { EmptyState, PageHeader } from '../components/ui/PagePrimitives';

export function ScenariosPage() {
  const { bi, lang, t, fmtCartons, fmtCurrency, fmtDate } = usePreferences();

  const scenariosQuery = useQuery({
    queryKey: ['scenarios'],
    queryFn: api.getScenarios,
  });

  const scenarios = scenariosQuery.data || [];

  const chartData = scenarios.slice(0, 10).map((s) => ({
    code: s.scenarioCode,
    cost: s.totalCostToman,
    savings: s.savingsToman ?? s.estimatedSavingsToman ?? 0,
  }));

  return (
    <div className="space-y-6">
      <PageHeader
        title={bi('سناریوهای بهینه‌سازی ذخیره‌شده', 'Persisted Optimization Scenarios')}
        subtitle={bi(
          'مقایسه هزینه کل و صرفه‌جویی تمامی سناریوهای حل‌شده توسط OR-Tools',
          'Historical comparison of total cost vs net savings across persisted OR-Tools scenarios',
        )}
        actions={
          <>
            <Link
              to="/optimization"
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400"
            >
              <GitCompare className="h-3.5 w-3.5" />
              <span>{bi('اجرای سناریوی جدید', 'New Optimization')}</span>
            </Link>
            <button
              type="button"
              onClick={() => scenariosQuery.refetch()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>{t.refresh}</span>
            </button>
          </>
        }
      />

      {scenariosQuery.isLoading ? (
        <LoadingState />
      ) : scenariosQuery.isError ? (
        <ErrorBanner error={scenariosQuery.error} onRetry={() => scenariosQuery.refetch()} />
      ) : scenarios.length === 0 ? (
        <EmptyState message={bi('هنوز سناریویی ذخیره نشده است.', 'No scenarios saved yet.')} />
      ) : (
        <>
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 p-5">
            <h2 className="text-sm font-bold text-slate-100 mb-4">
              {bi('مقایسه هزینه و صرفه‌جویی سناریوها (تومان)', 'Scenario Cost vs Savings Comparison')}
            </h2>
            <div className="h-72 w-full" dir="ltr">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={chartData} margin={{ top: 8, right: 12, left: 8, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#1e293b" />
                  <XAxis dataKey="code" tick={{ fill: '#94a3b8', fontSize: 11 }} />
                  <YAxis tick={{ fill: '#94a3b8', fontSize: 11 }} />
                  <Tooltip
                    formatter={(v: unknown) =>
                      typeof v === 'number' ? fmtCurrency(v) : String(v)
                    }
                    contentStyle={{
                      backgroundColor: '#0f172a',
                      borderColor: '#334155',
                      borderRadius: '12px',
                      color: '#f1f5f9',
                      fontSize: '12px',
                    }}
                  />
                  <Legend wrapperStyle={{ fontSize: '12px' }} />
                  <Bar
                    dataKey="cost"
                    name={lang === 'fa' ? 'هزینه کل' : 'Total Cost'}
                    fill="#f59e0b"
                    radius={[6, 6, 0, 0]}
                  />
                  <Bar
                    dataKey="savings"
                    name={lang === 'fa' ? 'صرفه‌جویی' : 'Savings'}
                    fill="#10b981"
                    radius={[6, 6, 0, 0]}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-xs text-start">
                <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="px-4 py-3 text-start font-semibold">{bi('کد سناریو', 'Code')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('نام / هدف', 'Name / Objective')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('مقصد / کالا', 'Dest / SKU')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('انتقال', 'Transferred')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('هزینه کل', 'Total Cost')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('صرفه‌جویی', 'Savings')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('وضعیت حل‌کننده', 'Solver')}</th>
                    <th className="px-4 py-3 text-start font-semibold">{bi('تاریخ', 'Created')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {scenarios.map((s) => (
                    <tr key={s.scenarioCode} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3 font-mono font-bold text-cyan-300">
                        {s.scenarioCode}
                      </td>
                      <td className="px-3 py-3 text-slate-100 font-semibold">
                        {bi(s.nameFa, s.nameEn) || s.scenarioName || s.objectiveType || '—'}
                      </td>
                      <td className="px-3 py-3 font-mono text-slate-300">
                        {s.destinationWarehouseCode || '—'} · {s.productSku || '—'}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-200">
                        {fmtCartons(s.totalTransferredCartons ?? s.totalTransferCartons ?? 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums font-semibold text-amber-300">
                        {fmtCurrency(s.totalCostToman)}
                      </td>
                      <td className="px-3 py-3 tabular-nums font-semibold text-emerald-300">
                        {fmtCurrency(s.savingsToman ?? s.estimatedSavingsToman ?? 0)}
                      </td>
                      <td className="px-3 py-3">
                        <SolverStatusBadge
                          solverStatus={s.solverStatus}
                          provenOptimal={s.provenOptimal}
                        />
                      </td>
                      <td className="px-4 py-3 text-slate-400">{fmtDate(s.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
