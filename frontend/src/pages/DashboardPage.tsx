import React from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  BarChart3,
  Boxes,
  CheckSquare,
  GitCompare,
  RefreshCw,
  ShieldAlert,
  TrendingUp,
  Truck,
  Warehouse,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import {
  ErrorBanner,
  LoadingState,
  OperatingProfileBadge,
  RiskBadge,
} from '../components/ui/Badges';
import { EmptyState, KpiCard, PageHeader } from '../components/ui/PagePrimitives';

export function DashboardPage() {
  const { bi, lang, t, fmtCurrency, fmtNumber, fmtPct, fmtDate } = usePreferences();

  const summaryQuery = useQuery({
    queryKey: ['dashboard-summary'],
    queryFn: api.getDashboardSummary,
    refetchInterval: 30_000,
  });

  const activePoliciesQuery = useQuery({
    queryKey: ['active-policies'],
    queryFn: api.getActivePolicies,
    refetchInterval: 30_000,
  });

  if (summaryQuery.isLoading) {
    return <LoadingState />;
  }

  if (summaryQuery.isError || !summaryQuery.data) {
    return <ErrorBanner error={summaryQuery.error} onRetry={() => summaryQuery.refetch()} />;
  }

  const data = summaryQuery.data;
  const kpis = data.kpis;

  const mandatoryWarehousePolicies = (activePoliciesQuery.data || []).filter(
    (p) =>
      (p.status || '').toUpperCase() === 'ACTIVE' &&
      (p.priority || '').toUpperCase() === 'MANDATORY' &&
      Array.isArray(p.warehouseCodes) &&
      p.warehouseCodes.length > 0,
  );

  const invDemandChartData = (data.inventoryVsDemandSeries || []).map((pt) => ({
    name: bi(pt.labelFa, pt.label),
    available: pt.availableCartons,
    demand: pt.predictedDemandCartons,
    safety: pt.safetyStockCartons,
  }));

  const costTrendData = (data.transportCostTrends || []).map((pt) => ({
    date: pt.date,
    cost: pt.costToman,
    shipments: pt.shipmentsCount,
    anomalies: pt.anomalyCount,
  }));

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.dashboard}
        subtitle={bi(
          'نمای کلان عملیاتی شبکه توزیع پارسیان پخش — پایش لحظه‌ای موجودی، ناوگان، پیش‌بینی تقاضا و کارتابل تأیید',
          'Executive telemetry across Parsian Pakhsh FMCG distribution hubs — live inventory, fleet, forecasting & HITL approvals',
        )}
        badge={
          <OperatingProfileBadge
            profile={data.operatingProfile}
            llmProvider={data.llmProvider}
            llmModel={data.llmModel}
            deterministicMock={data.deterministicMockLlm}
            testId="dashboard-profile-badge"
          />
        }
        actions={
          <>
            <Link
              to="/optimization"
              className="inline-flex items-center gap-1.5 rounded-xl bg-amber-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-amber-400 transition"
            >
              <GitCompare className="h-4 w-4" />
              <span>{bi('بهینه‌سازی بحران مشهد', 'Mashhad Crisis Optimization')}</span>
            </Link>
            <Link
              to="/approvals"
              className="inline-flex items-center gap-1.5 rounded-xl border border-cyan-500/40 bg-cyan-500/15 px-3.5 py-2 text-xs font-semibold text-cyan-200 hover:bg-cyan-500/25 transition"
            >
              <CheckSquare className="h-4 w-4" />
              <span>
                {bi('کارتابل تأیید', 'Approvals')} ({fmtNumber(kpis.pendingApprovals, 0)})
              </span>
            </Link>
            <button
              type="button"
              onClick={() => summaryQuery.refetch()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs font-medium text-slate-200 hover:border-cyan-500/50 transition"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${summaryQuery.isFetching ? 'animate-spin' : ''}`} />
              <span>{t.refresh}</span>
            </button>
          </>
        }
      />

      {/* Dynamic Active Mandatory Policy Restrictions Banner */}
      {mandatoryWarehousePolicies.length > 0 && (
        <div
          role="alert"
          data-testid="active-policy-warning-banner"
          className="rounded-2xl border border-amber-500/45 bg-amber-950/25 p-4 flex flex-wrap items-center justify-between gap-4"
        >
          <div className="flex items-start gap-3">
            <div className="rounded-xl bg-amber-500/20 p-2 text-amber-400">
              <ShieldAlert className="h-5 w-5" />
            </div>
            <div className="space-y-1.5">
              <div className="text-sm font-bold text-amber-200">
                {bi(
                  'محدودیت‌های اجباری فعال قوانین سازمانی بر انبارها',
                  'Active Mandatory Organizational Warehouse Restrictions',
                )}
              </div>
              <div className="flex flex-wrap gap-2 text-xs">
                {mandatoryWarehousePolicies.map((pol) => (
                  <div
                    key={pol.policyCode}
                    className="inline-flex flex-wrap items-center gap-1.5 rounded-lg border border-amber-500/35 bg-slate-950/70 px-2.5 py-1 text-amber-100"
                  >
                    <span className="font-mono font-bold text-cyan-300">{pol.policyCode}</span>
                    <span className="text-slate-400">v{pol.policyVersion ?? 1}</span>
                    <span className="text-slate-500">—</span>
                    <span className="text-slate-300">
                      {bi('انبارهای مشمول:', 'Warehouses:')}
                    </span>
                    {pol.warehouseCodes.map((wh) => (
                      <span
                        key={wh}
                        className="rounded border border-rose-500/40 bg-rose-500/15 px-1.5 py-0.5 font-mono text-[10px] font-bold text-rose-200"
                      >
                        {wh}
                      </span>
                    ))}
                  </div>
                ))}
              </div>
            </div>
          </div>
          <Link
            to="/knowledge"
            className="inline-flex items-center gap-1 rounded-xl border border-amber-400/40 bg-amber-500/15 px-3.5 py-2 text-xs font-semibold text-amber-100 hover:bg-amber-500/25 transition"
          >
            <span>{bi('مدیریت قوانین', 'View Policies')}</span>
            <ArrowUpRight className="h-3.5 w-3.5" />
          </Link>
        </div>
      )}

      {/* Active Crisis Banner */}
      {data.activeCrisis && (
        <div className="rounded-2xl border border-rose-500/40 bg-rose-950/25 p-4 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-start gap-3">
            <div className="rounded-xl bg-rose-500/20 p-2 text-rose-400">
              <AlertTriangle className="h-5 w-5 animate-pulse" />
            </div>
            <div>
              <div className="text-sm font-bold text-rose-200">
                {t.activeCrisisPrefix} {data.activeCrisis}
              </div>
              <p className="text-xs text-rose-300/85 mt-0.5">
                {bi(
                  'توصیه فوری: اجرای حل‌کننده OR-Tools برای بررسی تأمین کمبود ۳٬۲۰۰ کارتن مشهد از انبارهای مجاز مطابق قوانین سازمانی فعال و ثبت نتیجه جهت بررسی مدیر.',
                  'Recommended action: Run the OR-Tools redistribution solver for the 3,200-carton Mashhad shortage using only permitted hubs under active organizational policies, then submit for manager HITL review.',
                )}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <Link
              to="/optimization"
              className="inline-flex items-center gap-1 rounded-xl bg-rose-500 px-3.5 py-2 text-xs font-bold text-white hover:bg-rose-400 transition"
            >
              <span>{bi('اجرای سناریوی مشهد', 'Solve Mashhad Crisis')}</span>
              <ArrowUpRight className="h-3.5 w-3.5" />
            </Link>
            <Link
              to="/assistant"
              className="inline-flex items-center gap-1 rounded-xl border border-rose-400/40 bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-200 hover:bg-rose-500/20 transition"
            >
              <span>{bi('تحلیل با دستیار AI', 'Analyze with AI')}</span>
            </Link>
          </div>
        </div>
      )}

      {/* 8 Executive KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <KpiCard
          label={bi('نرخ تأمین موجودی (Fill Rate)', 'Inventory Fill Rate')}
          value={fmtPct(kpis.inventoryFillRatePct)}
          hint={bi('هدف عملیاتی: بالای ۹۵٪', 'Operational SLA target: ≥ 95%')}
          icon={<Boxes className="h-4 w-4" />}
          tone="emerald"
        />
        <KpiCard
          label={bi('مجموع هزینه حمل‌ونقل', 'Total Transport Cost')}
          value={fmtCurrency(kpis.totalTransportationCostToman)}
          hint={bi('تجمیع مسیرهای فعال شبکه', 'Aggregated across active corridors')}
          icon={<Truck className="h-4 w-4" />}
          tone="cyan"
        />
        <KpiCard
          label={bi('هشدارهای بحرانی فعال', 'Active Critical Alerts')}
          value={fmtNumber(kpis.activeCriticalAlerts, 0)}
          hint={bi('نیازمند اقدام یا رؤیت فوری', 'Requires immediate triage')}
          icon={<AlertTriangle className="h-4 w-4" />}
          tone={kpis.activeCriticalAlerts > 0 ? 'rose' : 'emerald'}
        />
        <KpiCard
          label={bi('اقلام با ریسک کمبود بالا', 'High Stockout Risk SKUs')}
          value={fmtNumber(kpis.highStockoutRiskItems, 0)}
          hint={bi('زیر ذخیره احتیاطی یا تقاضای ۷ روزه', 'Below safety stock / 7d forecast')}
          icon={<Activity className="h-4 w-4" />}
          tone={kpis.highStockoutRiskItems > 0 ? 'amber' : 'emerald'}
        />
        <KpiCard
          label={bi('دقت پیش‌بینی (WAPE)', 'Forecast Accuracy (WAPE)')}
          value={`${fmtPct(kpis.forecastAccuracyPct)}`}
          hint={`WAPE: ${fmtPct(kpis.forecastWapePct)} · LightGBM`}
          icon={<BarChart3 className="h-4 w-4" />}
          tone="indigo"
        />
        <KpiCard
          label={bi('در انتظار تأیید مدیر (HITL)', 'Pending Manager Approvals')}
          value={fmtNumber(kpis.pendingApprovals, 0)}
          hint={bi('تصمیمات آماده بررسی در کارتابل', 'Awaiting human-in-the-loop sign-off')}
          icon={<CheckSquare className="h-4 w-4" />}
          tone={kpis.pendingApprovals > 0 ? 'amber' : 'cyan'}
        />
        <KpiCard
          label={bi('بهره‌وری ناوگان', 'Fleet Utilization')}
          value={fmtPct(kpis.fleetUtilizationPct)}
          hint={bi('۵۰ دستگاه خودروی فعال شبکه', 'Across 50 network fleet vehicles')}
          icon={<TrendingUp className="h-4 w-4" />}
          tone="cyan"
        />
        <KpiCard
          label={bi('اشغال ظرفیت انبارها', 'Warehouse Utilization')}
          value={fmtPct(kpis.warehouseUtilizationPct)}
          hint={bi('میانگین ۱۳ انبار و مرکز منطقه‌ای', 'Average across 13 Iranian hubs')}
          icon={<Warehouse className="h-4 w-4" />}
          tone="emerald"
        />
      </div>

      {/* Charts Row */}
      <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
        {/* Inventory vs Predicted Demand Bar Chart */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900/75 p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-sm font-bold text-slate-100">
                {bi('مقایسه موجودی در دسترس با تقاضای پیش‌بینی‌شده', 'Inventory vs Predicted Demand')}
              </h2>
              <p className="text-xs text-slate-400">
                {bi('موجودی قابل تخصیص، تقاضای ۷ روزه و ذخیره احتیاطی (کارتن)', 'Available stock, 7d forecast & safety stock (cartons)')}
              </p>
            </div>
            <Link to="/inventory" className="text-xs text-cyan-400 hover:underline">
              {bi('مشاهده موجودی', 'View Inventory')}
            </Link>
          </div>
          {invDemandChartData.length === 0 ? (
            <EmptyState message={bi('داده‌ای برای نمودار موجودی ثبت نشده است.', 'No inventory series data.')} />
          ) : (
            <div className="h-72 w-full" dir="ltr">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={invDemandChartData} margin={{ top: 8, right: 12, left: 0, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#1e293b" />
                  <XAxis dataKey="name" tick={{ fill: '#94a3b8', fontSize: 11 }} />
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
                  <Bar
                    dataKey="available"
                    name={lang === 'fa' ? 'موجودی در دسترس' : 'Available'}
                    fill="#10b981"
                    radius={[6, 6, 0, 0]}
                  />
                  <Bar
                    dataKey="demand"
                    name={lang === 'fa' ? 'تقاضای پیش‌بینی' : 'Predicted Demand'}
                    fill="#22d3ee"
                    radius={[6, 6, 0, 0]}
                  />
                  <Bar
                    dataKey="safety"
                    name={lang === 'fa' ? 'ذخیره احتیاطی' : 'Safety Stock'}
                    fill="#f59e0b"
                    radius={[6, 6, 0, 0]}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>

        {/* Transport Cost Trend Line Chart */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900/75 p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-sm font-bold text-slate-100">
                {bi('روند هزینه حمل‌ونقل و ناهنجاری‌های مسیر', 'Transport Cost Trend & Anomalies')}
              </h2>
              <p className="text-xs text-slate-400">
                {bi('پایش روزانه هزینه حمل به تومان و تعداد مرسولات', 'Daily transport cost (Toman) and shipment volume')}
              </p>
            </div>
            <Link to="/shipments" className="text-xs text-cyan-400 hover:underline">
              {bi('پایش مرسولات', 'View Shipments')}
            </Link>
          </div>
          {costTrendData.length === 0 ? (
            <EmptyState message={bi('داده‌ای برای روند هزینه حمل وجود ندارد.', 'No cost trend data.')} />
          ) : (
            <div className="h-72 w-full" dir="ltr">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={costTrendData} margin={{ top: 8, right: 12, left: 8, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#1e293b" />
                  <XAxis dataKey="date" tick={{ fill: '#94a3b8', fontSize: 11 }} />
                  <YAxis tick={{ fill: '#94a3b8', fontSize: 11 }} />
                  <Tooltip
                    formatter={(val: unknown) =>
                      typeof val === 'number' ? fmtCurrency(val) : String(val)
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
                  <Line
                    type="monotone"
                    dataKey="cost"
                    name={lang === 'fa' ? 'هزینه حمل (تومان)' : 'Transport Cost'}
                    stroke="#f59e0b"
                    strokeWidth={2.5}
                    dot={{ r: 3, fill: '#f59e0b' }}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>
          )}
        </div>
      </div>

      {/* Bottom Row: Warehouse Risk Ranking & Critical Incident Timeline */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        {/* Warehouse Risk Ranking Table */}
        <div className="xl:col-span-7 rounded-2xl border border-slate-800 bg-slate-900/75 p-5">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-sm font-bold text-slate-100">
              {bi('رتبه‌بندی ریسک انبارها و مراکز منطقه‌ای', 'Warehouse Risk Ranking')}
            </h2>
            <Link to="/warehouses" className="text-xs text-cyan-400 hover:underline">
              {bi('مشاهده همه ۱۳ انبار', 'All 13 Warehouses')}
            </Link>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-start">
              <thead>
                <tr className="border-b border-slate-800 text-slate-400">
                  <th className="py-2.5 pe-3 text-start font-semibold">{bi('انبار', 'Warehouse')}</th>
                  <th className="py-2.5 px-3 text-start font-semibold">{bi('اشغال ظرفیت', 'Utilization')}</th>
                  <th className="py-2.5 px-3 text-start font-semibold">{bi('امتیاز ریسک', 'Risk Score')}</th>
                  <th className="py-2.5 px-3 text-start font-semibold">{bi('هشدار باز', 'Alerts')}</th>
                  <th className="py-2.5 ps-3 text-start font-semibold">{bi('وضعیت ریسک', 'Risk Level')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {(data.warehouseRiskRanking || []).map((wh) => (
                  <tr key={wh.warehouseCode} className="hover:bg-slate-800/40 transition">
                    <td className="py-2.5 pe-3">
                      <div className="font-semibold text-slate-100">
                        {bi(wh.nameFa, wh.nameEn)}
                      </div>
                      <div className="text-[11px] text-slate-400 font-mono">
                        {wh.warehouseCode} · {bi(wh.cityFa, wh.cityEn)}
                      </div>
                    </td>
                    <td className="py-2.5 px-3 tabular-nums text-slate-200">
                      {fmtPct(wh.utilizationPct)}
                    </td>
                    <td className="py-2.5 px-3 tabular-nums font-semibold text-amber-300">
                      {fmtNumber(wh.stockoutRiskScore, 1)}
                    </td>
                    <td className="py-2.5 px-3 tabular-nums text-slate-200">
                      {fmtNumber(wh.openAlerts, 0)}
                    </td>
                    <td className="py-2.5 ps-3">
                      <RiskBadge level={wh.riskLevel} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        {/* Critical Incident Timeline */}
        <div className="xl:col-span-5 rounded-2xl border border-slate-800 bg-slate-900/75 p-5">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-sm font-bold text-slate-100">
              {bi('گاه‌شمار رویدادها و حوادث بحرانی', 'Critical Incident Timeline')}
            </h2>
            <Link to="/alerts" className="text-xs text-cyan-400 hover:underline">
              {bi('همه هشدارها', 'All Alerts')}
            </Link>
          </div>
          {(data.criticalIncidentTimeline || []).length === 0 ? (
            <EmptyState message={bi('حادثه بحرانی ثبت نشده است.', 'No critical incidents recorded.')} />
          ) : (
            <div className="space-y-3">
              {data.criticalIncidentTimeline.map((inc) => (
                <div
                  key={String(inc.id)}
                  className="rounded-xl border border-slate-800 bg-slate-950/70 p-3 flex items-start justify-between gap-3"
                >
                  <div className="space-y-1 min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="rounded bg-slate-800 px-1.5 py-0.5 font-mono text-[10px] text-cyan-300">
                        {inc.warehouseCode}
                      </span>
                      <RiskBadge level={inc.severity} />
                    </div>
                    <div className="text-xs font-semibold text-slate-100">
                      {bi(inc.titleFa, inc.titleEn)}
                    </div>
                    <div className="text-[11px] text-slate-400">{fmtDate(inc.timestamp)}</div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
