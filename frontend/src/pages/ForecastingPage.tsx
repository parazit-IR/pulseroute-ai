import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  BarChart3,
  CheckCircle2,
  Cpu,
  RefreshCw,
  Sparkles,
  TrendingUp,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, RiskBadge } from '../components/ui/Badges';
import { EmptyState, KpiCard, PageHeader } from '../components/ui/PagePrimitives';

export function ForecastingPage() {
  const { bi, lang, t, fmtNumber, fmtPct, fmtDate } = usePreferences();
  const queryClient = useQueryClient();

  const [warehouseCode, setWarehouseCode] = useState('MSH');
  const [productSku, setProductSku] = useState('');
  const [retrainMsg, setRetrainMsg] = useState<string | null>(null);

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const forecastQuery = useQuery({
    queryKey: ['forecasts', { warehouseCode, productSku }],
    queryFn: () =>
      api.getForecasts({
        warehouseCode: warehouseCode || undefined,
        productSku: productSku.trim() || undefined,
      }),
  });

  const trainMutation = useMutation({
    mutationFn: () =>
      api.trainForecasts({
        warehouseCode: warehouseCode || undefined,
        productSku: productSku.trim() || undefined,
      }),
    onSuccess: () => {
      setRetrainMsg(
        bi(
          'مدل LightGBM با موفقیت بازآموزی شد و معیارهای دقت بروزرسانی گردید.',
          'LightGBM model retrained successfully and evaluation metrics refreshed.',
        ),
      );
      queryClient.invalidateQueries({ queryKey: ['forecasts'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
  });

  const data = forecastQuery.data;
  const evalMetrics = data?.evaluation;
  const items = data?.items || [];

  const chartData = items.slice(0, 12).map((item) => ({
    name: `${item.warehouseCode}-${item.productSku} (${item.horizonLabel})`,
    predicted: Math.round(item.predictedDemandCartons),
    lower: Math.round(item.lowerBoundCartons),
    upper: Math.round(item.upperBoundCartons),
  }));

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.forecasting}
        subtitle={bi(
          'پیش‌بینی تقاضای ۲۴ ساعته، ۷ روزه و ۳۰ روزه با موتور LightGBM و مقایسه با خط مبنای فصلی (Seasonal Baseline)',
          '24h / 7d / 30d demand forecasting powered by LightGBM vs Seasonal Baseline with confidence intervals',
        )}
        badge={
          data ? (
            <span className="inline-flex items-center gap-1.5 rounded-lg border border-indigo-500/40 bg-indigo-500/15 px-2.5 py-1 text-xs font-semibold text-indigo-200">
              <Cpu className="h-3.5 w-3.5" />
              {data.activeProvider} · {data.modelVersion}
            </span>
          ) : undefined
        }
        actions={
          <>
            <button
              type="button"
              disabled={trainMutation.isPending}
              onClick={() => {
                setRetrainMsg(null);
                trainMutation.mutate();
              }}
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-50 transition"
            >
              <Sparkles className={`h-3.5 w-3.5 ${trainMutation.isPending ? 'animate-spin' : ''}`} />
              <span>
                {trainMutation.isPending
                  ? bi('در حال بازآموزی مدل...', 'Retraining LightGBM...')
                  : bi('بازآموزی مدل (Retrain)', 'Retrain Model')}
              </span>
            </button>
            <button
              type="button"
              onClick={() => forecastQuery.refetch()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>{t.refresh}</span>
            </button>
          </>
        }
      />

      {/* Filters */}
      <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-slate-800 bg-slate-900/75 p-4">
        <select
          value={warehouseCode}
          onChange={(e) => setWarehouseCode(e.target.value)}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          <option value="">{t.allWarehouses}</option>
          {(warehousesQuery.data || []).map((w) => (
            <option key={w.code} value={w.code}>
              {w.code} — {bi(w.nameFa, w.nameEn)}
            </option>
          ))}
        </select>

        <input
          type="text"
          value={productSku}
          onChange={(e) => setProductSku(e.target.value)}
          placeholder={bi('فیلتر SKU (مثلاً PRD-001)...', 'Filter by SKU (e.g., PRD-001)...')}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
        />

        {evalMetrics?.outperformsBaseline && (
          <span className="ms-auto inline-flex items-center gap-1.5 rounded-full border border-emerald-500/40 bg-emerald-500/15 px-3 py-1 text-xs font-bold text-emerald-300">
            <CheckCircle2 className="h-3.5 w-3.5" />
            {bi('برتر از خط مبنای فصلی (Outperforms Baseline)', 'Outperforms Seasonal Baseline')}
          </span>
        )}
      </div>

      {retrainMsg && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3 text-xs text-emerald-200">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{retrainMsg}</span>
        </div>
      )}

      {trainMutation.isError && <ErrorBanner error={trainMutation.error} />}

      {forecastQuery.isLoading ? (
        <LoadingState />
      ) : forecastQuery.isError ? (
        <ErrorBanner error={forecastQuery.error} onRetry={() => forecastQuery.refetch()} />
      ) : (
        <>
          {/* Evaluation Metrics Comparison */}
          {evalMetrics && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <KpiCard
                label="LightGBM MAE"
                value={fmtNumber(evalMetrics.mae, 2)}
                hint={`${bi('خط مبنا:', 'Baseline:')} ${fmtNumber(evalMetrics.baselineMae, 2)}`}
                icon={<BarChart3 className="h-4 w-4" />}
                tone="emerald"
              />
              <KpiCard
                label="LightGBM RMSE"
                value={fmtNumber(evalMetrics.rmse, 2)}
                hint={`${bi('خط مبنا:', 'Baseline:')} ${fmtNumber(evalMetrics.baselineRmse, 2)}`}
                icon={<TrendingUp className="h-4 w-4" />}
                tone="cyan"
              />
              <KpiCard
                label="LightGBM WAPE"
                value={fmtPct(evalMetrics.wape, 2)}
                hint={`${bi('خط مبنا:', 'Baseline:')} ${fmtPct(evalMetrics.baselineWape, 2)}`}
                tone="indigo"
              />
              <KpiCard
                label={bi('آخرین آموزش مدل', 'Last Trained')}
                value={fmtDate(evalMetrics.trainedAt)}
                hint={
                  evalMetrics.degradationDetected
                    ? bi('هشدار افت دقت شناسایی شد', 'Degradation alert detected')
                    : bi('عملکرد مدل پایدار و معتبر', 'Model telemetry nominal')
                }
                tone={evalMetrics.degradationDetected ? 'rose' : 'emerald'}
              />
            </div>
          )}

          {/* Confidence Bounds Chart */}
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 p-5">
            <h2 className="text-sm font-bold text-slate-100 mb-1">
              {bi('نمودار پیش‌بینی تقاضا با بازه اطمینان', 'Demand Forecast with Confidence Bounds')}
            </h2>
            <p className="text-xs text-slate-400 mb-4">
              {bi(
                'مقدار پیش‌بینی‌شده در کنار حد پایین (Lower) و حد بالا (Upper) بر حسب کارتن',
                'Predicted cartons alongside lower and upper prediction intervals',
              )}
            </p>
            {chartData.length === 0 ? (
              <EmptyState message={bi('پیش‌بینی برای نمایش وجود ندارد.', 'No forecast items to plot.')} />
            ) : (
              <div className="h-72 w-full" dir="ltr">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={chartData} margin={{ top: 8, right: 12, left: 0, bottom: 4 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#1e293b" />
                    <XAxis dataKey="name" tick={{ fill: '#94a3b8', fontSize: 10 }} />
                    <YAxis tick={{ fill: '#94a3b8', fontSize: 11 }} />
                    <Tooltip
                      contentStyle={{
                        backgroundColor: '#0f172a',
                        borderColor: '#334155',
                        borderRadius: '12px',
                        color: '#f1f5f9',
                        fontSize: '12px',
                      }}
                    />
                    <Legend wrapperStyle={{ fontSize: '12px' }} />
                    <Area
                      type="monotone"
                      dataKey="upper"
                      name={lang === 'fa' ? 'حد بالا' : 'Upper Bound'}
                      stroke="#38bdf8"
                      fill="#38bdf8"
                      fillOpacity={0.12}
                    />
                    <Area
                      type="monotone"
                      dataKey="predicted"
                      name={lang === 'fa' ? 'تقاضای پیش‌بینی' : 'Predicted Demand'}
                      stroke="#10b981"
                      fill="#10b981"
                      fillOpacity={0.28}
                      strokeWidth={2.5}
                    />
                    <Area
                      type="monotone"
                      dataKey="lower"
                      name={lang === 'fa' ? 'حد پایین' : 'Lower Bound'}
                      stroke="#f59e0b"
                      fill="#f59e0b"
                      fillOpacity={0.08}
                    />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>

          {/* Predictions Table */}
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-xs text-start">
                <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="px-4 py-3 text-start font-semibold">{bi('انبار / کالا', 'Hub / SKU')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('افق زمانی', 'Horizon')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('پیش‌بینی تقاضا', 'Predicted')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('بازه اطمینان', 'Confidence Band')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('کمبود محتمل', 'Proj. Shortage')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('امتیاز ریسک', 'Risk Score')}</th>
                    <th className="px-4 py-3 text-start font-semibold">{bi('سطح ریسک', 'Risk Level')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {items.map((f, idx) => (
                    <tr key={`${f.warehouseCode}-${f.productSku}-${f.horizonDays}-${idx}`} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3 font-mono font-semibold text-cyan-300">
                        {f.warehouseCode} · {f.productSku}
                      </td>
                      <td className="px-3 py-3 font-semibold text-slate-200">{f.horizonLabel}</td>
                      <td className="px-3 py-3 tabular-nums font-bold text-emerald-300">
                        {fmtNumber(f.predictedDemandCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-400">
                        {fmtNumber(f.lowerBoundCartons, 0)} — {fmtNumber(f.upperBoundCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums font-bold text-rose-300">
                        {f.projectedShortageCartons > 0
                          ? fmtNumber(f.projectedShortageCartons, 0)
                          : '—'}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-amber-300">
                        {fmtNumber(f.stockoutRiskScore, 1)}
                      </td>
                      <td className="px-4 py-3">
                        <RiskBadge level={f.stockoutRiskLevel} />
                      </td>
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
