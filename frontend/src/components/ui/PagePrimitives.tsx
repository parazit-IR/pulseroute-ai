import React from 'react';
import { ChevronLeft, ChevronRight, Inbox, X } from 'lucide-react';
import { usePreferences } from '../../context/PreferencesContext';

export function PageHeader({
  title,
  subtitle,
  actions,
  badge,
}: {
  title: string;
  subtitle?: string;
  actions?: React.ReactNode;
  badge?: React.ReactNode;
}) {
  return (
    <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-800/90 pb-4">
      <div className="space-y-1">
        <div className="flex flex-wrap items-center gap-2.5">
          <h1 className="text-xl font-bold tracking-tight text-slate-100">{title}</h1>
          {badge}
        </div>
        {subtitle && <p className="text-xs text-slate-400">{subtitle}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function KpiCard({
  label,
  value,
  hint,
  icon,
  tone = 'cyan',
}: {
  label: string;
  value: string;
  hint?: string;
  icon?: React.ReactNode;
  tone?: 'cyan' | 'emerald' | 'amber' | 'rose' | 'indigo';
}) {
  const toneClasses: Record<string, string> = {
    cyan: 'border-cyan-500/25 bg-slate-900/80 text-cyan-400',
    emerald: 'border-emerald-500/25 bg-slate-900/80 text-emerald-400',
    amber: 'border-amber-500/25 bg-slate-900/80 text-amber-400',
    rose: 'border-rose-500/30 bg-rose-950/20 text-rose-400',
    indigo: 'border-indigo-500/25 bg-slate-900/80 text-indigo-400',
  };

  return (
    <div className={`rounded-2xl border p-4 shadow-sm ${toneClasses[tone] || toneClasses.cyan}`}>
      <div className="flex items-start justify-between gap-2">
        <span className="text-xs font-medium text-slate-400">{label}</span>
        {icon && <span className="opacity-90">{icon}</span>}
      </div>
      <div className="mt-2 text-xl font-bold text-slate-100 tabular-nums">{value}</div>
      {hint && <div className="mt-1 text-[11px] text-slate-400">{hint}</div>}
    </div>
  );
}

export function EmptyState({ message }: { message: string }) {
  return (
    <div className="flex flex-col items-center justify-center gap-2 rounded-2xl border border-slate-800 bg-slate-900/40 p-10 text-center text-sm text-slate-400">
      <Inbox className="h-7 w-7 text-slate-600" />
      <span>{message}</span>
    </div>
  );
}

export function PaginationBar({
  page,
  size,
  total,
  onPageChange,
}: {
  page: number;
  size: number;
  total: number;
  onPageChange: (nextPage: number) => void;
}) {
  const { t, fmtNumber, dir } = usePreferences();
  const totalPages = Math.max(1, Math.ceil(total / Math.max(1, size)));

  return (
    <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-800 bg-slate-900/60 px-4 py-2.5 text-xs text-slate-300">
      <span>
        {t.totalRecords}: <strong className="text-slate-100">{fmtNumber(total, 0)}</strong>
      </span>
      <div className="flex items-center gap-2">
        <button
          type="button"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
          className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1 hover:border-cyan-500/50 disabled:opacity-40"
        >
          {dir === 'rtl' ? <ChevronRight className="h-3.5 w-3.5" /> : <ChevronLeft className="h-3.5 w-3.5" />}
          <span>{t.prev}</span>
        </button>
        <span className="px-2">
          {t.page} {fmtNumber(page + 1, 0)} {t.of} {fmtNumber(totalPages, 0)}
        </span>
        <button
          type="button"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
          className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1 hover:border-cyan-500/50 disabled:opacity-40"
        >
          <span>{t.next}</span>
          {dir === 'rtl' ? <ChevronLeft className="h-3.5 w-3.5" /> : <ChevronRight className="h-3.5 w-3.5" />}
        </button>
      </div>
    </div>
  );
}

export function ModalShell({
  open,
  title,
  onClose,
  children,
  maxWidth = 'max-w-2xl',
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: React.ReactNode;
  maxWidth?: string;
}) {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/75 p-4 backdrop-blur-sm">
      <div
        className={`w-full ${maxWidth} max-h-[90vh] flex flex-col rounded-2xl border border-slate-800 bg-slate-900 shadow-2xl`}
      >
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-3.5">
          <h2 className="text-sm font-bold text-slate-100">{title}</h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800 hover:text-slate-100"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="overflow-y-auto p-5">{children}</div>
      </div>
    </div>
  );
}
