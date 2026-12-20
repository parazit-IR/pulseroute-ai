import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Ban,
  Bot,
  CheckCircle2,
  CheckSquare,
  RefreshCw,
  Send,
  ShieldAlert,
  XCircle,
} from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { usePreferences } from '../context/PreferencesContext';
import type { RecommendationDto } from '../types/api';
import { ErrorBanner, FeasibilityBadge, LoadingState, StatusBadge } from '../components/ui/Badges';
import { EmptyState, PageHeader } from '../components/ui/PagePrimitives';

export function ApprovalsPage() {
  const { canApprove } = useAuth();
  const { bi, t, fmtCartons, fmtCurrency, fmtDate, fmtHours } = usePreferences();
  const queryClient = useQueryClient();

  const [comments, setComments] = useState<Record<number, string>>({});
  const [actionBanner, setActionBanner] = useState<string | null>(null);

  const approvalsQuery = useQuery({
    queryKey: ['approvals'],
    queryFn: api.getApprovals,
  });

  const recsQuery = useQuery({
    queryKey: ['recommendations'],
    queryFn: () => api.getRecommendations(),
  });

  const invalidateAll = () => {
    queryClient.invalidateQueries({ queryKey: ['approvals'] });
    queryClient.invalidateQueries({ queryKey: ['recommendations'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    queryClient.invalidateQueries({ queryKey: ['inventory'] });
    queryClient.invalidateQueries({ queryKey: ['shipments'] });
    queryClient.invalidateQueries({ queryKey: ['audit'] });
  };

  const approveMutation = useMutation({
    mutationFn: ({ rec, comment }: { rec: RecommendationDto; comment: string }) =>
      api.approveRecommendation(rec.id, {
        expectedVersion: rec.version,
        comment: comment || 'Approved via HITL console',
      }),
    onSuccess: (updated) => {
      setActionBanner(
        bi(
          `پیشنهاد ${updated.recommendationCode} تأیید و با وضعیت ${updated.status} اجرا شد.`,
          `Recommendation ${updated.recommendationCode} approved and transitioned to ${updated.status}.`,
        ),
      );
      invalidateAll();
    },
  });

  const rejectMutation = useMutation({
    mutationFn: ({ rec, reason }: { rec: RecommendationDto; reason: string }) =>
      api.rejectRecommendation(rec.id, {
        expectedVersion: rec.version,
        reason: reason || 'Rejected by Logistics Manager',
      }),
    onSuccess: (updated) => {
      setActionBanner(
        bi(
          `پیشنهاد ${updated.recommendationCode} رد شد.`,
          `Recommendation ${updated.recommendationCode} was rejected.`,
        ),
      );
      invalidateAll();
    },
  });

  const submitMutation = useMutation({
    mutationFn: (id: number) => api.submitRecommendation(id),
    onSuccess: () => invalidateAll(),
  });

  const cancelMutation = useMutation({
    mutationFn: (id: number) => api.cancelRecommendation(id),
    onSuccess: () => invalidateAll(),
  });

  const pending = approvalsQuery.data?.pending || [];
  const history = approvalsQuery.data?.history || [];
  const drafts = (recsQuery.data || []).filter((r) => r.status === 'DRAFT');

  const activeError =
    approveMutation.error ||
    rejectMutation.error ||
    submitMutation.error ||
    cancelMutation.error;

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.approvals}
        subtitle={bi(
          'کارتابل تأیید انسانی در حلقه (HITL) — بررسی، تأیید یا رد پیشنهادهای انتقال موجودی هوش مصنوعی و OR-Tools',
          'Human-in-the-Loop (HITL) decision queue — review, approve & execute or reject AI/OR-Tools transfer recommendations',
        )}
        actions={
          <button
            type="button"
            onClick={() => {
              approvalsQuery.refetch();
              recsQuery.refetch();
            }}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      {!canApprove && (
        <div className="flex items-center gap-2.5 rounded-xl border border-amber-500/40 bg-amber-950/25 p-3.5 text-xs text-amber-200">
          <ShieldAlert className="h-4 w-4 shrink-0 text-amber-400" />
          <span>
            {bi(
              'نقش فعلی شما مجوز تأیید/رد نهایی ندارد. برای اجرای تأیید HITL از منوی کناری به نقش manager یا admin سوئیچ کنید.',
              'Your current role does not have HITL approval authority. Switch to manager or admin in the sidebar to approve/reject.',
            )}
          </span>
        </div>
      )}

      {actionBanner && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3.5 text-xs text-emerald-200">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{actionBanner}</span>
        </div>
      )}

      {Boolean(activeError) && <ErrorBanner error={activeError} />}

      {approvalsQuery.isLoading ? (
        <LoadingState />
      ) : approvalsQuery.isError ? (
        <ErrorBanner error={approvalsQuery.error} onRetry={() => approvalsQuery.refetch()} />
      ) : (
        <>
          {/* Pending Queue */}
          <div className="space-y-3">
            <h2 className="text-sm font-bold text-slate-100 flex items-center gap-2">
              <CheckSquare className="h-4 w-4 text-amber-400" />
              <span>
                {bi('صف پیشنهادهای در انتظار تأیید مدیر', 'Pending Manager Approval Queue')} (
                {pending.length})
              </span>
            </h2>

            {pending.length === 0 ? (
              <EmptyState
                message={bi(
                  'در حال حاضر پیشنهادی در صف انتظار تأیید وجود ندارد.',
                  'No recommendations currently awaiting manager approval.',
                )}
              />
            ) : (
              <div className="space-y-4">
                {pending.map((rec) => (
                  <div
                    key={rec.id}
                    className={`rounded-2xl border bg-slate-900/85 p-5 space-y-4 ${
                      rec.policyInvalidated ? 'border-rose-500/55 bg-rose-950/15' : 'border-amber-500/30'
                    }`}
                  >
                    {rec.policyInvalidated && (
                      <div
                        role="alert"
                        data-testid="policy-invalidated-banner"
                        className="rounded-xl border border-rose-500/50 bg-rose-950/45 p-3.5 text-xs text-rose-100 space-y-1.5"
                      >
                        <div className="flex flex-wrap items-center gap-2 font-bold text-rose-200">
                          <Ban className="h-4 w-4 text-rose-400 shrink-0" />
                          <span className="inline-flex items-center rounded-md border border-rose-500/50 bg-rose-500/25 px-2 py-0.5 text-[11px] font-bold text-rose-100">
                            {t.policy.invalidatedBadge}
                          </span>
                          <span>
                            {bi(
                              'اجرای این پیشنهاد به دلیل تغییر قوانین سازمانی مسدود شده است.',
                              'Execution of this recommendation is blocked due to an organizational policy update.',
                            )}
                          </span>
                        </div>
                        {rec.policyInvalidationReason && (
                          <p className="text-rose-200/90 leading-relaxed">
                            {rec.policyInvalidationReason}
                          </p>
                        )}
                      </div>
                    )}

                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-mono text-sm font-bold text-cyan-300">
                            {rec.recommendationCode}
                          </span>
                          <StatusBadge status={rec.status} />
                          {rec.policyInvalidated && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-rose-500/50 bg-rose-500/20 px-2.5 py-0.5 text-[10px] font-bold text-rose-200">
                              <Ban className="h-3 w-3" />
                              {t.policy.invalidatedBadge}
                            </span>
                          )}
                          {rec.feasibilityStatus && (
                            <FeasibilityBadge status={rec.feasibilityStatus} />
                          )}
                          {rec.createdByAi && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-indigo-500/40 bg-indigo-500/15 px-2 py-0.5 text-[10px] font-semibold text-indigo-200">
                              <Bot className="h-3 w-3" />
                              {bi('تولید شده توسط هوش مصنوعی', 'AI-Generated')}
                            </span>
                          )}
                        </div>
                        <p className="text-xs text-slate-300 leading-relaxed">
                          {bi(rec.rationaleFa, rec.rationaleEn)}
                        </p>
                        {(rec.unfulfilledShortageCartons ?? 0) > 0 && (
                          <p className="text-[11px] font-semibold text-rose-300">
                            {t.policy.remainingShortage}:{' '}
                            {fmtCartons(rec.unfulfilledShortageCartons)}
                          </p>
                        )}
                      </div>

                      <div className="text-end text-xs">
                        <div className="text-slate-400">
                          {bi('ایجاد توسط:', 'Created by:')} <strong>{rec.createdBy}</strong>
                        </div>
                        <div className="text-[11px] text-slate-500">{fmtDate(rec.createdAt)}</div>
                      </div>
                    </div>

                    {/* Financial & Volume Summary */}
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
                      <div className="rounded-xl border border-slate-800 bg-slate-950/75 p-3">
                        <div className="text-slate-400">{bi('مقصد / کالا', 'Destination / SKU')}</div>
                        <div className="mt-1 font-mono font-bold text-slate-100">
                          {rec.destinationWarehouseCode} · {rec.productSku}
                        </div>
                      </div>
                      <div className="rounded-xl border border-slate-800 bg-slate-950/75 p-3">
                        <div className="text-slate-400">{bi('کل انتقال', 'Total Transfer')}</div>
                        <div className="mt-1 font-bold text-cyan-300">
                          {fmtCartons(rec.totalTransferCartons)}
                        </div>
                      </div>
                      <div className="rounded-xl border border-slate-800 bg-slate-950/75 p-3">
                        <div className="text-slate-400">{bi('هزینه پیشنهادی', 'Estimated Cost')}</div>
                        <div className="mt-1 font-bold text-amber-300">
                          {fmtCurrency(rec.estimatedCostToman)}
                        </div>
                      </div>
                      <div className="rounded-xl border border-emerald-500/25 bg-emerald-950/20 p-3">
                        <div className="text-emerald-300">{bi('صرفه‌جویی برآوردی', 'Estimated Savings')}</div>
                        <div className="mt-1 font-bold text-emerald-200">
                          {fmtCurrency(rec.estimatedSavingsToman)}
                        </div>
                      </div>
                    </div>

                    {/* Allocations Breakdown */}
                    {(rec.allocations || []).length > 0 && (
                      <div className="flex flex-wrap gap-2">
                        {rec.allocations.map((a, idx) => (
                          <span
                            key={idx}
                            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-950 px-2.5 py-1 text-[11px] text-slate-200 font-mono"
                          >
                            {a.sourceWarehouseCode} → {a.destinationWarehouseCode}:{' '}
                            <strong className="text-emerald-300">
                              {fmtCartons(a.quantityCartons)}
                            </strong>{' '}
                            ({fmtCurrency(a.costToman)} · {fmtHours(a.transitHours)})
                          </span>
                        ))}
                      </div>
                    )}

                    {/* Manager Action Controls */}
                    <div className="flex flex-wrap items-center gap-2.5 border-t border-slate-800 pt-3">
                      <input
                        type="text"
                        value={comments[rec.id] || ''}
                        onChange={(e) =>
                          setComments((prev) => ({ ...prev, [rec.id]: e.target.value }))
                        }
                        placeholder={bi(
                          'یادداشت تأیید یا دلیل رد تصمیم...',
                          'Approval comment or rejection reason...',
                        )}
                        className="flex-1 min-w-[200px] rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
                      />
                      <button
                        type="button"
                        disabled={!canApprove || approveMutation.isPending || rec.policyInvalidated === true}
                        onClick={() =>
                          approveMutation.mutate({ rec, comment: comments[rec.id] || '' })
                        }
                        className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-400 disabled:opacity-40 transition"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" />
                        <span>{bi('تأیید و اجرا (Approve)', 'Approve & Execute')}</span>
                      </button>
                      <button
                        type="button"
                        disabled={!canApprove || rejectMutation.isPending}
                        onClick={() =>
                          rejectMutation.mutate({ rec, reason: comments[rec.id] || '' })
                        }
                        className="inline-flex items-center gap-1.5 rounded-xl border border-rose-500/40 bg-rose-500/15 px-3.5 py-2 text-xs font-semibold text-rose-200 hover:bg-rose-500/25 disabled:opacity-40 transition"
                      >
                        <XCircle className="h-3.5 w-3.5" />
                        <span>{bi('رد تصمیم (Reject)', 'Reject')}</span>
                      </button>
                      <button
                        type="button"
                        disabled={cancelMutation.isPending}
                        onClick={() => cancelMutation.mutate(rec.id)}
                        className="rounded-xl border border-slate-700 px-3 py-2 text-xs text-slate-300 hover:bg-slate-800 disabled:opacity-40"
                      >
                        {bi('لغو', 'Cancel')}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Draft Recommendations (if any) */}
          {drafts.length > 0 && (
            <div className="space-y-3">
              <h2 className="text-sm font-bold text-slate-100">
                {bi('پیش‌نویس‌های آماده ارسال به کارتابل', 'Draft Recommendations')} ({drafts.length})
              </h2>
              <div className="space-y-2">
                {drafts.map((d) => (
                  <div
                    key={d.id}
                    className="rounded-xl border border-slate-800 bg-slate-900/75 p-4 flex flex-wrap items-center justify-between gap-3 text-xs"
                  >
                    <div>
                      <span className="font-mono font-bold text-cyan-300 me-2">
                        {d.recommendationCode}
                      </span>
                      <StatusBadge status={d.status} />
                      <span className="ms-2 text-slate-300">
                        {d.destinationWarehouseCode} · {d.productSku} ·{' '}
                        {fmtCartons(d.totalTransferCartons)}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => submitMutation.mutate(d.id)}
                        className="inline-flex items-center gap-1 rounded-lg bg-cyan-500 px-3 py-1.5 font-bold text-slate-950 hover:bg-cyan-400"
                      >
                        <Send className="h-3 w-3" />
                        <span>{bi('ارسال برای تأیید', 'Submit')}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => cancelMutation.mutate(d.id)}
                        className="rounded-lg border border-slate-700 px-3 py-1.5 text-slate-300 hover:bg-slate-800"
                      >
                        {bi('لغو', 'Cancel')}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Approval History Table */}
          <div className="space-y-3">
            <h2 className="text-sm font-bold text-slate-100">
              {bi('تاریخچه تصمیمات تأیید و رد شده', 'Approval History')} ({history.length})
            </h2>
            {history.length === 0 ? (
              <EmptyState message={bi('هنوز سابقه تأییدی ثبت نشده است.', 'No approval history yet.')} />
            ) : (
              <div className="rounded-2xl border border-slate-800 bg-slate-900/75 overflow-hidden">
                <div className="overflow-x-auto">
                  <table className="w-full text-xs text-start">
                    <thead className="bg-slate-950/70 text-slate-400 border-b border-slate-800">
                      <tr>
                        <th className="px-4 py-3 text-start font-semibold">{bi('کد پیشنهاد', 'Recommendation')}</th>
                        <th className="px-3 py-3 text-start font-semibold">{bi('تصمیم', 'Decision')}</th>
                        <th className="px-3 py-3 text-start font-semibold">{bi('تصمیم‌گیرنده', 'Reviewer')}</th>
                        <th className="px-3 py-3 text-start font-semibold">{bi('توضیحات', 'Comment / Reason')}</th>
                        <th className="px-4 py-3 text-start font-semibold">{bi('زمان', 'Timestamp')}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-800/70">
                      {history.map((h) => (
                        <tr key={h.id} className="hover:bg-slate-800/40">
                          <td className="px-4 py-3 font-mono font-bold text-cyan-300">
                            {h.recommendationCode}
                          </td>
                          <td className="px-3 py-3">
                            <StatusBadge status={h.decision || h.action} />
                          </td>
                          <td className="px-3 py-3 text-slate-200">
                            {h.reviewerUsername || h.actorUsername || '—'}{' '}
                            <span className="text-[10px] font-mono text-slate-400">
                              ({h.reviewerRole || h.actorRole || 'ROLE'})
                            </span>
                          </td>
                          <td className="px-3 py-3 text-slate-300">
                            {h.comment || h.reason || '—'}
                          </td>
                          <td className="px-4 py-3 text-slate-400">{fmtDate(h.createdAt)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}
          </div>
        </>
      )}
    </div>
  );
}
