import React from 'react';
import {
  AlertTriangle,
  Ban,
  CheckCircle2,
  Cpu,
  Database,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import { usePreferences } from '../../context/PreferencesContext';
import { describeOperatingProfile, describeSolverStatus } from '../../utils/format';
import { ApiClientError } from '../../api/client';

export function RiskBadge({ level }: { level?: string | null }) {
  const { bi } = usePreferences();
  const norm = (level || 'LOW').toUpperCase();

  if (norm === 'CRITICAL') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full border border-rose-500/40 bg-rose-500/15 px-2.5 py-0.5 text-xs font-semibold text-rose-300">
        <span className="h-1.5 w-1.5 rounded-full bg-rose-400 animate-pulse" />
        {bi('بحرانی (CRITICAL)', 'CRITICAL')}
      </span>
    );
  }
  if (norm === 'HIGH') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full border border-orange-500/40 bg-orange-500/15 px-2.5 py-0.5 text-xs font-semibold text-orange-300">
        {bi('ریسک بالا (HIGH)', 'HIGH')}
      </span>
    );
  }
  if (norm === 'WARNING' || norm === 'MEDIUM') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-500/40 bg-amber-500/15 px-2.5 py-0.5 text-xs font-semibold text-amber-300">
        {bi('هشدار (WARNING)', norm)}
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/35 bg-emerald-500/15 px-2.5 py-0.5 text-xs font-semibold text-emerald-300">
      {bi('عادی (LOW)', 'LOW')}
    </span>
  );
}

const STATUS_LABELS_FA: Record<string, string> = {
  DRAFT: 'پیش‌نویس (DRAFT)',
  PENDING_APPROVAL: 'در انتظار تأیید مدیر (PENDING_APPROVAL)',
  APPROVED: 'تأیید شده (APPROVED)',
  REJECTED: 'رد شده (REJECTED)',
  EXECUTING: 'در حال اجرا (EXECUTING)',
  EXECUTED: 'اجرا شده (EXECUTED)',
  FAILED: 'ناموفق (FAILED)',
  CANCELLED: 'لغو شده (CANCELLED)',
  OPEN: 'باز (OPEN)',
  ACKNOWLEDGED: 'رؤیت شده (ACKNOWLEDGED)',
  RESOLVED: 'برطرف شده (RESOLVED)',
  FULFILLED: 'تأمین کامل (FULFILLED)',
  PARTIAL: 'تأمین جزئی (PARTIAL)',
  STOCKOUT: 'کمبود موجودی (STOCKOUT)',
  AVAILABLE: 'آماده اعزام (AVAILABLE)',
  IN_TRANSIT: 'در مسیر حمل (IN_TRANSIT)',
  DELIVERED: 'تحویل شده (DELIVERED)',
  MAINTENANCE: 'تعمیرات (MAINTENANCE)',
};

export function StatusBadge({ status }: { status?: string | null }) {
  const { lang } = usePreferences();
  const norm = (status || 'UNKNOWN').toUpperCase();

  let cls = 'border-slate-600/50 bg-slate-800 text-slate-300';
  if (
    norm === 'EXECUTED' ||
    norm === 'APPROVED' ||
    norm === 'RESOLVED' ||
    norm === 'FULFILLED' ||
    norm === 'DELIVERED' ||
    norm === 'AVAILABLE' ||
    norm === 'SUCCESS'
  ) {
    cls = 'border-emerald-500/40 bg-emerald-500/15 text-emerald-300';
  } else if (
    norm === 'PENDING_APPROVAL' ||
    norm === 'EXECUTING' ||
    norm === 'IN_TRANSIT' ||
    norm === 'ACKNOWLEDGED' ||
    norm === 'PARTIAL'
  ) {
    cls = 'border-amber-500/40 bg-amber-500/15 text-amber-300';
  } else if (
    norm === 'REJECTED' ||
    norm === 'FAILED' ||
    norm === 'OPEN' ||
    norm === 'STOCKOUT'
  ) {
    cls = 'border-rose-500/40 bg-rose-500/15 text-rose-300';
  } else if (norm === 'DRAFT') {
    cls = 'border-cyan-500/40 bg-cyan-500/15 text-cyan-300';
  }

  const label = lang === 'fa' ? STATUS_LABELS_FA[norm] || norm : norm;
  return (
    <span className={`inline-flex items-center rounded-md border px-2 py-0.5 text-xs font-medium ${cls}`}>
      {label}
    </span>
  );
}

export function SolverStatusBadge({
  solverStatus,
  provenOptimal,
}: {
  solverStatus?: string;
  provenOptimal?: boolean;
}) {
  const { lang } = usePreferences();
  const info = describeSolverStatus(solverStatus, provenOptimal, lang);

  const toneMap = {
    emerald: 'border-emerald-500/40 bg-emerald-500/15 text-emerald-200',
    amber: 'border-amber-500/40 bg-amber-500/15 text-amber-200',
    rose: 'border-rose-500/40 bg-rose-500/15 text-rose-200',
    slate: 'border-slate-600 bg-slate-800 text-slate-200',
  };

  return (
    <span
      data-testid="solver-status-badge"
      className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1 text-xs font-semibold ${toneMap[info.tone]}`}
    >
      {info.tone === 'emerald' ? (
        <CheckCircle2 className="h-3.5 w-3.5" />
      ) : (
        <AlertTriangle className="h-3.5 w-3.5" />
      )}
      {info.label}
    </span>
  );
}

export function OperatingProfileBadge({
  profile,
  llmProvider,
  llmModel,
  deterministicMock,
  testId = 'active-profile-badge',
}: {
  profile?: string;
  llmProvider?: string;
  llmModel?: string;
  deterministicMock?: boolean;
  testId?: string;
}) {
  const { lang } = usePreferences();
  const label = describeOperatingProfile(profile, llmProvider, llmModel, deterministicMock, lang);
  const isMock = deterministicMock === true || (llmProvider || '').toLowerCase() === 'mock' || (profile || 'DEMO').toUpperCase() === 'DEMO';

  return (
    <span
      data-testid={testId}
      className={`inline-flex items-center gap-1.5 rounded-lg border px-2.5 py-1 text-xs font-semibold ${
        isMock
          ? 'border-cyan-500/40 bg-cyan-500/15 text-cyan-200'
          : 'border-violet-500/40 bg-violet-500/15 text-violet-200'
      }`}
    >
      <Cpu className="h-3.5 w-3.5 shrink-0" />
      <span>{label}</span>
    </span>
  );
}

export function PolicyStatusBadge({ status }: { status?: string | null }) {
  const { t } = usePreferences();
  const norm = (status || 'DRAFT').toUpperCase();

  let cls = 'border-slate-600/50 bg-slate-800 text-slate-300';
  if (norm === 'ACTIVE') {
    cls = 'border-emerald-500/40 bg-emerald-500/15 text-emerald-300';
  } else if (norm === 'APPROVED') {
    cls = 'border-cyan-500/40 bg-cyan-500/15 text-cyan-300';
  } else if (norm === 'DRAFT') {
    cls = 'border-amber-500/40 bg-amber-500/15 text-amber-300';
  } else if (norm === 'INACTIVE') {
    cls = 'border-slate-600/50 bg-slate-800/80 text-slate-400';
  }

  const label =
    norm === 'ACTIVE' || norm === 'APPROVED' || norm === 'DRAFT' || norm === 'INACTIVE'
      ? t.policy.status[norm]
      : norm;

  return (
    <span className={`inline-flex items-center gap-1 rounded-md border px-2 py-0.5 text-[11px] font-semibold ${cls}`}>
      {norm === 'ACTIVE' && <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />}
      {label}
    </span>
  );
}

export function PolicyPriorityBadge({ priority }: { priority?: string | null }) {
  const { t } = usePreferences();
  const norm = (priority || 'ADVISORY').toUpperCase();
  const isMandatory = norm === 'MANDATORY';
  const label =
    norm === 'MANDATORY' || norm === 'ADVISORY' ? t.policy.priority[norm] : norm;

  return (
    <span
      className={`inline-flex items-center gap-1 rounded-md border px-2 py-0.5 text-[11px] font-semibold ${
        isMandatory
          ? 'border-rose-500/40 bg-rose-500/15 text-rose-300'
          : 'border-indigo-500/40 bg-indigo-500/15 text-indigo-300'
      }`}
    >
      {isMandatory ? <ShieldAlert className="h-3 w-3" /> : <ShieldCheck className="h-3 w-3" />}
      {label}
    </span>
  );
}

export function FeasibilityBadge({ status }: { status?: string | null }) {
  const { t } = usePreferences();
  const norm = (status || 'FEASIBLE').toUpperCase();

  let cls = 'border-emerald-500/40 bg-emerald-500/15 text-emerald-200';
  let Icon = CheckCircle2;
  if (norm === 'PARTIAL_FULFILLMENT') {
    cls = 'border-amber-500/40 bg-amber-500/15 text-amber-200';
    Icon = AlertTriangle;
  } else if (norm === 'INFEASIBLE') {
    cls = 'border-rose-500/40 bg-rose-500/15 text-rose-200';
    Icon = Ban;
  }

  const label =
    norm === 'FEASIBLE' || norm === 'PARTIAL_FULFILLMENT' || norm === 'INFEASIBLE'
      ? t.policy.feasibility[norm]
      : norm;

  return (
    <span
      data-testid="feasibility-badge"
      className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1 text-xs font-semibold ${cls}`}
    >
      <Icon className="h-3.5 w-3.5 shrink-0" />
      {label}
    </span>
  );
}

export function SyntheticBadge() {
  const { t } = usePreferences();
  return (
    <span className="inline-flex items-center gap-1 rounded border border-indigo-500/40 bg-indigo-500/15 px-2 py-0.5 text-[11px] font-semibold tracking-wide text-indigo-300">
      <Database className="h-3 w-3" />
      {t.syntheticBadge}
    </span>
  );
}

export function ErrorBanner({
  error,
  onRetry,
}: {
  error: unknown;
  onRetry?: () => void;
}) {
  const { bi, t } = usePreferences();
  const message =
    error instanceof ApiClientError
      ? `${error.message} [${error.code}]`
      : error instanceof Error
        ? error.message
        : bi('خطا در ارتباط با سرویس بک‌اند', 'Backend request failed');
  const cid = error instanceof ApiClientError ? error.correlationId : undefined;
  const errCode = error instanceof ApiClientError ? error.code : undefined;
  const details = error instanceof ApiClientError ? error.details : undefined;
  const rawPayload = error instanceof ApiClientError ? error.rawPayload : undefined;

  const isOutboundBlocked = errCode === 'WAREHOUSE_OUTBOUND_BLOCKED';
  const policyId =
    rawPayload && (typeof rawPayload.policyCode === 'string' || typeof rawPayload.policyId === 'string')
      ? String(rawPayload.policyCode ?? rawPayload.policyId)
      : undefined;
  const warehouseCode =
    rawPayload && typeof rawPayload.warehouseCode === 'string'
      ? rawPayload.warehouseCode
      : undefined;

  return (
    <div
      role="alert"
      data-testid={isOutboundBlocked ? 'warehouse-blocked-error-banner' : undefined}
      className="rounded-xl border border-rose-500/40 bg-rose-950/30 p-4 text-sm text-rose-200 flex flex-wrap items-center justify-between gap-3"
    >
      <div className="flex items-start gap-2.5">
        <ShieldAlert className="h-5 w-5 text-rose-400 shrink-0 mt-0.5" />
        <div>
          <p className="font-semibold">{message}</p>
          {(isOutboundBlocked || policyId || warehouseCode) && (
            <div className="mt-1.5 flex flex-wrap items-center gap-2 text-xs">
              {isOutboundBlocked && (
                <span className="rounded-md border border-rose-500/40 bg-rose-500/20 px-2 py-0.5 font-mono font-bold text-rose-200">
                  {bi('ممنوعیت خروج کالا از انبار', 'WAREHOUSE_OUTBOUND_BLOCKED')}
                </span>
              )}
              {warehouseCode && (
                <span className="rounded-md border border-amber-500/40 bg-amber-500/15 px-2 py-0.5 font-mono text-amber-200">
                  {bi('انبار:', 'Warehouse:')} {warehouseCode}
                </span>
              )}
              {policyId && (
                <span className="rounded-md border border-cyan-500/40 bg-cyan-500/15 px-2 py-0.5 font-mono text-cyan-200">
                  {bi('قانون:', 'Policy:')} {policyId}
                </span>
              )}
            </div>
          )}
          {details && details.length > 0 && (
            <ul className="mt-1.5 list-disc list-inside text-xs text-rose-200/90 space-y-0.5">
              {details.map((d, idx) => (
                <li key={idx}>{d}</li>
              ))}
            </ul>
          )}
          {cid && (
            <p className="text-xs text-rose-300/80 font-mono mt-0.5">
              Correlation-ID: {cid}
            </p>
          )}
        </div>
      </div>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="inline-flex items-center gap-1.5 rounded-lg border border-rose-400/40 bg-rose-500/20 px-3 py-1.5 text-xs font-semibold text-rose-100 hover:bg-rose-500/30 transition"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          {t.retry}
        </button>
      )}
    </div>
  );
}

export function LoadingState({ label }: { label?: string }) {
  const { t } = usePreferences();
  return (
    <div className="flex items-center justify-center gap-3 rounded-xl border border-slate-800 bg-slate-900/50 p-10 text-sm text-slate-400">
      <RefreshCw className="h-5 w-5 animate-spin text-cyan-400" />
      <span>{label || t.loading}</span>
    </div>
  );
}
