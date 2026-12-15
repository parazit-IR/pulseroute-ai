import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, CheckCircle2, RefreshCw } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, LoadingState, RiskBadge, StatusBadge } from '../components/ui/Badges';
import { EmptyState, PageHeader } from '../components/ui/PagePrimitives';

export function AlertsPage() {
  const { bi, t, fmtNumber, fmtDate } = usePreferences();
  const queryClient = useQueryClient();
  const [severity, setSeverity] = useState('');
  const [status, setStatus] = useState('');

  const alertsQuery = useQuery({
    queryKey: ['alerts', { severity, status }],
    queryFn: () =>
      api.getAlerts({
        severity: severity || undefined,
        status: status || undefined,
      }),
  });

  const ackMutation = useMutation({
    mutationFn: (id: number | string) => api.acknowledgeAlert(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['alerts'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
  });

  const alerts = alertsQuery.data || [];

  return (
    <div className="space-y-5">
      <PageHeader
        title={t.nav.alerts}
        subtitle={bi(
          'مرکز پایش هشدارهای عملیاتی، ریسک کمبود انبارها و ناهنجاری‌های مسیر با قابلیت رؤیت و تأیید',
          'Operational risk and anomaly alerts center with severity filtering and acknowledgement workflow',
        )}
        actions={
          <button
            type="button"
            onClick={() => alertsQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 hover:border-cyan-500/50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            <span>{t.refresh}</span>
          </button>
        }
      />

      {/* Filters */}
      <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-slate-800 bg-slate-900/75 p-4">
        <select
          value={severity}
          onChange={(e) => setSeverity(e.target.value)}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          <option value="">{t.allSeverities}</option>
          <option value="CRITICAL">CRITICAL</option>
          <option value="HIGH">HIGH</option>
          <option value="WARNING">WARNING</option>
          <option value="LOW">LOW</option>
        </select>

        <select
          value={status}
          onChange={(e) => setStatus(e.target.value)}
          className="rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
        >
          <option value="">{t.allStatuses}</option>
          <option value="OPEN">OPEN</option>
          <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
          <option value="RESOLVED">RESOLVED</option>
        </select>
      </div>

      {ackMutation.isError && <ErrorBanner error={ackMutation.error} />}

      {alertsQuery.isLoading ? (
        <LoadingState />
      ) : alertsQuery.isError ? (
        <ErrorBanner error={alertsQuery.error} onRetry={() => alertsQuery.refetch()} />
      ) : alerts.length === 0 ? (
        <EmptyState message={bi('هشداری با این فیلتر یافت نشد.', 'No alerts match your filter.')} />
      ) : (
        <div className="space-y-3">
          {alerts.map((alert) => (
            <div
              key={alert.id}
              className="rounded-2xl border border-slate-800 bg-slate-900/80 p-4 flex flex-wrap items-start justify-between gap-4 hover:border-slate-700 transition"
            >
              <div className="space-y-1.5 flex-1 min-w-[260px]">
                <div className="flex flex-wrap items-center gap-2">
                  <AlertTriangle className="h-4 w-4 text-amber-400" />
                  <span className="font-mono text-xs font-bold text-cyan-300">
                    {alert.alertCode}
                  </span>
                  <RiskBadge level={alert.severity} />
                  <StatusBadge status={alert.status} />
                  <span className="rounded bg-slate-800 px-2 py-0.5 font-mono text-[11px] text-slate-300">
                    {alert.warehouseCode}
                    {alert.productSku ? ` · ${alert.productSku}` : ''}
                  </span>
                </div>

                <h3 className="text-sm font-bold text-slate-100">
                  {bi(alert.titleFa, alert.titleEn)}
                </h3>
                <p className="text-xs text-slate-300 leading-relaxed">
                  {bi(alert.descriptionFa, alert.descriptionEn)}
                </p>

                <div className="flex flex-wrap items-center gap-4 text-[11px] text-slate-400 pt-1">
                  <span>
                    {bi('مقدار فعلی:', 'Metric:')}{' '}
                    <strong className="text-rose-300">{fmtNumber(alert.metricValue, 1)}</strong>
                  </span>
                  <span>
                    {bi('آستانه:', 'Threshold:')}{' '}
                    <strong className="text-slate-200">{fmtNumber(alert.thresholdValue, 1)}</strong>
                  </span>
                  <span>{fmtDate(alert.createdAt)}</span>
                  {alert.acknowledgedBy && (
                    <span className="text-emerald-300">
                      {bi('رؤیت توسط:', 'Ack by:')} {alert.acknowledgedBy}
                    </span>
                  )}
                </div>
              </div>

              {alert.status === 'OPEN' && (
                <button
                  type="button"
                  disabled={ackMutation.isPending}
                  onClick={() => ackMutation.mutate(alert.id)}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-500/40 bg-emerald-500/15 px-3.5 py-2 text-xs font-semibold text-emerald-200 hover:bg-emerald-500/25 disabled:opacity-50 transition"
                >
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  <span>{bi('ثبت رؤیت (Acknowledge)', 'Acknowledge')}</span>
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
