import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Search, Snowflake, Sparkles, Thermometer } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState } from '../components/ui/Badges';
import { EmptyState, PageHeader, PaginationBar } from '../components/ui/PagePrimitives';

const CATEGORIES = [
  { code: '', fa: 'همه دسته‌بندی‌ها', en: 'All Categories' },
  { code: 'BEV', fa: 'نوشیدنی‌ها (BEV)', en: 'Beverages (BEV)' },
  { code: 'DRY', fa: 'لبنیات (DRY)', en: 'Dairy (DRY)' },
  { code: 'SNK', fa: 'تنقلات (SNK)', en: 'Snacks (SNK)' },
  { code: 'DET', fa: 'شوینده و بهداشتی (DET)', en: 'Detergents (DET)' },
  { code: 'GRN', fa: 'غلات و کالاهای اساسی (GRN)', en: 'Grains & Staples (GRN)' },
];

export function ProductsPage() {
  const { bi, t, fmtCurrency, fmtNumber, fmtPct } = usePreferences();
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
  const [page, setPage] = useState(0);
  const size = 25;

  const productsQuery = useQuery({
    queryKey: ['products', { page, size, category, search }],
    queryFn: () =>
      api.getProducts({
        page,
        size,
        category: category || undefined,
        search: search.trim() || undefined,
      }),
  });

  const data = productsQuery.data;
  const items = data?.items || [];

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.products}
        subtitle={bi(
          'کاتالوگ ۱۰۰ کالای مصنوعی FMCG با فیلتر دسته‌بندی، قیمت تومان/ریال، وضعیت پروموشن و نیازمندی زنجیره سرد',
          'Catalog of 100 synthetic FMCG SKUs with search, category filters, promo badges, Toman/Rial pricing & cold-chain indicators',
        )}
      />

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-slate-800 bg-slate-900/75 p-4">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="pointer-events-none absolute top-1/2 start-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            placeholder={bi('جستجو بر اساس SKU یا نام کالا...', 'Search by SKU or product name...')}
            className="w-full rounded-xl border border-slate-700 bg-slate-950 ps-9 pe-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
          />
        </div>
        <select
          value={category}
          onChange={(e) => {
            setCategory(e.target.value);
            setPage(0);
          }}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          {CATEGORIES.map((c) => (
            <option key={c.code} value={c.code}>
              {bi(c.fa, c.en)}
            </option>
          ))}
        </select>
      </div>

      {productsQuery.isLoading ? (
        <LoadingState />
      ) : productsQuery.isError ? (
        <ErrorBanner error={productsQuery.error} onRetry={() => productsQuery.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState message={bi('کالایی با این فیلتر یافت نشد.', 'No products match your filter.')} />
      ) : (
        <>
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-xs text-start">
                <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="px-4 py-3 text-start font-semibold">SKU</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('نام کالا', 'Product')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('دسته‌بندی', 'Category')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('قیمت واحد', 'Unit Price')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('تعداد/کارتن', 'Units/Ctn')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('وزن کارتن', 'Weight')}</th>
                    <th className="px-4 py-3 text-start font-semibold">{bi('ویژگی‌ها', 'Attributes')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {items.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3 font-mono font-semibold text-cyan-300">{p.sku}</td>
                      <td className="px-3 py-3">
                        <div className="font-semibold text-slate-100">{bi(p.nameFa, p.nameEn)}</div>
                        <div className="text-[11px] text-slate-500">{bi(p.nameEn, p.nameFa)}</div>
                      </td>
                      <td className="px-3 py-3 text-slate-300">
                        {bi(p.categoryNameFa, p.categoryNameEn)}
                      </td>
                      <td className="px-3 py-3 tabular-nums font-semibold text-emerald-300">
                        {fmtCurrency(p.unitPriceToman)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-200">
                        {fmtNumber(p.unitsPerCarton, 0)}
                      </td>
                      <td className="px-3 py-3 tabular-nums text-slate-300">
                        {fmtNumber(p.weightKgPerCarton, 1)} kg
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          {p.promoActive && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-amber-500/40 bg-amber-500/15 px-2 py-0.5 text-[10px] font-semibold text-amber-300">
                              <Sparkles className="h-3 w-3" />
                              {bi('پروموشن', 'Promo')} -{fmtPct(p.promoDiscountPct, 0)}
                            </span>
                          )}
                          {p.coldChainRequired && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-cyan-500/40 bg-cyan-500/15 px-2 py-0.5 text-[10px] font-semibold text-cyan-300">
                              <Snowflake className="h-3 w-3" />
                              {bi('زنجیره سرد', 'Cold-Chain')}
                            </span>
                          )}
                          {p.perishable && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-rose-500/35 bg-rose-500/10 px-2 py-0.5 text-[10px] font-semibold text-rose-300">
                              <Thermometer className="h-3 w-3" />
                              {bi('فاسدشدنی', 'Perishable')}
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

          <PaginationBar
            page={page}
            size={size}
            total={data?.total || items.length}
            onPageChange={setPage}
          />
        </>
      )}
    </div>
  );
}
