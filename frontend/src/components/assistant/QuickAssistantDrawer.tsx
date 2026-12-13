import React, { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Bot,
  CheckCircle2,
  ExternalLink,
  FileText,
  Send,
  Sparkles,
  Wrench,
  X,
} from 'lucide-react';
import { api } from '../../api/client';
import { usePreferences } from '../../context/PreferencesContext';
import type { AgentQueryResponse } from '../../types/api';
import { ErrorBanner, OperatingProfileBadge } from '../ui/Badges';

interface QuickAssistantDrawerProps {
  open: boolean;
  onClose: () => void;
}

export function QuickAssistantDrawer({ open, onClose }: QuickAssistantDrawerProps) {
  const { bi, lang } = usePreferences();
  const queryClient = useQueryClient();
  const [question, setQuestion] = useState('');
  const [createPending, setCreatePending] = useState(true);
  const [result, setResult] = useState<AgentQueryResponse | null>(null);

  const mutation = useMutation({
    mutationFn: (q: string) =>
      api.queryAgent({
        question: q,
        language: lang,
        warehouseCode: 'MSH',
        productSku: 'PRD-001',
        createPendingRecommendation: createPending,
      }),
    onSuccess: (data) => {
      setResult(data);
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
      queryClient.invalidateQueries({ queryKey: ['recommendations'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
      queryClient.invalidateQueries({ queryKey: ['agent-traces'] });
    },
  });

  if (!open) return null;

  const presets =
    lang === 'fa'
      ? [
          'تحلیل کمبود ۳۲۰۰ کارتن انبار مشهد و بهترین سناریوی انتقال موجودی چیست؟',
          'آیین‌نامه انتقال اضطراری بین‌انباری و سقف مجوز مدیر لجستیک چیست؟',
          'ناهنجاری‌های هزینه حمل‌ونقل و تأخیر مرسولات فعال را بررسی کن.',
        ]
      : [
          'Analyze the 3,200-carton Mashhad shortage and recommend the minimum-cost replenishment plan.',
          'What are the emergency inter-warehouse transfer SOP rules and approval thresholds?',
          'Summarize active transportation cost anomalies and transit delays.',
        ];

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!question.trim()) return;
    mutation.mutate(question.trim());
  };

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-slate-950/70 backdrop-blur-sm">
      <div className="flex h-full w-full max-w-xl flex-col border-s border-slate-800 bg-slate-900 shadow-2xl">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-800 px-5 py-4">
          <div className="flex items-center gap-2.5">
            <div className="rounded-xl bg-cyan-500/15 p-2 text-cyan-400">
              <Bot className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-sm font-bold text-slate-100">
                {bi('دستیار تصمیم‌یار سریع هوش مصنوعی', 'Quick AI Decision-Support Assistant')}
              </h2>
              <p className="text-xs text-slate-400">
                {bi(
                  'مبتنی بر ابزارهای واقعی، RAG آیین‌نامه‌ها و اعتبارسنجی عددی',
                  'Grounded in live tools, SOP RAG citations & fact validation',
                )}
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            <Link
              to="/assistant"
              onClick={onClose}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-700 px-2.5 py-1 text-xs text-cyan-300 hover:border-cyan-400"
            >
              <span>{bi('صفحه کامل', 'Full Workspace')}</span>
              <ExternalLink className="h-3 w-3" />
            </Link>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close"
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-100"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          <div className="space-y-2">
            <p className="text-xs font-semibold text-slate-400">
              {bi('پرسش‌های عملیاتی آماده:', 'Preset Operational Prompts:')}
            </p>
            <div className="flex flex-col gap-2">
              {presets.map((p, idx) => (
                <button
                  key={idx}
                  type="button"
                  onClick={() => {
                    setQuestion(p);
                    mutation.mutate(p);
                  }}
                  className="text-start rounded-xl border border-slate-800 bg-slate-950/70 px-3.5 py-2.5 text-xs text-slate-200 hover:border-cyan-500/50 hover:bg-slate-800/70 transition flex items-center gap-2"
                >
                  <Sparkles className="h-3.5 w-3.5 text-cyan-400 shrink-0" />
                  <span>{p}</span>
                </button>
              ))}
            </div>
          </div>

          {mutation.isError && <ErrorBanner error={mutation.error} />}

          {mutation.isPending && (
            <div className="rounded-xl border border-cyan-500/30 bg-cyan-950/20 p-4 text-xs text-cyan-200 animate-pulse">
              {bi(
                'در حال اجرای گردش‌کار ۱۳ مرحله‌ای، فراخوانی ابزارها و بازیابی آیین‌نامه‌ها...',
                'Executing 13-step grounded workflow, tool calls & SOP RAG retrieval...',
              )}
            </div>
          )}

          {result && (
            <div className="space-y-3 rounded-2xl border border-slate-800 bg-slate-950/80 p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <OperatingProfileBadge
                  profile={result.operatingProfile}
                  llmProvider={result.llmProvider}
                  llmModel={result.llmModel}
                  deterministicMock={result.deterministicMock}
                  testId="drawer-agent-profile-badge"
                />
                <span
                  className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                    result.factValidationPassed
                      ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30'
                      : 'bg-amber-500/15 text-amber-300 border border-amber-500/30'
                  }`}
                >
                  <CheckCircle2 className="h-3 w-3" />
                  {result.factValidationPassed
                    ? bi('اعتبارسنجی عددی تأیید شد', 'Fact Validation Passed')
                    : bi('نیازمند بازبینی عددی', 'Review Numbers')}
                </span>
              </div>

              <div className="whitespace-pre-line text-sm leading-relaxed text-slate-100 border-t border-slate-800/80 pt-3">
                {result.answer}
              </div>

              {result.createdRecommendationCode && (
                <div className="flex items-center justify-between rounded-xl border border-amber-500/40 bg-amber-500/10 px-3.5 py-2.5 text-xs text-amber-200">
                  <span>
                    {bi('پیشنهاد در انتظار تأیید ثبت شد:', 'Pending Recommendation Created:')}{' '}
                    <strong className="font-mono">{result.createdRecommendationCode}</strong>
                  </span>
                  <Link
                    to="/approvals"
                    onClick={onClose}
                    className="rounded-lg bg-amber-500 px-2.5 py-1 font-bold text-slate-950 hover:bg-amber-400"
                  >
                    {bi('مشاهده کارتابل', 'Open Approvals')}
                  </Link>
                </div>
              )}

              {result.toolCalls?.length > 0 && (
                <div className="space-y-1.5 border-t border-slate-800 pt-3">
                  <div className="flex items-center gap-1.5 text-xs font-semibold text-slate-400">
                    <Wrench className="h-3.5 w-3.5 text-cyan-400" />
                    <span>{bi('ابزارهای فراخوانی‌شده:', 'Audited Tool Calls:')}</span>
                  </div>
                  {result.toolCalls.map((tc, i) => (
                    <div
                      key={i}
                      className="flex items-center justify-between rounded-lg bg-slate-900 px-2.5 py-1.5 text-[11px] text-slate-300"
                    >
                      <span className="font-mono text-cyan-300">{tc.toolName}</span>
                      <span className="truncate mx-2 text-slate-400">{tc.summary}</span>
                      <span className="text-emerald-400 shrink-0">{tc.durationMs}ms</span>
                    </div>
                  ))}
                </div>
              )}

              {result.citations?.length > 0 && (
                <div className="space-y-1.5 border-t border-slate-800 pt-3">
                  <div className="flex items-center gap-1.5 text-xs font-semibold text-slate-400">
                    <FileText className="h-3.5 w-3.5 text-indigo-400" />
                    <span>{bi('استنادات آیین‌نامه (RAG):', 'SOP Policy Citations:')}</span>
                  </div>
                  {result.citations.map((cit, i) => (
                    <div
                      key={i}
                      className="rounded-lg border border-slate-800 bg-slate-900/90 p-2 text-[11px]"
                    >
                      <div className="flex items-center justify-between font-semibold text-indigo-300">
                        <span>
                          [{cit.docCode} v{cit.version}] {bi(cit.titleFa, cit.titleEn)}
                        </span>
                        <span>{Math.round((cit.score || 0) * 100)}%</span>
                      </div>
                      <p className="mt-1 text-slate-400 line-clamp-2">{cit.snippet}</p>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Footer Input */}
        <form onSubmit={handleSubmit} className="border-t border-slate-800 p-4 space-y-2.5">
          <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
            <input
              type="checkbox"
              checked={createPending}
              onChange={(e) => setCreatePending(e.target.checked)}
              className="rounded border-slate-700 bg-slate-950 text-cyan-500"
            />
            <span>
              {bi(
                'ثبت خودکار سناریوی پیشنهادی در کارتابل تأیید مدیر (PENDING_APPROVAL)',
                'Auto-create PENDING_APPROVAL recommendation when actionable',
              )}
            </span>
          </label>
          <div className="flex gap-2">
            <input
              type="text"
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder={bi(
                'سؤال عملیاتی خود را درباره موجودی، کمبود یا حمل‌ونقل بنویسید...',
                'Ask an operational question about shortages, transfers, or SOPs...',
              )}
              className="flex-1 rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-400 focus:outline-none"
            />
            <button
              type="submit"
              disabled={mutation.isPending || !question.trim()}
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-4 py-2.5 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-50 transition"
            >
              <Send className="h-3.5 w-3.5" />
              <span>{bi('ارسال', 'Ask')}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
