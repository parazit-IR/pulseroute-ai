import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  Ban,
  CheckCircle2,
  Cpu,
  GitCompare,
  Play,
  Route,
  ShieldAlert,
  Sparkles,
  Truck,
} from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import type { FeasibilityStatus, RedistributeResponse, VrpResponseDto } from '../types/api';
import { ErrorBanner, FeasibilityBadge, SolverStatusBadge } from '../components/ui/Badges';
import { PageHeader } from '../components/ui/PagePrimitives';

export function OptimizationPage() {
  const { bi, dir, t, fmtCartons, fmtCurrency, fmtHours, fmtKm, fmtNumber, fmtPct } = usePreferences();
  const queryClient = useQueryClient();

  // Redistribution form state
  const [destinationWarehouseCode, setDestinationWarehouseCode] = useState('MSH');
  const [productSku, setProductSku] = useState('PRD-001');
  const [requiredShortageCartons, setRequiredShortageCartons] = useState(3200);
  const [maxDeliveryHours, setMaxDeliveryHours] = useState(18);
  const [createRecommendation, setCreateRecommendation] = useState(true);
  const [result, setResult] = useState<RedistributeResponse | null>(null);

  // VRP form state
  const [depotCode, setDepotCode] = useState('THR-C');
  const [vehicleCount, setVehicleCount] = useState(4);
  const [vrpResult, setVrpResult] = useState<VrpResponseDto | null>(null);

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const redistributeMutation = useMutation({
    mutationFn: api.optimizeRedistribute,
    onSuccess: (data) => {
      setResult(data);
      queryClient.invalidateQueries({ queryKey: ['scenarios'] });
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
      queryClient.invalidateQueries({ queryKey: ['recommendations'] });
    },
  });

  const mashhadFixtureMutation = useMutation({
    mutationFn: api.runMashhadFixture,
    onSuccess: (data) => {
      setResult(data);
      queryClient.invalidateQueries({ queryKey: ['scenarios'] });
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
      queryClient.invalidateQueries({ queryKey: ['recommendations'] });
    },
  });

  const vrpMutation = useMutation({
    mutationFn: api.optimizeRoutes,
    onSuccess: (data) => {
      setVrpResult(data);
    },
  });

  const isSolving = redistributeMutation.isPending || mashhadFixtureMutation.isPending;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.optimization}
        subtitle={bi(
          'بهینه‌سازی ریاضی بازتوزیع موجودی و مسیریابی ناوگان (VRP) با موتور Google OR-Tools و مقایسه سناریوها',
          'Mathematical inventory redistribution & Vehicle Routing Problem (VRP) powered by Google OR-Tools',
        )}
        actions={
          <>
            <button
              type="button"
              data-testid="run-mashhad-fixture-btn"
              disabled={isSolving}
              onClick={() => mashhadFixtureMutation.mutate()}
              className="inline-flex items-center gap-1.5 rounded-xl bg-amber-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-amber-400 disabled:opacity-50 transition"
            >
              <Sparkles className="h-4 w-4" />
              <span>
                {mashhadFixtureMutation.isPending
                  ? bi('در حال حل بحران مشهد...', 'Solving Mashhad Crisis...')
                  : bi('اجرای فوری سناریوی بحران مشهد', 'Run Mashhad Crisis Fixture')}
              </span>
            </button>
            <Link
              to="/scenarios"
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3.5 py-2 text-xs font-semibold text-slate-200 hover:border-cyan-500/50"
            >
              <GitCompare className="h-3.5 w-3.5" />
              <span>{bi('آرشیو سناریوها', 'Saved Scenarios')}</span>
            </Link>
          </>
        }
      />

      {/* Top Row: Redistribution Solver Form + VRP Solver Form */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        {/* OR-Tools Redistribution Solver */}
        <form
          className="xl:col-span-7 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            redistributeMutation.mutate({
              destinationWarehouseCode,
              productSku: productSku.trim(),
              requiredShortageCartons: Number(requiredShortageCartons),
              maxDeliveryHours: Number(maxDeliveryHours),
              createRecommendation,
            });
          }}
        >
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Cpu className="h-4 w-4 text-cyan-400" />
              <h2 className="text-sm font-bold text-slate-100">
                {bi('حل‌کننده بازتوزیع موجودی (OR-Tools MILP)', 'Inventory Redistribution Solver (OR-Tools)')}
              </h2>
            </div>
            <span className="text-[11px] text-slate-400 font-mono">Minimize Total Transport Cost</span>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('انبار مقصد (دارای کمبود)', 'Destination Hub')}
              </label>
              <select
                value={destinationWarehouseCode}
                onChange={(e) => setDestinationWarehouseCode(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              >
                {(warehousesQuery.data || [{ code: 'MSH', nameFa: 'مشهد', nameEn: 'Mashhad' }]).map(
                  (w) => (
                    <option key={w.code} value={w.code}>
                      {w.code} — {bi(w.nameFa, w.nameEn)}
                    </option>
                  ),
                )}
              </select>
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('کد کالا (SKU)', 'Product SKU')}
              </label>
              <input
                type="text"
                value={productSku}
                onChange={(e) => setProductSku(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('مقدار کمبود مورد نیاز (کارتن)', 'Required Shortage (Cartons)')}
              </label>
              <input
                type="number"
                min={100}
                value={requiredShortageCartons}
                onChange={(e) => setRequiredShortageCartons(Number(e.target.value))}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('حداکثر زمان تحویل (ساعت)', 'Max Delivery SLA (Hours)')}
              </label>
              <input
                type="number"
                min={4}
                max={72}
                value={maxDeliveryHours}
                onChange={(e) => setMaxDeliveryHours(Number(e.target.value))}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
            <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
              <input
                type="checkbox"
                checked={createRecommendation}
                onChange={(e) => setCreateRecommendation(e.target.checked)}
                className="rounded border-slate-600 bg-slate-950 text-cyan-500"
              />
              <span>
                {bi(
                  'ارسال خودکار به کارتابل تأیید مدیر (PENDING_APPROVAL)',
                  'Create PENDING_APPROVAL recommendation for Manager HITL',
                )}
              </span>
            </label>

            <button
              type="submit"
              disabled={isSolving}
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-50 transition"
            >
              <Play className="h-3.5 w-3.5" />
              <span>{bi('اجرای بهینه‌سازی', 'Solve Redistribution')}</span>
            </button>
          </div>
        </form>

        {/* VRP Routing Solver Panel */}
        <form
          className="xl:col-span-5 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            vrpMutation.mutate({ depotCode, vehicleCount: Number(vehicleCount) });
          }}
        >
          <div className="flex items-center gap-2">
            <Route className="h-4 w-4 text-emerald-400" />
            <h2 className="text-sm font-bold text-slate-100">
              {bi('حل‌کننده مسیریابی ناوگان (OR-Tools VRP)', 'Vehicle Routing Solver (VRP)')}
            </h2>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('انبار مبدأ (Depot)', 'Origin Depot')}
              </label>
              <select
                value={depotCode}
                onChange={(e) => setDepotCode(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              >
                {(warehousesQuery.data || [{ code: 'THR-C', nameFa: 'تهران مرکزی', nameEn: 'Tehran Central' }]).map(
                  (w) => (
                    <option key={w.code} value={w.code}>
                      {w.code} — {bi(w.nameFa, w.nameEn)}
                    </option>
                  ),
                )}
              </select>
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('تعداد خودروها', 'Vehicle Count')}
              </label>
              <input
                type="number"
                min={1}
                max={15}
                value={vehicleCount}
                onChange={(e) => setVehicleCount(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>
          </div>

          <button
            type="submit"
            disabled={vrpMutation.isPending}
            className="w-full inline-flex items-center justify-center gap-1.5 rounded-xl bg-emerald-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-400 disabled:opacity-50 transition"
          >
            <Truck className="h-3.5 w-3.5" />
            <span>
              {vrpMutation.isPending
                ? bi('در حال محاسبه مسیرها...', 'Computing VRP Routes...')
                : bi('محاسبه مسیرهای بهینه ناوگان', 'Optimize Fleet Routes')}
            </span>
          </button>

          {vrpMutation.isError && <ErrorBanner error={vrpMutation.error} />}

          {vrpResult && (
            <div className="rounded-xl border border-slate-800 bg-slate-950/75 p-3.5 space-y-2.5 text-xs">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <SolverStatusBadge
                  solverStatus={vrpResult.solverStatus}
                  provenOptimal={vrpResult.provenOptimal}
                />
                <span className="font-bold text-amber-300">
                  {fmtCurrency(vrpResult.totalCostToman)} · {fmtKm(vrpResult.totalDistanceKm)}
                </span>
              </div>
              <div className="space-y-1.5 max-h-40 overflow-y-auto">
                {(vrpResult.routes || []).map((r, i) => (
                  <div
                    key={i}
                    className="rounded-lg border border-slate-800 bg-slate-900 p-2 flex items-center justify-between gap-2"
                  >
                    <div>
                      <span className="font-mono font-bold text-cyan-300">{r.vehicleCode}</span>
                      <div className="text-[11px] text-slate-400 font-mono">
                        {(r.routeSequence ||
                          r.stops.map((s) =>
                            typeof s === 'string' ? s : s.warehouseCode || s.stopCode || 'STOP',
                          )
                        ).join(' → ')}
                      </div>
                    </div>
                    <div className="text-end text-[11px]">
                      <div className="text-emerald-300">{fmtKm(r.distanceKm)}</div>
                      <div className="text-amber-300">{fmtCurrency(r.costToman)}</div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </form>
      </div>

      {redistributeMutation.isError && <ErrorBanner error={redistributeMutation.error} />}
      {mashhadFixtureMutation.isError && <ErrorBanner error={mashhadFixtureMutation.error} />}

      {/* Optimization Solution Result */}
      {result && (() => {
        const scenario = result.recommendedScenario;
        const feasibility: FeasibilityStatus =
          result.feasibilityStatus ||
          scenario?.feasibilityStatus ||
          (!scenario
            ? 'INFEASIBLE'
            : (result.unfulfilledShortageCartons ?? scenario.unfulfilledShortageCartons ?? 0) > 0
              ? 'PARTIAL_FULFILLMENT'
              : 'FEASIBLE');
        const blockedWarehouses =
          result.blockedWarehouses || scenario?.blockedWarehouses || [];
        const blockedDetails =
          result.blockedWarehousesDetails || scenario?.blockedWarehousesDetails || [];
        const permittedAlternatives =
          result.permittedAlternativeWarehouses || scenario?.permittedAlternativeWarehouses || [];
        const appliedPolicies =
          result.appliedPolicies || scenario?.appliedPolicies || [];
        const unfulfilledShortage =
          result.unfulfilledShortageCartons ?? scenario?.unfulfilledShortageCartons ?? 0;
        const fulfilledCartons =
          result.fulfilledCartons ??
          scenario?.fulfilledCartons ??
          scenario?.totalTransferredCartons ??
          scenario?.totalTransferCartons ??
          0;
        const explanationFa = result.explanationFa || scenario?.explanationFa;
        const explanationEn = result.explanationEn || scenario?.explanationEn;
        const explanationText = bi(explanationFa, explanationEn);
        const isInfeasible = feasibility === 'INFEASIBLE' || !scenario;
        const isPartial = !isInfeasible && feasibility === 'PARTIAL_FULFILLMENT';
        const showPolicyExplanation =
          blockedWarehouses.length > 0 ||
          appliedPolicies.length > 0 ||
          Boolean(explanationText);

        return (
          <div className="space-y-5">
            {/* Policy Enforcement & Feasibility Panel */}
            <div
              data-testid="policy-enforcement-panel"
              className={`rounded-2xl border p-5 space-y-4 ${
                isInfeasible
                  ? 'border-rose-500/45 bg-rose-950/25'
                  : isPartial
                    ? 'border-amber-500/45 bg-amber-950/20'
                    : 'border-cyan-500/35 bg-slate-900/85'
              }`}
            >
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex flex-wrap items-center gap-2.5">
                  <ShieldAlert
                    className={`h-5 w-5 ${
                      isInfeasible
                        ? 'text-rose-400'
                        : isPartial
                          ? 'text-amber-400'
                          : 'text-cyan-400'
                    }`}
                  />
                  <h3 className="text-sm font-bold text-slate-100">
                    {bi(
                      'پنل اعمال قوانین سازمانی و امکان‌سنجی',
                      'Policy Enforcement & Feasibility Panel',
                    )}
                  </h3>
                  <FeasibilityBadge status={feasibility} />
                </div>

                <span className="text-xs text-slate-300 font-mono">
                  {result.provider} · {fmtNumber(result.solveDurationMs, 0)} ms
                </span>
              </div>

              {showPolicyExplanation && (
                <div
                  dir={dir}
                  className={`rounded-xl border p-3.5 text-xs leading-relaxed ${
                    isInfeasible
                      ? 'border-rose-500/40 bg-rose-950/40 text-rose-100'
                      : isPartial
                        ? 'border-amber-500/40 bg-amber-950/35 text-amber-100'
                        : 'border-cyan-500/30 bg-cyan-950/25 text-cyan-100'
                  }`}
                >
                  {explanationText ||
                    bi(
                      `قوانین فعال سازمانی در این اجرا اعمال شد و ${fmtNumber(blockedWarehouses.length, 0)} انبار از گزینه‌های تأمین خارج گردید.`,
                      `Active organizational policies were enforced in this run, excluding ${blockedWarehouses.length} warehouse(s) from supply options.`,
                    )}
                </div>
              )}

              <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-3.5 text-xs">
                {/* Blocked Warehouses */}
                <div className="rounded-xl border border-rose-500/25 bg-slate-950/75 p-3 space-y-2">
                  <div className="font-semibold text-rose-300">
                    {t.policy.blockedWarehouses} ({blockedWarehouses.length})
                  </div>
                  {blockedDetails.length > 0 ? (
                    <div className="flex flex-wrap gap-1.5">
                      {blockedDetails.map((d) => (
                        <div
                          key={`${d.warehouseCode}-${d.policyCode}`}
                          className="rounded-lg border border-rose-500/40 bg-rose-500/15 px-2 py-1 text-[11px] text-rose-100 space-y-0.5"
                        >
                          <div className="font-mono font-bold">
                            {d.warehouseCode}
                            {d.policyCode ? ` · ${d.policyCode}` : ''}
                          </div>
                          {(d.reasonFa || d.reasonEn) && (
                            <div className="text-[10px] text-rose-200/85">
                              {bi(d.reasonFa, d.reasonEn)}
                            </div>
                          )}
                        </div>
                      ))}
                    </div>
                  ) : blockedWarehouses.length > 0 ? (
                    <div className="flex flex-wrap gap-1.5">
                      {blockedWarehouses.map((wh) => (
                        <span
                          key={wh}
                          className="inline-flex items-center gap-1 rounded-md border border-rose-500/40 bg-rose-500/15 px-2 py-0.5 font-mono text-[11px] font-semibold text-rose-200"
                        >
                          <Ban className="h-3 w-3" />
                          {wh}
                        </span>
                      ))}
                    </div>
                  ) : (
                    <div className="text-slate-400">
                      {bi('هیچ انباری مسدود نشده است.', 'No warehouses excluded.')}
                    </div>
                  )}
                </div>

                {/* Permitted Alternative Warehouses */}
                <div className="rounded-xl border border-emerald-500/25 bg-slate-950/75 p-3 space-y-2">
                  <div className="font-semibold text-emerald-300">
                    {t.policy.permittedAlternatives} ({permittedAlternatives.length})
                  </div>
                  {permittedAlternatives.length > 0 ? (
                    <div className="flex flex-wrap gap-1.5">
                      {permittedAlternatives.map((wh) => (
                        <span
                          key={wh}
                          className="rounded-md border border-emerald-500/35 bg-emerald-500/15 px-2 py-0.5 font-mono text-[11px] font-semibold text-emerald-200"
                        >
                          {wh}
                        </span>
                      ))}
                    </div>
                  ) : (
                    <div className="text-slate-400">
                      {bi('گزینه جایگزین مجاز گزارش نشده است.', 'No alternative hubs reported.')}
                    </div>
                  )}
                </div>

                {/* Applied Policies */}
                <div className="rounded-xl border border-indigo-500/25 bg-slate-950/75 p-3 space-y-2">
                  <div className="font-semibold text-indigo-300">
                    {t.policy.appliedPolicies} ({appliedPolicies.length})
                  </div>
                  {appliedPolicies.length > 0 ? (
                    <div className="space-y-1.5">
                      {appliedPolicies.map((ap, i) => (
                        <div
                          key={`${ap.policyCode}-${i}`}
                          className="rounded-lg border border-indigo-500/30 bg-indigo-500/10 px-2 py-1 text-[11px] text-indigo-100"
                        >
                          <div className="flex flex-wrap items-center gap-1.5 font-mono font-bold">
                            <span>{ap.policyCode}</span>
                            <span className="text-indigo-300">v{ap.policyVersion ?? 1}</span>
                            {ap.sourceDocumentCode && (
                              <span className="text-[10px] text-slate-300">
                                ({ap.sourceDocumentCode})
                              </span>
                            )}
                          </div>
                        </div>
                      ))}
                    </div>
                  ) : (
                    <div className="text-slate-400">
                      {bi('قانون محدودکننده فعالی اعمال نشده است.', 'No active restricting policies.')}
                    </div>
                  )}
                </div>

                {/* Remaining Unresolved Shortage KPI */}
                {unfulfilledShortage > 0 ? (
                  <div className="rounded-xl border border-rose-500/40 bg-rose-950/35 p-3">
                    <div className="font-semibold text-rose-300">
                      {t.policy.remainingShortage}
                    </div>
                    <div className="mt-1 text-lg font-bold text-rose-200 tabular-nums">
                      {fmtCartons(unfulfilledShortage)}
                    </div>
                    {fulfilledCartons > 0 && (
                      <div className="text-[11px] text-slate-300">
                        {bi('تأمین‌شده:', 'Fulfilled:')} {fmtCartons(fulfilledCartons)}
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="rounded-xl border border-emerald-500/25 bg-slate-950/75 p-3">
                    <div className="font-semibold text-emerald-300">
                      {bi('وضعیت تأمین کمبود', 'Shortage Fulfillment')}
                    </div>
                    <div className="mt-1 text-lg font-bold text-emerald-200 tabular-nums">
                      {fmtCartons(fulfilledCartons)}
                    </div>
                    <div className="text-[11px] text-emerald-300/85">
                      {bi('کمبود حل‌نشده: صفر', 'Unresolved shortage: 0')}
                    </div>
                  </div>
                )}
              </div>
            </div>

            {/* Summary Banner — Never show green optimal card when INFEASIBLE or !recommendedScenario */}
            {isInfeasible ? (
              <div
                role="alert"
                data-testid="infeasible-alert"
                className="rounded-2xl border border-rose-500/45 bg-rose-950/30 p-5 space-y-3"
              >
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex flex-wrap items-center gap-2.5">
                    <Ban className="h-5 w-5 text-rose-400" />
                    <span className="text-sm font-bold text-rose-100">
                      {bi(
                        'سناریوی قابل اجرا با قوانین فعال یافت نشد (INFEASIBLE)',
                        'No Feasible Transfer Plan Under Active Policies (INFEASIBLE)',
                      )}
                    </span>
                    <SolverStatusBadge
                      solverStatus={result.solverStatus}
                      provenOptimal={false}
                    />
                  </div>
                </div>
                <p className="text-xs text-rose-200/90 leading-relaxed">
                  {explanationText ||
                    bi(
                      'با توجه به محدودیت‌های اجباری فعال و موجودی انبارهای مجاز جایگزین، تأمین کمبود درخواستی امکان‌پذیر نیست. هیچ پیشنهاد انتقال غیرایمن یا صرفه‌جویی فرضی تولید نشد.',
                      'Given active mandatory policies and available inventory at permitted alternative warehouses, the requested shortage cannot be fulfilled. No unsafe transfer recommendation or cost savings estimate was produced.',
                    )}
                </p>
                {unfulfilledShortage > 0 && (
                  <div className="text-xs font-semibold text-rose-200">
                    {t.policy.remainingShortage}: {fmtCartons(unfulfilledShortage)}
                  </div>
                )}
                {(result.constraintViolations || []).length > 0 && (
                  <ul className="list-disc list-inside text-xs text-rose-200/85 space-y-1">
                    {result.constraintViolations.map((v, i) => (
                      <li key={i}>{v}</li>
                    ))}
                  </ul>
                )}
              </div>
            ) : (
              <div
                className={`rounded-2xl border p-5 space-y-4 ${
                  isPartial
                    ? 'border-amber-500/45 bg-amber-950/20'
                    : 'border-emerald-500/35 bg-emerald-950/20'
                }`}
              >
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex flex-wrap items-center gap-2.5">
                    {isPartial && <AlertTriangle className="h-4 w-4 text-amber-400" />}
                    <SolverStatusBadge
                      solverStatus={result.solverStatus}
                      provenOptimal={isPartial ? false : result.provenOptimal}
                    />
                    <span className="text-xs text-slate-300 font-mono">
                      {result.provider} · {fmtNumber(result.solveDurationMs, 0)} ms
                    </span>
                  </div>

                  {result.createdRecommendationCode && (
                    <Link
                      to="/approvals"
                      className="inline-flex items-center gap-1.5 rounded-xl bg-amber-500 px-3.5 py-1.5 text-xs font-bold text-slate-950 hover:bg-amber-400"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      <span>
                        {bi('پیشنهاد ثبت شد:', 'Created:')} {result.createdRecommendationCode} →{' '}
                        {bi('کارتابل تأیید', 'Approvals')}
                      </span>
                    </Link>
                  )}
                </div>

                {isPartial && (
                  <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-3 text-xs text-amber-100">
                    {bi(
                      `هشدار تأمین جزئی: تنها ${fmtCartons(fulfilledCartons)} قابل انتقال است و ${fmtCartons(unfulfilledShortage)} به عنوان کمبود حل‌نشده باقی می‌ماند.`,
                      `Partial fulfillment notice: Only ${fmtCartons(fulfilledCartons)} can be transferred from permitted hubs; ${fmtCartons(unfulfilledShortage)} remains unresolved.`,
                    )}
                  </div>
                )}

                <div className="grid grid-cols-1 sm:grid-cols-4 gap-4 text-xs">
                  <div className="rounded-xl border border-slate-800 bg-slate-950/80 p-3.5">
                    <div className="text-slate-400">
                      {isPartial
                        ? bi('هزینه برنامه جزئی', 'Partial Plan Cost')
                        : bi('هزینه سناریوی بهینه', 'Optimal Plan Cost')}
                    </div>
                    <div
                      className={`mt-1 text-lg font-bold tabular-nums ${
                        isPartial ? 'text-amber-300' : 'text-emerald-300'
                      }`}
                    >
                      {fmtCurrency(scenario.totalCostToman)}
                    </div>
                  </div>
                  <div className="rounded-xl border border-slate-800 bg-slate-950/80 p-3.5">
                    <div className="text-slate-400">
                      {bi('هزینه مبنا (تک‌مبدأ)', 'Baseline Cost')}
                    </div>
                    <div className="mt-1 text-lg font-bold text-slate-300 tabular-nums">
                      {fmtCurrency(result.baselineComparison?.baselineCostToman ?? scenario.baselineCostToman ?? 0)}
                    </div>
                    {result.baselineComparison?.baselineName && (
                      <div className="text-[11px] text-slate-500">
                        {result.baselineComparison.baselineName}
                      </div>
                    )}
                  </div>
                  {isPartial ? (
                    <div className="rounded-xl border border-rose-500/35 bg-rose-950/30 p-3.5">
                      <div className="text-rose-300">{t.policy.remainingShortage}</div>
                      <div className="mt-1 text-lg font-bold text-rose-200 tabular-nums">
                        {fmtCartons(unfulfilledShortage)}
                      </div>
                      <div className="text-[11px] text-rose-300/90">
                        {bi('نیازمند اقدام تکمیلی / تأمین خارجی', 'Requires supplemental sourcing')}
                      </div>
                    </div>
                  ) : (
                    <div className="rounded-xl border border-emerald-500/30 bg-emerald-950/30 p-3.5">
                      <div className="text-emerald-300">{bi('صرفه‌جویی خالص', 'Net Savings')}</div>
                      <div className="mt-1 text-lg font-bold text-emerald-200 tabular-nums">
                        {fmtCurrency(result.baselineComparison?.costDifferenceToman ?? scenario.savingsToman ?? 0)}
                      </div>
                      <div className="text-[11px] text-emerald-300">
                        {fmtPct(result.baselineComparison?.savingsPercent ?? 0)}{' '}
                        {bi('کاهش هزینه', 'cost reduction')}
                      </div>
                    </div>
                  )}
                  <div className="rounded-xl border border-slate-800 bg-slate-950/80 p-3.5">
                    <div className="text-slate-400">{bi('مجموع انتقال', 'Total Transferred')}</div>
                    <div className="mt-1 text-lg font-bold text-cyan-300 tabular-nums">
                      {fmtCartons(
                        scenario.totalTransferredCartons ??
                          scenario.totalTransferCartons ??
                          fulfilledCartons,
                      )}
                    </div>
                  </div>
                </div>

                {/* Recommended Allocations Table */}
                <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/70">
                  <table className="w-full text-xs text-start">
                    <thead className="border-b border-slate-800 text-slate-400">
                      <tr>
                        <th className="px-4 py-2.5 text-start font-semibold">{bi('انبار مبدأ', 'Source')}</th>
                        <th className="px-3 py-2.5 text-start font-semibold">{bi('انبار مقصد', 'Destination')}</th>
                        <th className="px-3 py-2.5 text-start font-semibold">SKU</th>
                        <th className="px-3 py-2.5 text-start font-semibold">{bi('مقدار انتقال', 'Quantity')}</th>
                        <th className="px-3 py-2.5 text-start font-semibold">{bi('خودرو', 'Vehicles')}</th>
                        <th className="px-3 py-2.5 text-start font-semibold">{bi('زمان حمل', 'Transit')}</th>
                        <th className="px-4 py-2.5 text-start font-semibold">{bi('هزینه', 'Cost')}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                      {(scenario.allocations || []).map((a, idx) => (
                        <tr key={idx}>
                          <td className="px-4 py-2.5 font-mono font-bold text-cyan-300">
                            {a.sourceWarehouseCode}
                          </td>
                          <td className="px-3 py-2.5 font-mono font-bold text-rose-300">
                            {a.destinationWarehouseCode}
                          </td>
                          <td className="px-3 py-2.5 font-mono text-slate-200">{a.productSku}</td>
                          <td className="px-3 py-2.5 font-bold text-emerald-300 tabular-nums">
                            {fmtCartons(a.quantityCartons)}
                          </td>
                          <td className="px-3 py-2.5 tabular-nums text-slate-200">
                            {fmtNumber(a.vehiclesUsed, 0)}
                          </td>
                          <td className="px-3 py-2.5 tabular-nums text-slate-300">
                            {fmtHours(a.transitHours)}
                          </td>
                          <td className="px-4 py-2.5 font-semibold text-amber-300 tabular-nums">
                            {fmtCurrency(a.costToman)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            {/* Alternative Scenarios Comparison Cards */}
            {(result.alternativeScenarios || []).length > 0 && (
              <div className="space-y-3">
                <h3 className="text-sm font-bold text-slate-100">
                  {bi('مقایسه سناریوهای جایگزین', 'Alternative Scenarios Comparison')}
                </h3>
                <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
                  {result.alternativeScenarios.map((sc) => (
                    <div
                      key={sc.scenarioCode}
                      className="rounded-2xl border border-slate-800 bg-slate-900/75 p-4 space-y-2.5 text-xs"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="font-mono font-bold text-cyan-300">{sc.scenarioCode}</span>
                        {sc.feasibilityStatus ? (
                          <FeasibilityBadge status={sc.feasibilityStatus} />
                        ) : (
                          <SolverStatusBadge
                            solverStatus={sc.solverStatus}
                            provenOptimal={sc.provenOptimal}
                          />
                        )}
                      </div>
                      <div className="font-semibold text-slate-100">
                        {bi(sc.nameFa, sc.nameEn) || sc.scenarioName || sc.objectiveType}
                      </div>
                      <div className="flex items-center justify-between text-slate-300">
                        <span>{bi('هزینه کل:', 'Total Cost:')}</span>
                        <strong className="text-amber-300">{fmtCurrency(sc.totalCostToman)}</strong>
                      </div>
                      <div className="flex items-center justify-between text-slate-300">
                        <span>{bi('حداکثر زمان حمل:', 'Max Transit:')}</span>
                        <strong>{fmtHours(sc.maxTransitHours ?? sc.averageTransitHours ?? 0)}</strong>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        );
      })()}
    </div>
  );
}
