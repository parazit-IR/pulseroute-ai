import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  Ban,
  Bot,
  CheckCircle2,
  Clock,
  FileText,
  History,
  Send,
  ShieldAlert,
  Sparkles,
  Wrench,
} from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import type { AgentQueryResponse } from '../types/api';
import { ErrorBanner, FeasibilityBadge, OperatingProfileBadge } from '../components/ui/Badges';
import { EmptyState, PageHeader } from '../components/ui/PagePrimitives';

export function AssistantPage() {
  const { bi, lang, t, fmtCartons, fmtDate, fmtNumber } = usePreferences();
  const queryClient = useQueryClient();

  const [question, setQuestion] = useState('');
  const [warehouseCode, setWarehouseCode] = useState('MSH');
  const [productSku, setProductSku] = useState('PRD-001');
  const [createPending, setCreatePending] = useState(true);
  const [response, setResponse] = useState<AgentQueryResponse | null>(null);

  const tracesQuery = useQuery({
    queryKey: ['agent-traces'],
    queryFn: api.getAgentTraces,
  });

  const queryMutation = useMutation({
    mutationFn: (q: string) =>
      api.queryAgent({
        question: q,
        language: lang,
        warehouseCode: warehouseCode || undefined,
        productSku: productSku.trim() || undefined,
        createPendingRecommendation: createPending,
      }),
    onSuccess: (data) => {
      setResponse(data);
      queryClient.invalidateQueries({ queryKey: ['agent-traces'] });
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
      queryClient.invalidateQueries({ queryKey: ['recommendations'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
    },
  });

  const presets =
    lang === 'fa'
      ? [
          'تحلیل کمبود ۳۲۰۰ کارتن انبار مشهد برای PRD-001 و ارائه بهینه‌ترین برنامه انتقال با حداقل هزینه و استناد به آیین‌نامه.',
          'قوانین آیین‌نامه انتقال اضطراری بین‌انباری و حدود اختیارات تأیید مدیر لجستیک کدام است؟',
          'وضعیت ناهنجاری‌های حمل‌ونقل، تأخیر مسیرها و ریسک انبارهای بحرانی را گزارش بده.',
        ]
      : [
          'Analyze the 3,200-carton Mashhad shortage for PRD-001 and recommend the minimum-cost transfer plan with SOP citations.',
          'What are the emergency inter-warehouse transfer SOP rules and manager approval limits?',
          'Report active transport anomalies, delayed corridors, and high-risk warehouse stockouts.',
        ];

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!question.trim()) return;
    queryMutation.mutate(question.trim());
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.assistant}
        subtitle={bi(
          'دستیار عملیاتی دوزبانه با فراخوانی ابزارهای واقعی، استنادات RAG آیین‌نامه‌ها، اعتبارسنجی عددی و ثبت پیشنهاد HITL',
          'Bilingual operational copilot with audited tool calls, RAG policy citations, numerical fact validation & HITL recommendation creation',
        )}
      />

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        {/* Main Query & Response Panel */}
        <div className="xl:col-span-8 space-y-5">
          {/* Prompt Composer */}
          <form
            onSubmit={handleSubmit}
            className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4"
          >
            <div className="flex flex-wrap items-center gap-2">
              {presets.map((p, idx) => (
                <button
                  key={idx}
                  type="button"
                  onClick={() => {
                    setQuestion(p);
                    queryMutation.mutate(p);
                  }}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-950/80 px-3 py-1.5 text-xs text-slate-200 hover:border-cyan-500/50 hover:text-cyan-200 transition text-start"
                >
                  <Sparkles className="h-3.5 w-3.5 text-amber-400 shrink-0" />
                  <span className="line-clamp-1">{p}</span>
                </button>
              ))}
            </div>

            <textarea
              rows={3}
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder={bi(
                'سؤال عملیاتی خود را به فارسی یا انگلیسی بنویسید...',
                'Ask an operational logistics question in English or Persian...',
              )}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 p-3.5 text-sm text-slate-100 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
            />

            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex flex-wrap items-center gap-3">
                <input
                  type="text"
                  value={warehouseCode}
                  onChange={(e) => setWarehouseCode(e.target.value)}
                  placeholder="Hub (MSH)"
                  className="w-28 rounded-xl border border-slate-700 bg-slate-950 px-2.5 py-1.5 font-mono text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
                />
                <input
                  type="text"
                  value={productSku}
                  onChange={(e) => setProductSku(e.target.value)}
                  placeholder="SKU (PRD-001)"
                  className="w-32 rounded-xl border border-slate-700 bg-slate-950 px-2.5 py-1.5 font-mono text-xs text-slate-200 focus:border-cyan-500 focus:outline-none"
                />
                <label className="inline-flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={createPending}
                    onChange={(e) => setCreatePending(e.target.checked)}
                    className="rounded border-slate-600 bg-slate-950 text-cyan-500"
                  />
                  <span>{bi('ثبت خودکار پیشنهاد در کارتابل تأیید', 'Create PENDING_APPROVAL recommendation')}</span>
                </label>
              </div>

              <button
                type="submit"
                disabled={queryMutation.isPending || !question.trim()}
                className="inline-flex items-center gap-2 rounded-xl bg-cyan-500 px-5 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-50 transition"
              >
                <Send className="h-3.5 w-3.5" />
                <span>
                  {queryMutation.isPending
                    ? bi('در حال تحلیل...', 'Analyzing...')
                    : bi('ارسال به دستیار AI', 'Ask AI Copilot')}
                </span>
              </button>
            </div>
          </form>

          {queryMutation.isError && <ErrorBanner error={queryMutation.error} />}

          {/* Live Answer Panel */}
          {response && (
            <div className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800 pb-3">
                <div className="flex flex-wrap items-center gap-2">
                  <Bot className="h-5 w-5 text-cyan-400" />
                  <OperatingProfileBadge
                    profile={response.operatingProfile}
                    llmProvider={response.llmProvider}
                    llmModel={response.llmModel}
                    deterministicMock={response.deterministicMock}
                    testId="assistant-profile-badge"
                  />
                  <span className="rounded-md bg-slate-800 px-2 py-0.5 font-mono text-[11px] text-slate-300">
                    intent: {response.intent}
                  </span>
                </div>

                <span
                  className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold ${
                    response.factValidationPassed
                      ? 'border-emerald-500/40 bg-emerald-500/15 text-emerald-300'
                      : 'border-amber-500/40 bg-amber-500/15 text-amber-300'
                  }`}
                >
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  {response.factValidationPassed
                    ? bi('اعتبارسنجی عددی تأیید شد', 'Numerical Fact Validation Passed')
                    : bi('نیازمند بررسی عددی', 'Fact Validation Warning')}
                </span>
              </div>

              <div className="whitespace-pre-line text-sm leading-relaxed text-slate-100">
                {response.answer}
              </div>

              {/* Policy Enforcement Summary in AI Response */}
              {(response.feasibilityStatus ||
                (response.blockedWarehouses || []).length > 0 ||
                (response.appliedPolicies || []).length > 0 ||
                (response.unfulfilledShortageCartons ?? 0) > 0) && (
                <div
                  data-testid="assistant-policy-panel"
                  className="rounded-xl border border-indigo-500/35 bg-indigo-950/20 p-3.5 space-y-2.5 text-xs"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-bold text-indigo-200 flex items-center gap-1.5">
                      <ShieldAlert className="h-4 w-4 text-amber-400" />
                      <span>
                        {bi(
                          'خلاصه اعمال قوانین سازمانی',
                          'Policy Enforcement Summary',
                        )}
                      </span>
                    </span>
                    {response.feasibilityStatus && (
                      <FeasibilityBadge status={response.feasibilityStatus} />
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-3">
                    {(response.blockedWarehouses || []).length > 0 && (
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="text-rose-300 font-semibold">
                          {t.policy.blockedWarehouses}:
                        </span>
                        {(response.blockedWarehouses || []).map((wh) => (
                          <span
                            key={wh}
                            className="inline-flex items-center gap-1 rounded border border-rose-500/40 bg-rose-500/15 px-1.5 py-0.5 font-mono text-[11px] font-semibold text-rose-200"
                          >
                            <Ban className="h-3 w-3" />
                            {wh}
                          </span>
                        ))}
                      </div>
                    )}

                    {(response.unfulfilledShortageCartons ?? 0) > 0 && (
                      <div className="rounded-md border border-rose-500/40 bg-rose-950/40 px-2 py-0.5 font-semibold text-rose-200">
                        {t.policy.remainingShortage}:{' '}
                        {fmtCartons(response.unfulfilledShortageCartons)}
                      </div>
                    )}
                  </div>

                  {(response.appliedPolicies || []).length > 0 && (
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="text-indigo-300 font-semibold">
                        {t.policy.appliedPolicies}:
                      </span>
                      {(response.appliedPolicies || []).map((ap, idx) => (
                        <span
                          key={`${ap.policyCode}-${idx}`}
                          className="rounded border border-indigo-500/35 bg-indigo-500/15 px-2 py-0.5 font-mono text-[11px] text-indigo-100"
                        >
                          {ap.policyCode} v{ap.policyVersion ?? 1}
                          {ap.sourceDocumentCode ? ` (${ap.sourceDocumentCode})` : ''}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {response.createdRecommendationCode && (
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-500/40 bg-amber-500/10 p-3.5 text-xs text-amber-200">
                  <span>
                    {bi('پیشنهاد جدید برای تأیید مدیر ثبت شد:', 'Pending manager recommendation created:')}{' '}
                    <strong className="font-mono">{response.createdRecommendationCode}</strong>
                  </span>
                  <Link
                    to="/approvals"
                    className="rounded-lg bg-amber-500 px-3 py-1.5 font-bold text-slate-950 hover:bg-amber-400"
                  >
                    {bi('باز کردن کارتابل تأیید', 'Go to Approvals')}
                  </Link>
                </div>
              )}

              {/* Audited Tool Calls Timeline */}
              {(response.toolCalls || []).length > 0 && (
                <div className="space-y-2 border-t border-slate-800 pt-4">
                  <h3 className="text-xs font-bold text-slate-300 flex items-center gap-1.5">
                    <Wrench className="h-3.5 w-3.5 text-cyan-400" />
                    <span>{bi('گاه‌شمار ابزارهای فراخوانی‌شده (Audited Tool Calls)', 'Audited Tool Calls Timeline')}</span>
                  </h3>
                  <div className="space-y-1.5">
                    {response.toolCalls.map((tc, idx) => (
                      <div
                        key={idx}
                        className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-800 bg-slate-950/75 px-3 py-2 text-xs"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <span className="font-mono font-bold text-cyan-300">{tc.toolName}</span>
                          <span className="text-slate-400 truncate">{tc.summary}</span>
                        </div>
                        <div className="flex items-center gap-2 shrink-0">
                          <span className="rounded bg-emerald-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-300">
                            {tc.status}
                          </span>
                          <span className="font-mono text-[11px] text-slate-400">
                            {fmtNumber(tc.durationMs, 0)}ms
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* Policy Citations */}
              {(response.citations || []).length > 0 && (
                <div className="space-y-2 border-t border-slate-800 pt-4">
                  <h3 className="text-xs font-bold text-slate-300 flex items-center gap-1.5">
                    <FileText className="h-3.5 w-3.5 text-indigo-400" />
                    <span>{bi('استنادات آیین‌نامه‌های عملیاتی (SOP RAG)', 'Policy Citations (RAG)')}</span>
                  </h3>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
                    {response.citations.map((cit, idx) => (
                      <div
                        key={idx}
                        className="rounded-xl border border-slate-800 bg-slate-950/75 p-3 text-xs space-y-1"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-bold text-indigo-300">
                            [{cit.docCode} v{cit.version}] {bi(cit.titleFa, cit.titleEn)}
                          </span>
                          <span className="rounded bg-indigo-500/15 px-1.5 py-0.5 font-mono text-[10px] text-indigo-200">
                            {Math.round((cit.score || 0) * 100)}%
                          </span>
                        </div>
                        <p className="text-slate-400 leading-relaxed line-clamp-3">{cit.snippet}</p>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Past Execution Traces Sidebar */}
        <div className="xl:col-span-4 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-3">
          <div className="flex items-center justify-between border-b border-slate-800 pb-3">
            <h2 className="text-sm font-bold text-slate-100 flex items-center gap-2">
              <History className="h-4 w-4 text-cyan-400" />
              <span>{bi('تاریخچه اجراها و ردپاهای AI', 'Past Execution Traces')}</span>
            </h2>
            <span className="text-xs text-slate-400">{(tracesQuery.data || []).length}</span>
          </div>

          {(tracesQuery.data || []).length === 0 ? (
            <EmptyState message={bi('هنوز ردپایی ثبت نشده است.', 'No agent traces yet.')} />
          ) : (
            <div className="space-y-2.5 max-h-[600px] overflow-y-auto pe-1">
              {(tracesQuery.data || []).map((tr) => (
                <div
                  key={tr.traceId}
                  className="rounded-xl border border-slate-800 bg-slate-950/75 p-3 text-xs space-y-1.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-[10px] text-cyan-300 truncate">
                      {tr.traceId}
                    </span>
                    <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] text-slate-300">
                      {tr.operatingProfile}
                    </span>
                  </div>
                  <div className="font-semibold text-slate-100 line-clamp-2">{tr.question}</div>
                  <div className="flex items-center justify-between text-[11px] text-slate-400">
                    <span className="inline-flex items-center gap-1">
                      <Clock className="h-3 w-3" />
                      {fmtDate(tr.createdAt)}
                    </span>
                    <span className="text-emerald-300">{tr.intent}</span>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
