export type Language = 'fa' | 'en';
export type CurrencyUnit = 'TOMAN' | 'RIAL';

export function formatNumber(
  value: number | null | undefined,
  lang: Language,
  maximumFractionDigits = 1,
): string {
  const num = typeof value === 'number' && Number.isFinite(value) ? value : 0;
  return new Intl.NumberFormat(lang === 'fa' ? 'fa-IR' : 'en-US', {
    maximumFractionDigits,
  }).format(num);
}

export function formatCurrency(
  amountToman: number | null | undefined,
  currency: CurrencyUnit,
  lang: Language,
): string {
  const safeToman = typeof amountToman === 'number' && Number.isFinite(amountToman) ? amountToman : 0;
  const converted = currency === 'RIAL' ? Math.round(safeToman * 10) : Math.round(safeToman);
  const formatted = formatNumber(converted, lang, 0);
  if (lang === 'fa') {
    return `${formatted} ${currency === 'RIAL' ? 'ریال' : 'تومان'}`;
  }
  return `${formatted} ${currency === 'RIAL' ? 'Rial' : 'Toman'}`;
}

export function formatCartons(cartons: number | null | undefined, lang: Language): string {
  return `${formatNumber(cartons, lang, 0)} ${lang === 'fa' ? 'کارتن' : 'cartons'}`;
}

export function formatDistanceKm(km: number | null | undefined, lang: Language): string {
  return `${formatNumber(km, lang, 1)} ${lang === 'fa' ? 'کیلومتر' : 'km'}`;
}

export function formatHours(hours: number | null | undefined, lang: Language): string {
  return `${formatNumber(hours, lang, 1)} ${lang === 'fa' ? 'ساعت' : 'hrs'}`;
}

export function formatPercent(
  pct: number | null | undefined,
  lang: Language,
  decimals = 1,
): string {
  return `${formatNumber(pct, lang, decimals)}%`;
}

export function formatDateTime(iso: string | null | undefined, lang: Language): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  try {
    return new Intl.DateTimeFormat(lang === 'fa' ? 'fa-IR' : 'en-US', {
      year: 'numeric',
      month: 'short',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
    }).format(date);
  } catch {
    return date.toISOString().replace('T', ' ').slice(0, 16);
  }
}

export function describeOperatingProfile(
  profile: string | undefined,
  llmProvider: string | undefined,
  llmModel: string | undefined,
  deterministicMock: boolean | undefined,
  lang: Language,
): string {
  const normProfile = (profile || 'DEMO').toUpperCase();
  const isMock = deterministicMock === true || (llmProvider || '').toLowerCase() === 'mock';

  if (normProfile === 'TEST') {
    return lang === 'fa'
      ? 'TEST (ارزیابی قطعی بدون شبکه خارجی)'
      : 'TEST (Deterministic Verification)';
  }

  if (normProfile === 'DEMO' || isMock) {
    return lang === 'fa'
      ? 'DEMO (Mock LLM قطعی + LightGBM و OR-Tools واقعی)'
      : 'DEMO (Mock LLM + Real LightGBM & OR-Tools)';
  }

  const providerLabel = llmProvider || 'Ollama';
  const modelLabel = llmModel || 'qwen2.5:7b';
  return lang === 'fa'
    ? `LOCAL-AI (اجرای زنده ${providerLabel} ${modelLabel})`
    : `LOCAL-AI (Live ${providerLabel} ${modelLabel})`;
}

export function describeSolverStatus(
  solverStatus: string | undefined,
  provenOptimal: boolean | undefined,
  lang: Language,
): { label: string; tone: 'emerald' | 'amber' | 'rose' | 'slate' } {
  const status = (solverStatus || 'UNKNOWN').toUpperCase();

  if (status === 'OPTIMAL' && provenOptimal !== false) {
    return {
      label:
        lang === 'fa'
          ? 'OPTIMAL (بهینه قطعی اثبات‌شده ریاضی)'
          : 'OPTIMAL (Proven Mathematical Optimum)',
      tone: 'emerald',
    };
  }

  if (status === 'FEASIBLE' || (status === 'OPTIMAL' && provenOptimal === false)) {
    return {
      label:
        lang === 'fa'
          ? 'FEASIBLE (جواب شدنی معتبر — بدون اثبات بهینگی مطلق)'
          : 'FEASIBLE (Valid Solution — Not Proven Optimal)',
      tone: 'amber',
    };
  }

  if (status === 'INFEASIBLE') {
    return {
      label:
        lang === 'fa'
          ? 'INFEASIBLE (غیرقابل حل با محدودیت‌های فعلی)'
          : 'INFEASIBLE (Constraints Unsatisfiable)',
      tone: 'rose',
    };
  }

  return {
    label: status,
    tone: 'slate',
  };
}
