import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Boxes, MapPin, RefreshCw, Truck, Warehouse } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, RiskBadge, StatusBadge } from '../components/ui/Badges';
import { EmptyState, PageHeader } from '../components/ui/PagePrimitives';

export function WarehousesPage() {
  const { bi, t, fmtCartons, fmtCurrency, fmtPct, fmtNumber } = usePreferences();
  const [selectedCode, setSelectedCode] = useState<string>('MSH');

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const detailQuery = useQuery({
    queryKey: ['warehouse-detail', selectedCode],
    queryFn: () => api.getWarehouseDetail(selectedCode),
    enabled: Boolean(selectedCode),
  });

  if (warehousesQuery.isLoading) return <LoadingState />;
  if (warehousesQuery.isError) {
    return <ErrorBanner error={warehousesQuery.error} onRetry={() => warehousesQuery.refetch()} />;
  }

  const warehouses = warehousesQuery.data || [];
  const detail = detailQuery.data;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.warehouses}
        subtitle={bi(
          'فهرست ۱۳ انبار و مرکز پخش منطقه‌ای ایران به همراه جزئیات موجودی برتر و مرسولات اخیر',
          'Directory of all 13 Iranian distribution hubs with live capacity utilization, top inventory SKUs & recent shipments',
        )}
        actions={
          <button
            type="button"
            onClick={() => {
              warehousesQuery.refetch();
              detailQuery.refetch();
            }}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        {/* 13 Warehouses Table */}
        <div className="xl:col-span-7 rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-start">
              <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                <tr>
                  <th className="px-4 py-3 text-start font-semibold">{bi('کد / نام انبار', 'Code / Hub')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('نوع', 'Type')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('موجودی / ظرفیت', 'Stock / Cap')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('اشغال', 'Util')}</th>
                  <th className="px-3 py-3 text-start font-semibold">{bi('هشدار', 'Alerts')}</th>
                  <th className="px-4 py-3 text-start font-semibold">{bi('ریسک', 'Risk')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {warehouses.map((wh) => {
                  const isSelected = wh.code === selectedCode;
                  return (
                    <tr
                      key={wh.code}
                      onClick={() => setSelectedCode(wh.code)}
                      className={`cursor-pointer transition ${
                        isSelected ? 'bg-cyan-500/15' : 'hover:bg-slate-800/50'
                      }`}
                    >
                      <td className="px-4 py-3">
                        <div className="font-bold text-slate-100">{bi(wh.nameFa, wh.nameEn)}</div>
                        <div className="text-[11px] text-slate-400 font-mono">
                          {wh.code} · {bi(wh.cityFa, wh.cityEn)}
                        </div>
                      </td>
                      <td className="px-3 py-3 font-mono text-[11px] text-slate-300">
                        {wh.warehouseType}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-200">
                        <div>{fmtCartons(wh.currentStockCartons)}</div>
                        <div className="text-[10px] text-slate-500">
                          / {fmtNumber(wh.capacityCartons, 0)}
                        </div>
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-200">
                        {fmtPct(wh.utilizationPct)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-rose-300 font-semibold">
                        {fmtNumber(wh.openAlerts, 0)}
                      </td>
                      <td className="px-4 py-3">
                        <RiskBadge level={wh.riskLevel} />
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>

        {/* Selected Warehouse Detail Panel */}
        <div className="xl:col-span-5 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-5">
          {detailQuery.isLoading ? (
            <LoadingState />
          ) : detailQuery.isError ? (
            <ErrorBanner error={detailQuery.error} onRetry={() => detailQuery.refetch()} />
          ) : !detail ? (
            <EmptyState message={bi('انباری را از جدول انتخاب کنید.', 'Select a warehouse from the table.')} />
          ) : (
            <>
              <div className="flex items-start justify-between gap-3 border-b border-slate-800 pb-3">
                <div>
                  <div className="flex items-center gap-2">
                    <Warehouse className="h-4 w-4 text-cyan-400" />
                    <h2 className="text-sm font-bold text-slate-100">
                      {bi(detail.nameFa, detail.nameEn)} ({detail.code})
                    </h2>
                  </div>
                  <p className="text-xs text-slate-400 mt-1 flex items-center gap-1.5">
                    <MapPin className="h-3.5 w-3.5" />
                    <span>
                      {bi(detail.cityFa, detail.cityEn)} · {detail.latitude.toFixed(2)},{' '}
                      {detail.longitude.toFixed(2)}
                    </span>
                  </p>
                </div>
                <RiskBadge level={detail.riskLevel} />
              </div>

              <div className="grid grid-cols-3 gap-2.5 text-xs">
                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-2.5">
                  <div className="text-slate-400">{bi('موجودی', 'Stock')}</div>
                  <div className="mt-1 font-bold text-emerald-300">
                    {fmtCartons(detail.currentStockCartons)}
                  </div>
                </div>
                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-2.5">
                  <div className="text-slate-400">{bi('ظرفیت', 'Capacity')}</div>
                  <div className="mt-1 font-bold text-slate-100">
                    {fmtCartons(detail.capacityCartons)}
                  </div>
                </div>
                <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-2.5">
                  <div className="text-slate-400">{bi('هزینه/کارتن', 'Cost/Ctn')}</div>
                  <div className="mt-1 font-bold text-amber-300">
                    {fmtCurrency(detail.operatingCostPerCartonToman)}
                  </div>
                </div>
              </div>

              {/* Top Inventory Items */}
              <div className="space-y-2">
                <h3 className="text-xs font-bold text-slate-200 flex items-center gap-1.5">
                  <Boxes className="h-3.5 w-3.5 text-emerald-400" />
                  <span>{bi('اقلام کلیدی موجودی انبار', 'Top Inventory Items')}</span>
                </h3>
                {(detail.topInventoryItems || []).length === 0 ? (
                  <p className="text-xs text-slate-500">
                    {bi('اقلام موجودی ثبت نشده است.', 'No inventory items returned.')}
                  </p>
                ) : (
                  <div className="space-y-2 max-h-52 overflow-y-auto pe-1">
                    {detail.topInventoryItems!.slice(0, 8).map((item) => (
                      <div
                        key={item.id}
                        className="rounded-xl border border-slate-800 bg-slate-950/70 p-2.5 text-xs flex items-center justify-between gap-2"
                      >
                        <div className="min-w-0">
                          <div className="font-semibold text-slate-100 truncate">
                            {bi(item.productNameFa, item.productNameEn) || item.productSku}
                          </div>
                          <div className="text-[11px] text-slate-400 font-mono">
                            {item.productSku} · {bi('در دسترس:', 'Avail:')}{' '}
                            {fmtNumber(item.availableCartons, 0)} · {bi('ذخیره احتیاطی:', 'Safety:')}{' '}
                            {fmtNumber(item.safetyStockCartons, 0)}
                          </div>
                        </div>
                        <RiskBadge level={item.riskLevel} />
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Recent Shipments */}
              <div className="space-y-2">
                <h3 className="text-xs font-bold text-slate-200 flex items-center gap-1.5">
                  <Truck className="h-3.5 w-3.5 text-cyan-400" />
                  <span>{bi('مرسولات اخیر ورودی / خروجی', 'Recent Shipments')}</span>
                </h3>
                {(() => {
                  const recent =
                    detail.recentShipments ||
                    [...(detail.inboundShipments || []), ...(detail.outboundShipments || [])];
                  if (recent.length === 0) {
                    return (
                      <p className="text-xs text-slate-500">
                        {bi('مرسوله‌ای برای این انبار یافت نشد.', 'No recent shipments found.')}
                      </p>
                    );
                  }
                  return (
                    <div className="space-y-2 max-h-48 overflow-y-auto pe-1">
                      {recent.slice(0, 6).map((s) => (
                        <div
                          key={s.id}
                          className="rounded-xl border border-slate-800 bg-slate-950/70 p-2.5 text-xs flex items-center justify-between gap-2"
                        >
                          <div>
                            <div className="font-mono text-cyan-300 font-semibold">
                              {s.shipmentCode} ({s.sourceWarehouseCode} → {s.destinationWarehouseCode})
                            </div>
                            <div className="text-[11px] text-slate-400">
                              {s.productSku} · {fmtCartons(s.quantityCartons)} ·{' '}
                              {fmtCurrency(s.transportCostToman)}
                            </div>
                          </div>
                          <StatusBadge status={s.status} />
                        </div>
                      ))}
                    </div>
                  );
                })()}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
