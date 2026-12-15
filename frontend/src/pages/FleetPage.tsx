import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { RefreshCw, Snowflake, Truck } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, StatusBadge } from '../components/ui/Badges';
import { EmptyState, KpiCard, PageHeader } from '../components/ui/PagePrimitives';

export function FleetPage() {
  const { bi, t, fmtCartons, fmtCurrency, fmtPct, fmtNumber } = usePreferences();
  const [warehouseCode, setWarehouseCode] = useState('');
  const [status, setStatus] = useState('');

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const fleetQuery = useQuery({
    queryKey: ['fleet', { warehouseCode, status }],
    queryFn: () =>
      api.getFleet({
        warehouseCode: warehouseCode || undefined,
        status: status || undefined,
      }),
  });

  const vehicles = fleetQuery.data || [];
  const availableCount = vehicles.filter((v) => v.status === 'AVAILABLE').length;
  const coldChainCount = vehicles.filter((v) => v.coldChainCapable).length;
  const avgUtil =
    vehicles.length > 0
      ? vehicles.reduce((acc, v) => acc + (v.utilizationPct || 0), 0) / vehicles.length
      : 0;

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.fleet}
        subtitle={bi(
          'مدیریت ۵۰ دستگاه ناوگان حمل‌ونقل جاده‌ای، ظرفیت کارتن، قابلیت زنجیره سرد و بهره‌وری',
          'Fleet telemetry for 50 distribution vehicles — capacity, cold-chain capability, utilization & dispatch cost',
        )}
        actions={
          <button
            type="button"
            onClick={() => fleetQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      <div className="grid grid-cols-1 sm:grid-cols-4 gap-4">
        <KpiCard
          label={bi('کل ناوگان فیلترشده', 'Filtered Vehicles')}
          value={fmtNumber(vehicles.length, 0)}
          icon={<Truck className="h-4 w-4" />}
          tone="cyan"
        />
        <KpiCard
          label={bi('آماده اعزام', 'Available Now')}
          value={fmtNumber(availableCount, 0)}
          tone="emerald"
        />
        <KpiCard
          label={bi('مجهز به یخچال (سرد)', 'Cold-Chain Equipped')}
          value={fmtNumber(coldChainCount, 0)}
          icon={<Snowflake className="h-4 w-4" />}
          tone="indigo"
        />
        <KpiCard
          label={bi('میانگین بهره‌وری', 'Avg Utilization')}
          value={fmtPct(avgUtil)}
          tone="amber"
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

        <select
          value={status}
          onChange={(e) => setStatus(e.target.value)}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          <option value="">{t.allStatuses}</option>
          <option value="AVAILABLE">AVAILABLE</option>
          <option value="IN_TRANSIT">IN_TRANSIT</option>
          <option value="MAINTENANCE">MAINTENANCE</option>
        </select>
      </div>

      {fleetQuery.isLoading ? (
        <LoadingState />
      ) : fleetQuery.isError ? (
        <ErrorBanner error={fleetQuery.error} onRetry={() => fleetQuery.refetch()} />
      ) : vehicles.length === 0 ? (
        <EmptyState message={bi('خودرویی با این فیلتر یافت نشد.', 'No vehicles match your filter.')} />
      ) : (
        <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-start">
              <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                <tr>
                  <th className="px-4 py-3 text-start font-semibold">{bi('کد خودرو / پلاک', 'Vehicle / Plate')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('نوع', 'Type')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('پایگاه / موقعیت', 'Home / Current')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('ظرفیت', 'Capacity')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('هزینه ثابت / کیلومتر', 'Fixed / Per-Km')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('بهره‌وری', 'Utilization')}</th>
                  <th className="px-4 py-3 text-start font-semibold">{bi('وضعیت', 'Status')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {vehicles.map((v) => (
                  <tr key={v.id} className="hover:bg-slate-800/40 transition">
                    <td className="px-4 py-3">
                      <div className="font-mono font-bold text-cyan-300 flex items-center gap-1.5">
                        <span>{v.vehicleCode}</span>
                        {v.coldChainCapable && (
                          <span className="inline-flex items-center gap-0.5 rounded-full border border-cyan-500/40 bg-cyan-500/15 px-1.5 py-0.5 text-[10px] text-cyan-300">
                            <Snowflake className="h-2.5 w-2.5" /> Cold
                          </span>
                        )}
                      </div>
                      <div className="text-[11px] text-slate-400">{v.plateNumber}</div>
                    </td>
                    <td className="px-3 py-3 font-mono text-slate-200">{v.vehicleType}</td>
                    <td className="px-3 py-3 font-mono text-slate-300">
                      {v.homeWarehouseCode} → <span className="text-emerald-300">{v.currentWarehouseCode}</span>
                    </td>
                    <td className="px-3 py-3 tabular-nums text-slate-200">
                      {fmtCartons(v.capacityCartons)}
                    </td>
                    <td className="px-3 py-3 tabular-nums text-amber-300">
                      <div>{fmtCurrency(v.fixedDispatchCostToman)}</div>
                      <div className="text-[10px] text-slate-400">
                        {fmtCurrency(v.costPerKmToman)} / km
                      </div>
                    </td>
                    <td className="px-3 py-3 w-40">
                      <div className="flex items-center justify-between text-[11px] mb-1">
                        <span className="tabular-nums text-slate-200">{fmtPct(v.utilizationPct)}</span>
                      </div>
                      <div className="h-1.5 w-full rounded-full bg-slate-800 overflow-hidden">
                        <div
                          className={`h-full rounded-full ${
                            v.utilizationPct > 85
                              ? 'bg-amber-400'
                              : v.utilizationPct > 50
                                ? 'bg-emerald-400'
                                : 'bg-cyan-400'
                          }`}
                          style={{ width: `${Math.min(100, v.utilizationPct)}%` }}
                        />
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <StatusBadge status={v.status} />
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
