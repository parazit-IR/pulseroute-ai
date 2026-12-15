import React, { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { AlertTriangle, ArrowUpRight, MapPin, RefreshCw, Truck, Warehouse } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { OfflineIranMap, type CorridorFilter } from '../components/map/OfflineIranMap';
import { ErrorBanner, LoadingState, RiskBadge, StatusBadge } from '../components/ui/Badges';
import { PageHeader } from '../components/ui/PagePrimitives';

export function NetworkMapPage() {
  const { bi, t, fmtCartons, fmtCurrency, fmtPct, fmtNumber } = usePreferences();
  const [selectedCode, setSelectedCode] = useState<string>('MSH');
  const [corridorFilter, setCorridorFilter] = useState<CorridorFilter>('ALL');

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const geoJsonQuery = useQuery({
    queryKey: ['warehouses-map-geojson'],
    queryFn: api.getWarehousesMapGeoJson,
  });

  const shipmentsQuery = useQuery({
    queryKey: ['shipments', 'map'],
    queryFn: () => api.getShipments({}),
  });

  const warehouses = warehousesQuery.data || [];
  const shipments = shipmentsQuery.data || [];

  const selectedWarehouse = useMemo(() => {
    return (
      warehouses.find((w) => w.code === selectedCode) ||
      warehouses.find((w) => (w.riskLevel || '').toUpperCase() === 'CRITICAL') ||
      warehouses[0]
    );
  }, [warehouses, selectedCode]);

  const activeCorridors = useMemo(() => {
    if (!selectedWarehouse) return [];
    return shipments
      .filter(
        (s) =>
          s.sourceWarehouseCode === selectedWarehouse.code ||
          s.destinationWarehouseCode === selectedWarehouse.code,
      )
      .slice(0, 8);
  }, [shipments, selectedWarehouse]);

  if (warehousesQuery.isLoading) {
    return <LoadingState />;
  }

  if (warehousesQuery.isError) {
    return <ErrorBanner error={warehousesQuery.error} onRetry={() => warehousesQuery.refetch()} />;
  }

  const filterButtons: Array<{ id: CorridorFilter; labelFa: string; labelEn: string }> = [
    { id: 'ALL', labelFa: 'همه کریدورها', labelEn: 'All Corridors' },
    { id: 'ACTIVE_TRANSFERS', labelFa: 'انتقال‌های فعال', labelEn: 'Active Transfers' },
    { id: 'CRITICAL_RISK', labelFa: 'مسیرهای بحرانی', labelEn: 'Critical Risk' },
    { id: 'ANOMALIES', labelFa: 'ناهنجاری‌ها', labelEn: 'Anomalies' },
  ];

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.map}
        subtitle={bi(
          'نقشه برداری ۱۰۰٪ آفلاین شبکه توزیع ایران با ۱۳ انبار و مراکز منطقه‌ای بدون وابستگی به تایل خارجی',
          '100% offline vector map of Iran’s 13 distribution hubs and active supply corridors with zero external tile calls',
        )}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            {filterButtons.map((btn) => (
              <button
                key={btn.id}
                type="button"
                onClick={() => setCorridorFilter(btn.id)}
                className={`rounded-xl border px-3 py-1.5 text-xs font-semibold transition ${
                  corridorFilter === btn.id
                    ? 'border-cyan-500/60 bg-cyan-500/20 text-cyan-200'
                    : 'border-slate-700 bg-slate-900 text-slate-300 hover:border-slate-600'
                }`}
              >
                {bi(btn.labelFa, btn.labelEn)}
              </button>
            ))}
            <button
              type="button"
              onClick={() => {
                warehousesQuery.refetch();
                geoJsonQuery.refetch();
                shipmentsQuery.refetch();
              }}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-200 hover:border-cyan-500/50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>{t.refresh}</span>
            </button>
          </div>
        }
      />

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        {/* Map Canvas */}
        <div className="xl:col-span-8 space-y-3">
          <OfflineIranMap
            warehouses={warehouses}
            networkGeoJson={geoJsonQuery.data}
            shipments={shipments}
            selectedWarehouseCode={selectedWarehouse?.code}
            onSelectWarehouse={(code) => setSelectedCode(code)}
            corridorFilter={corridorFilter}
            heightClass="h-[540px]"
          />

          {/* Quick Hub Selector Pills */}
          <div className="flex flex-wrap gap-2">
            {warehouses.map((w) => (
              <button
                key={w.code}
                type="button"
                onClick={() => setSelectedCode(w.code)}
                className={`rounded-xl border px-2.5 py-1 text-xs font-medium transition ${
                  selectedWarehouse?.code === w.code
                    ? 'border-cyan-400 bg-cyan-500/20 text-cyan-200'
                    : (w.riskLevel || '').toUpperCase() === 'CRITICAL'
                      ? 'border-rose-500/40 bg-rose-950/30 text-rose-200 hover:border-rose-400'
                      : 'border-slate-800 bg-slate-900/70 text-slate-300 hover:border-slate-600'
                }`}
              >
                {w.code} · {bi(w.cityFa, w.cityEn)}
              </button>
            ))}
          </div>
        </div>

        {/* Warehouse Detail Sidebar */}
        <div className="xl:col-span-4 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4">
          {selectedWarehouse ? (
            <>
              <div className="flex items-start justify-between gap-2 border-b border-slate-800 pb-3">
                <div>
                  <div className="flex items-center gap-2">
                    <MapPin className="h-4 w-4 text-cyan-400" />
                    <h2 className="text-sm font-bold text-slate-100">
                      {bi(selectedWarehouse.nameFa, selectedWarehouse.nameEn)}
                    </h2>
                  </div>
                  <div className="text-xs text-slate-400 mt-1 font-mono">
                    {selectedWarehouse.code} · {selectedWarehouse.warehouseType} ·{' '}
                    {bi(selectedWarehouse.cityFa, selectedWarehouse.cityEn)}
                  </div>
                </div>
                <RiskBadge level={selectedWarehouse.riskLevel} />
              </div>

              <div className="grid grid-cols-2 gap-3 text-xs">
                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
                  <div className="text-slate-400">{bi('اشغال ظرفیت', 'Utilization')}</div>
                  <div className="mt-1 text-base font-bold text-slate-100 tabular-nums">
                    {fmtPct(selectedWarehouse.utilizationPct)}
                  </div>
                  <div className="mt-2 h-1.5 w-full rounded-full bg-slate-800 overflow-hidden">
                    <div
                      className={`h-full rounded-full ${
                        selectedWarehouse.utilizationPct > 85
                          ? 'bg-amber-400'
                          : 'bg-emerald-400'
                      }`}
                      style={{ width: `${Math.min(100, selectedWarehouse.utilizationPct)}%` }}
                    />
                  </div>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
                  <div className="text-slate-400">{bi('موجودی فعلی', 'Current Stock')}</div>
                  <div className="mt-1 text-base font-bold text-emerald-300 tabular-nums">
                    {fmtCartons(selectedWarehouse.currentStockCartons)}
                  </div>
                  <div className="mt-1 text-[11px] text-slate-400">
                    {bi('ظرفیت:', 'Cap:')} {fmtCartons(selectedWarehouse.capacityCartons)}
                  </div>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
                  <div className="text-slate-400">{bi('هشدارهای باز', 'Open Alerts')}</div>
                  <div className="mt-1 text-base font-bold text-rose-300 flex items-center gap-1.5">
                    <AlertTriangle className="h-4 w-4" />
                    <span>{fmtNumber(selectedWarehouse.openAlerts, 0)}</span>
                  </div>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
                  <div className="text-slate-400">{bi('هزینه عملیاتی/کارتن', 'Op Cost/Carton')}</div>
                  <div className="mt-1 text-sm font-bold text-amber-300 tabular-nums">
                    {fmtCurrency(selectedWarehouse.operatingCostPerCartonToman)}
                  </div>
                </div>
              </div>

              {/* Active Corridors for Selected Hub */}
              <div className="space-y-2 border-t border-slate-800 pt-3">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-bold text-slate-200 flex items-center gap-1.5">
                    <Truck className="h-3.5 w-3.5 text-cyan-400" />
                    <span>{bi('کریدورها و مرسولات فعال این مرکز', 'Active Corridors & Shipments')}</span>
                  </h3>
                  <span className="text-[11px] text-slate-400">{activeCorridors.length}</span>
                </div>

                {activeCorridors.length === 0 ? (
                  <p className="text-xs text-slate-500 py-3">
                    {bi('مرسوله فعالی برای این انبار ثبت نشده است.', 'No active shipments for this hub.')}
                  </p>
                ) : (
                  <div className="space-y-2 max-h-56 overflow-y-auto pe-1">
                    {activeCorridors.map((s) => (
                      <div
                        key={s.id}
                        className="rounded-xl border border-slate-800 bg-slate-950/70 p-2.5 text-xs space-y-1"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-mono font-semibold text-cyan-300">
                            {s.sourceWarehouseCode} → {s.destinationWarehouseCode}
                          </span>
                          <StatusBadge status={s.status} />
                        </div>
                        <div className="flex items-center justify-between text-[11px] text-slate-400">
                          <span>
                            {s.productSku} · {fmtCartons(s.quantityCartons)}
                          </span>
                          <span className="text-amber-300">{fmtCurrency(s.transportCostToman)}</span>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div className="flex gap-2 pt-2">
                <Link
                  to="/warehouses"
                  className="flex-1 inline-flex items-center justify-center gap-1 rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs font-semibold text-slate-200 hover:border-cyan-500/50"
                >
                  <Warehouse className="h-3.5 w-3.5" />
                  <span>{bi('جزئیات انبارها', 'Hub Details')}</span>
                </Link>
                <Link
                  to="/optimization"
                  className="flex-1 inline-flex items-center justify-center gap-1 rounded-xl bg-cyan-500 px-3 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400"
                >
                  <span>{bi('بهینه‌سازی انتقال', 'Optimize Transfer')}</span>
                  <ArrowUpRight className="h-3.5 w-3.5" />
                </Link>
              </div>
            </>
          ) : null}
        </div>
      </div>
    </div>
  );
}
