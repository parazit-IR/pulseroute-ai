import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Code2, RefreshCw } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import type { AuditLogDto } from '../types/api';
import { ErrorBanner, LoadingState } from '../components/ui/Badges';
import { EmptyState, ModalShell, PageHeader, PaginationBar } from '../components/ui/PagePrimitives';

const CATEGORIES = [
  '',
  'AUTH',
  'APPROVAL',
  'RECOMMENDATION',
  'OPTIMIZATION',
  'AI_AGENT',
  'INVENTORY',
  'SIMULATION',
  'PROVIDER',
  'KNOWLEDGE',
];

export function AuditPage() {
  const { bi, t, fmtDate } = usePreferences();
  const [category, setCategory] = useState('');
  const [page, setPage] = useState(0);
  const [selectedLog, setSelectedLog] = useState<AuditLogDto | null>(null);
  const size = 25;

  const auditQuery = useQuery({
    queryKey: ['audit', { category, page, size }],
    queryFn: () =>
      api.getAuditLogs({
        category: category || undefined,
        page,
        size,
      }),
  });

  const data = auditQuery.data;
  const items = data?.items || [];

  const prettyJson = (raw: string) => {
    try {
      return JSON.stringify(JSON.parse(raw), null, 2);
    } catch {
      return raw || '{}';
    }
  };

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.audit}
        subtitle={bi(
          'ثبت تغییرناپذیر تمامی رویدادهای احراز هویت، تأیید مدیر، ابزارهای هوش مصنوعی و تغییرات سیستم با شناسه همبستگی',
          'Immutable append-only audit trail with correlation IDs, actor roles, entity metadata & JSON payload inspector',
        )}
        actions={
          <button
            type="button"
            onClick={() => auditQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      {/* Filter */}
      <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-slate-800 bg-slate-900/75 p-4">
        <select
          value={category}
          onChange={(e) => {
            setCategory(e.target.value);
            setPage(0);
          }}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          <option value="">{t.allCategories}</option>
          {CATEGORIES.filter(Boolean).map((c) => (
            <option key={c} value={c}>
              {c}
            </option>
          ))}
        </select>
      </div>

      {auditQuery.isLoading ? (
        <LoadingState />
      ) : auditQuery.isError ? (
        <ErrorBanner error={auditQuery.error} onRetry={() => auditQuery.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState message={bi('رکورد ممیزی یافت نشد.', 'No audit logs found.')} />
      ) : (
        <>
          <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-xs text-start">
                <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="px-4 py-3 text-start font-semibold">{bi('زمان', 'Timestamp')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('دسته / اقدام', 'Category / Action')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('کاربر / نقش', 'Actor / Role')}</th>
                    <th className="px-3 py-3 text-start font-semibold">{bi('موجودیت', 'Entity')}</th>
                    <th className="px-3 py-3 text-start font-semibold">Correlation ID</th>
                    <th className="px-4 py-3 text-start font-semibold">{bi('جزئیات JSON', 'Details')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/70">
                  {items.map((log) => (
                    <tr key={log.id} className="hover:bg-slate-800/40 transition">
                      <td className="px-4 py-3 text-slate-400 whitespace-nowrap">
                        {fmtDate(log.createdAt)}
                      </td>
                      <td className="px-3 py-3">
                        <span className="rounded bg-indigo-500/15 border border-indigo-500/30 px-1.5 py-0.5 font-mono text-[10px] text-indigo-300 me-1.5">
                          {log.eventCategory}
                        </span>
                        <span className="font-semibold text-slate-100">{log.action}</span>
                      </td>
                      <td className="px-3 py-3">
                        <span className="font-semibold text-slate-200">{log.actorUsername}</span>
                        <span className="ms-1.5 rounded bg-slate-800 px-1.5 py-0.5 font-mono text-[10px] text-cyan-300">
                          {log.actorRole}
                        </span>
                      </td>
                      <td className="px-3 py-3 font-mono text-slate-300">
                        {log.entityType}:{log.entityId}
                      </td>
                      <td className="px-3 py-3 font-mono text-[11px] text-slate-400 max-w-[160px] truncate">
                        {log.correlationId}
                      </td>
                      <td className="px-4 py-3">
                        <button
                          type="button"
                          onClick={() => setSelectedLog(log)}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1 text-[11px] text-cyan-300 hover:border-cyan-500/50"
                        >
                          <Code2 className="h-3 w-3" />
                          <span>JSON</span>
                        </button>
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

      {/* JSON Inspector Modal */}
      <ModalShell
        open={Boolean(selectedLog)}
        onClose={() => setSelectedLog(null)}
        title={
          selectedLog
            ? `Audit #${selectedLog.id} · ${selectedLog.eventCategory} / ${selectedLog.action}`
            : ''
        }
      >
        {selectedLog && (
          <div className="space-y-3 text-xs">
            <div className="grid grid-cols-2 gap-2 rounded-xl border border-slate-800 bg-slate-950 p-3 font-mono">
              <div>
                <span className="text-slate-500">Actor:</span> {selectedLog.actorUsername} (
                {selectedLog.actorRole})
              </div>
              <div>
                <span className="text-slate-500">Entity:</span> {selectedLog.entityType}:
                {selectedLog.entityId}
              </div>
              <div className="col-span-2">
                <span className="text-slate-500">Correlation-ID:</span> {selectedLog.correlationId}
              </div>
            </div>
            <pre
              dir="ltr"
              className="rounded-xl border border-slate-800 bg-slate-950 p-4 text-[11px] text-emerald-300 overflow-x-auto max-h-96"
            >
              {prettyJson(selectedLog.detailsJson)}
            </pre>
          </div>
        )}
      </ModalShell>
    </div>
  );
}
