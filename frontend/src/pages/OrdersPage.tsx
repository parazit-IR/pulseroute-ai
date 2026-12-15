import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Plus, RefreshCw, Sparkles } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, StatusBadge } from '../components/ui/Badges';
import { EmptyState, ModalShell, PageHeader, PaginationBar } from '../components/ui/PagePrimitives';

export function OrdersPage() {
  const { bi, t, fmtCurrency, fmtNumber, fmtDate } = usePreferences();
  const queryClient = useQueryClient();

  const [warehouseCode, setWarehouseCode] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const size = 25;

  const [createOpen, setCreateOpen] = useState(false);
  const [customerCode, setCustomerCode] = useState('CUST-MSH-001');
  const [orderWh, setOrderWh] = useState('MSH');
  const [orderSku, setOrderSku] = useState('PRD-001');
  const [orderedCartons, setOrderedCartons] = useState(120);
  const [createdMsg, setCreatedMsg] = useState<string | null>(null);

  const warehousesQuery = useQuery({
    queryKey: ['warehouses'],
    queryFn: api.getWarehouses,
  });

  const ordersQuery = useQuery({
    queryKey: ['orders', { warehouseCode, status, page, size }],
    queryFn: () =>
      api.getOrders({
        warehouseCode: warehouseCode || undefined,
        status: status || undefined,
        page,
        size,
      }),
  });

  const createMutation = useMutation({
    mutationFn: api.createOrder,
    onSuccess: (order) => {
      setCreatedMsg(
        bi(
          `سفارش ${order.orderNumber} با وضعیت ${order.status} ثبت شد.`,
          `Order ${order.orderNumber} created with status ${order.status}.`,
        ),
      );
      queryClient.invalidateQueries({ queryKey: ['orders'] });
      queryClient.invalidateQueries({ queryKey: ['inventory'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
  });

  const data = ordersQuery.data;
  const items = data?.items || [];

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.orders}
        subtitle={bi(
          'مدیریت سفارش‌های فروشگاهی و خرده‌فروشی، وضعیت تأمین و ثبت سفارش جدید',
          'Customer & retail order monitoring with fulfillment shortfall tracking and new order creation',
        )}
        actions={
          <>
            <button
              type="button"
              onClick={() => {
                setCreatedMsg(null);
                setCreateOpen(true);
              }}
              className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-400 transition"
            >
              <Plus className="h-4 w-4" />
              <span>{bi('ثبت سفارش جدید', 'Create Order')}</span>
            </button>
            <button
              type="button"
              onClick={() => ordersQuery.refetch()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span>{t.refresh}</span>
            </button>
          </>
        }
      />

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-slate-800 bg-slate-900/75 p-4">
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

        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value);
            setPage(0);
          }}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          <option value="">{t.allStatuses}</option>
          <option value="FULFILLED">FULFILLED</option>
          <option value="PARTIAL">PARTIAL</option>
          <option value="STOCKOUT">STOCKOUT</option>
        </select>
      </div>

      {ordersQuery.isLoading ? (
        <LoadingState />
      ) : ordersQuery.isError ? (
        <ErrorBanner error={ordersQuery.error} onRetry={() => ordersQuery.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState message={bi('سفارشی با این فیلتر یافت نشد.', 'No orders match your filter.')} />
      ) : (
        <>
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-xs text-start">
                <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="px-4 py-3 text-start font-semibold">{bi('شماره سفارش', 'Order #')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('مشتری', 'Customer')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('انبار / کالا', 'Hub / SKU')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('سفارش / تأمین', 'Ordered / Fulfilled')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('کسری', 'Shortfall')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('مبلغ کل', 'Total Amount')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('تاریخ', 'Date')}</th>
                    <th className="px-4 py-3 text-start font-semibold">{bi('وضعیت', 'Status')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {items.map((ord) => (
                    <tr key={ord.id} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3 font-mono font-semibold text-cyan-300">
                        <div>{ord.orderNumber}</div>
                        {ord.promoApplied && (
                          <span className="inline-flex items-center gap-0.5 text-[10px] text-amber-300">
                            <Sparkles className="h-2.5 w-2.5" /> Promo
                          </span>
                        )}
                      </td>
                      <td className="px-3 py-3">
                        <div className="font-semibold text-slate-100">
                          {bi(ord.customerNameFa, ord.customerNameEn)}
                        </div>
                        <div className="text-[11px] font-mono text-slate-400">{ord.customerCode}</div>
                      </td>
                      <td className="px-3 py-3 font-mono text-slate-200">
                        {ord.warehouseCode} · {ord.productSku}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-200">
                        {fmtNumber(ord.orderedCartons, 0)} /{' '}
                        <span className="text-emerald-300">{fmtNumber(ord.fulfilledCartons, 0)}</span>
                      </td>
                      <td className="px-3 py-3 tabular-nums font-bold text-rose-300">
                        {ord.stockoutShortfallCartons > 0
                          ? fmtNumber(ord.stockoutShortfallCartons, 0)
                          : '—'}
                      </td>
                      <td className="px-3 py-3 tabular-nums font-semibold text-amber-300">
                        {fmtCurrency(ord.totalAmountToman)}
                      </td>
                      <td className="px-3 py-3 text-slate-400">{fmtDate(ord.orderDate)}</td>
                      <td className="px-4 py-3">
                        <StatusBadge status={ord.status} />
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

      {/* Create Order Modal */}
      <ModalShell
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title={bi('ثبت سفارش جدید مشتری', 'Create New Customer Order')}
      >
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate({
              customerCode: customerCode.trim(),
              warehouseCode: orderWh,
              productSku: orderSku.trim(),
              orderedCartons: Number(orderedCartons),
            });
          }}
        >
          {createMutation.isError && <ErrorBanner error={createMutation.error} />}
          {createdMsg && (
            <div className="flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3 text-xs text-emerald-200">
              <CheckCircle2 className="h-4 w-4 shrink-0" />
              <span>{createdMsg}</span>
            </div>
          )}

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('کد مشتری', 'Customer Code')}
              </label>
              <input
                type="text"
                value={customerCode}
                onChange={(e) => setCustomerCode(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('انبار تأمین‌کننده', 'Fulfillment Warehouse')}
              </label>
              <select
                value={orderWh}
                onChange={(e) => setOrderWh(e.target.value)}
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
                value={orderSku}
                onChange={(e) => setOrderSku(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">
                {bi('تعداد کارتن', 'Ordered Cartons')}
              </label>
              <input
                type="number"
                min={1}
                value={orderedCartons}
                onChange={(e) => setOrderedCartons(Number(e.target.value))}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 focus:border-cyan-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="rounded-xl border border-slate-700 px-4 py-2 text-xs text-slate-300 hover:bg-slate-800"
            >
              {bi('بستن', 'Close')}
            </button>
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="rounded-xl bg-emerald-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-400 disabled:opacity-50"
            >
              {createMutation.isPending
                ? bi('در حال ثبت...', 'Submitting...')
                : bi('ثبت سفارش', 'Submit Order')}
            </button>
          </div>
        </form>
      </ModalShell>
    </div>
  );
}
