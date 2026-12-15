import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, CheckCircle2, RefreshCw, Upload } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, RiskBadge } from '../components/ui/Badges';
import { EmptyState, ModalShell, PageHeader, PaginationBar } from '../components/ui/PagePrimitives';

const SAMPLE_CSV = `warehouse_code,product_sku,on_hand_cartons,reserved_cartons,safety_stock_cartons
THR-C,PRD-001,18500,1200,3000
SMN,PRD-001,6200,300,1000
MSH,PRD-001,950,150,2500`;

export function InventoryPage() {
  const { bi, t, fmtNumber } = usePreferences();
  const queryClient = useQueryClient();

  const [warehouseCode, setWarehouseCode] = useState('');
  const [riskOnly, setRiskOnly] = useState(false);
  const [page, setPage] = useState(0);
  const size = 25;

  const [csvOpen, setCsvOpen] = useState(false);
  const [csvContent, setCsvContent] = useState(SAMPLE_CSV);
  const [importSuccess, setImportSuccess] = useState<string | null>(null);

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const inventoryQuery = useQuery({
    queryKey: ['inventory', { warehouseCode, riskOnly, page, size }],
    queryFn: () =>
      api.getInventory({
        warehouseCode: warehouseCode || undefined,
        riskOnly: riskOnly || undefined,
        page,
        size,
      }),
  });

  const importMutation = useMutation({
    mutationFn: (content: string) => api.importInventoryCsv({ csvContent: content }),
    onSuccess: (res) => {
      setImportSuccess(
        bi(
          `${res.importedCount} ردیف موجودی با موفقیت از طریق ${res.provider} وارد شد.`,
          `Imported ${res.importedCount} inventory rows via ${res.provider}.`,
        ),
      );
      queryClient.invalidateQueries({ queryKey: ['inventory'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
  });

  const data = inventoryQuery.data;
  const items = data?.items || [];

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.inventory}
        subtitle={bi(
          'پایش موجودی در دسترس، رزرو شده، ذخیره احتیاطی، ظرفیت قابل انتقال و ریسک کمبود انبارها',
          'Real-time inventory monitoring across hubs — available, reserved, safety stock, transferable cartons & stockout risk',
        )}
        actions={
          <>
            <button
              type="button"
              onClick={() => {
                setImportSuccess(null);
                setCsvOpen(true);
              }}
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 transition"
            >
              <Upload className="h-3.5 w-3.5" />
              <span>{bi('ورود موجودی CSV', 'Import CSV')}</span>
            </button>
            <button
              type="button"
              onClick={() => inventoryQuery.refetch()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>{t.refresh}</span>
            </button>
          </>
        }
      />

      {/* Filters */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-800 bg-slate-900/75 p-4">
        <div className="flex flex-wrap items-center gap-3">
          <select
            value={warehouseCode}
            onChange={(e) => {
              setWarehouseCode(e.target.value);
              setPage(0);
            }}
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
              checked={riskOnly}
              onChange={(e) => {
                setRiskOnly(e.target.checked);
                setPage(0);
              }}
              className="rounded border-slate-600 bg-slate-900 text-rose-500"
            />
            <AlertTriangle className="h-3.5 w-3.5 text-rose-400" />
            <span>{bi('فقط اقلام دارای ریسک کمبود', 'Stockout Risk Only')}</span>
          </label>
        </div>

        <div className="text-xs text-slate-400">
          {t.totalRecords}: <strong className="text-slate-100">{fmtNumber(data?.total || 0, 0)}</strong>
        </div>
      </div>

      {inventoryQuery.isLoading ? (
        <LoadingState />
      ) : inventoryQuery.isError ? (
        <ErrorBanner error={inventoryQuery.error} onRetry={() => inventoryQuery.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState message={bi('رکورد موجودی با این فیلتر یافت نشد.', 'No inventory records found.')} />
      ) : (
        <>
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-xs text-start">
                <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="px-4 py-3 text-start font-semibold">{bi('انبار', 'Warehouse')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('کالا (SKU)', 'Product')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('در دسترس', 'Available')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('رزرو', 'Reserved')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('ذخیره احتیاطی', 'Safety Stock')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('قابل انتقال', 'Transferable')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('تقاضای ۷ روزه', '7d Demand')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('کمبود پیش‌بینی', 'Shortage')}</th>
                    <th className="px-4 py-3 text-start font-semibold">{bi('ریسک', 'Risk')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {items.map((item) => (
                    <tr key={item.id} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3">
                        <div className="font-mono font-bold text-cyan-300">{item.warehouseCode}</div>
                        <div className="text-[11px] text-slate-400">
                          {bi(item.warehouseNameFa, item.warehouseNameEn)}
                        </div>
                      </td>
                      <td className="px-3 py-3">
                        <div className="font-semibold text-slate-100">
                          {bi(item.productNameFa, item.productNameEn) || item.productSku}
                        </div>
                        <div className="text-[11px] font-mono text-slate-400">{item.productSku}</div>
                      </td>
                      <td className="px-3 py-3 tabular-nums font-semibold text-emerald-300">
                        {fmtNumber(item.availableCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-300">
                        {fmtNumber(item.reservedCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-amber-300">
                        {fmtNumber(item.safetyStockCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-cyan-300">
                        {fmtNumber(item.transferableCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-200">
                        {fmtNumber(item.predicted7dDemandCartons, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums font-bold text-rose-300">
                        {item.projectedShortageCartons > 0
                          ? fmtNumber(item.projectedShortageCartons, 0)
                          : '—'}
                      </td>
                      <td className="px-4 py-3">
                        <RiskBadge level={item.riskLevel} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <PaginationBar
            page={page}
            size={size}
            total={data?.total || items.length}
            onPageChange={setPage}
          />
        </>
      )}

      {/* CSV Import Modal */}
      <ModalShell
        open={csvOpen}
        onClose={() => setCsvOpen(false)}
        title={bi('ورود دسته‌ای موجودی از فایل CSV (CSV ERP Connector)', 'Bulk Inventory CSV Import')}
      >
        <div className="space-y-4">
          <p className="text-xs text-slate-400">
            {bi(
              'ستون‌های مجاز: warehouse_code, product_sku, on_hand_cartons, reserved_cartons, safety_stock_cartons',
              'Supported columns: warehouse_code, product_sku, on_hand_cartons, reserved_cartons, safety_stock_cartons',
            )}
          </p>

          {importMutation.isError && <ErrorBanner error={importMutation.error} />}

          {importSuccess && (
            <div className="flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3 text-xs text-emerald-200">
              <CheckCircle2 className="h-4 w-4 shrink-0" />
              <span>{importSuccess}</span>
            </div>
          )}

          <textarea
            rows={7}
            value={csvContent}
            onChange={(e) => setCsvContent(e.target.value)}
            dir="ltr"
            className="w-full rounded-xl border border-slate-700 bg-slate-950 p-3 font-mono text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
          />

          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCsvOpen(false)}
              className="rounded-xl border border-slate-700 px-4 py-2 text-xs text-slate-300 hover:bg-slate-800"
            >
              {bi('بستن', 'Close')}
            </button>
            <button
              type="button"
              disabled={importMutation.isPending || !csvContent.trim()}
              onClick={() => importMutation.mutate(csvContent)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-50"
            >
              <Upload className="h-3.5 w-3.5" />
              <span>
                {importMutation.isPending
                  ? bi('در حال بارگذاری...', 'Importing...')
                  : bi('ثبت و بروزرسانی موجودی', 'Import Inventory CSV')}
              </span>
            </button>
          </div>
        </div>
      </ModalShell>
    </div>
  );
}
