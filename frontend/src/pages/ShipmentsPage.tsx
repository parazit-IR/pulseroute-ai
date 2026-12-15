import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, RefreshCw, Truck } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, StatusBadge } from '../components/ui/Badges';
import { EmptyState, KpiCard, PageHeader } from '../components/ui/PagePrimitives';

export function ShipmentsPage() {
  const { bi, t, fmtCartons, fmtCurrency, fmtKm, fmtHours, fmtNumber, fmtDate } = usePreferences();
  const [warehouseCode, setWarehouseCode] = useState('');
  const [anomalyOnly, setAnomalyOnly] = useState(false);

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const shipmentsQuery = useQuery({
    queryKey: ['shipments', { warehouseCode, anomalyOnly }],
    queryFn: () =>
      api.getShipments({
        warehouseCode: warehouseCode || undefined,
        anomalyOnly: anomalyOnly || undefined,
      }),
  });

  const shipments = shipmentsQuery.data || [];
  const anomalyCount = shipments.filter((s) => s.anomalyFlagged).length;
  const totalCost = shipments.reduce((acc, s) => acc + (s.transportCostToman || 0), 0);
  const avgDelay =
    shipments.length > 0
      ? shipments.reduce((acc, s) => acc + (s.delayHours || 0), 0) / shipments.length
      : 0;

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.shipments}
        subtitle={bi(
          'پایش مرسولات بین‌انباری، هزینه هر کارتن، ساعات تأخیر و تشخیص ناهنجاری حمل‌ونقل',
          'Transportation & shipment monitoring with delay hours, cost per carton & anomaly alerts',
        )}
        actions={
          <button
            type="button"
            onClick={() => shipmentsQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      <div className="grid grid-cols-1 sm:grid-cols-4 gap-4">
        <KpiCard
          label={bi('کل مرسولات', 'Total Shipments')}
          value={fmtNumber(shipments.length, 0)}
          icon={<Truck className="h-4 w-4" />}
          tone="cyan"
        />
        <KpiCard
          label={bi('مرسولات دارای ناهنجاری', 'Flagged Anomalies')}
          value={fmtNumber(anomalyCount, 0)}
          icon={<AlertTriangle className="h-4 w-4" />}
          tone={anomalyCount > 0 ? 'rose' : 'emerald'}
        />
        <KpiCard
          label={bi('مجموع هزینه حمل', 'Total Transport Cost')}
          value={fmtCurrency(totalCost)}
          tone="amber"
        />
        <KpiCard
          label={bi('میانگین تأخیر', 'Avg Delay')}
          value={fmtHours(avgDelay)}
          tone={avgDelay > 2 ? 'amber' : 'emerald'}
        />
      </div>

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

        <label className="inline-flex items-center gap-2 rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 cursor-pointer">
          <input
            type="checkbox"
            checked={anomalyOnly}
            onChange={(e) => setAnomalyOnly(e.target.checked)}
            className="rounded border-slate-600 bg-slate-900 text-rose-500"
          />
          <AlertTriangle className="h-3.5 w-3.5 text-amber-400" />
          <span>{bi('فقط ناهنجاری‌های حمل‌ونقل', 'Anomalies Only')}</span>
        </label>
      </div>

      {shipmentsQuery.isLoading ? (
        <LoadingState />
      ) : shipmentsQuery.isError ? (
        <ErrorBanner error={shipmentsQuery.error} onRetry={() => shipmentsQuery.refetch()} />
      ) : shipments.length === 0 ? (
        <EmptyState message={bi('مرسوله‌ای با این فیلتر یافت نشد.', 'No shipments found.')} />
      ) : (
        <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-start">
              <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                <tr>
                  <th className="px-4 py-3 text-start font-semibold">{bi('کد مرسوله', 'Shipment')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('مسیر', 'Corridor')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('کالا / مقدار', 'SKU / Qty')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('مسافت / زمان', 'Distance / Transit')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('تأخیر', 'Delay')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('هزینه کل / کارتن', 'Cost / Per Ctn')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('اعزام', 'Dispatched')}</th>
                  <th className="px-4 py-3 text-start font-semibold">{bi('وضعیت', 'Status')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {shipments.map((s) => (
                  <tr key={s.id} className="hover:bg-slate-800/40 transition">
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-cyan-300">{s.shipmentCode}</div>
                      <div className="text-[10px] text-slate-400">{s.vehicleCode || s.shipmentType}</div>
                    </td>
                    <td className="px-3 py-3 font-mono font-semibold text-slate-100">
                      {s.sourceWarehouseCode} → {s.destinationWarehouseCode}
                    </td>
                    <td className="px-3 py-3">
                      <div className="font-mono text-slate-200">{s.productSku}</div>
                      <div className="text-[11px] text-emerald-300">{fmtCartons(s.quantityCartons)}</div>
                    </td>
                    <td className="px-3 py-3 text-slate-300">
                      <div>{fmtKm(s.distanceKm)}</div>
                      <div className="text-[11px] text-slate-400">{fmtHours(s.plannedTransitHours)}</div>
                    </td>
                    <td className="px-3 py-3 tabular-nums">
                      <span
                        className={
                          s.delayHours > 0 ? 'font-bold text-rose-300' : 'text-emerald-300'
                        }
                      >
                        {s.delayHours > 0 ? `+${fmtHours(s.delayHours)}` : '0'}
                      </span>
                    </td>
                    <td className="px-3 py-3 tabular-nums">
                      <div className="font-semibold text-amber-300">
                        {fmtCurrency(s.transportCostToman)}
                      </div>
                      <div className="text-[10px] text-slate-400">
                        {fmtCurrency(s.costPerCartonToman)} / ctn
                      </div>
                    </td>
                    <td className="px-3 py-3 text-slate-400">{fmtDate(s.dispatchedAt)}</td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <StatusBadge status={s.status} />
                        {s.anomalyFlagged && (
                          <span className="inline-flex items-center gap-1 rounded-md border border-rose-500/40 bg-rose-500/15 px-1.5 py-0.5 text-[10px] font-bold text-rose-300">
                            <AlertTriangle className="h-3 w-3" />
                            {bi('ناهنجاری', 'ANOMALY')}
                          </span>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
