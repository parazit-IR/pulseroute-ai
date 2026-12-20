import React, { useMemo, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Ban,
  BookOpen,
  CheckCircle2,
  Plus,
  RefreshCw,
  Search,
  ShieldAlert,
  Sparkles,
  Zap,
} from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { usePreferences } from '../context/PreferencesContext';
import type {
  KnowledgeDocDto,
  KnowledgeSearchResponse,
  OrganizationalPolicyDto,
} from '../types/api';
import {
  ErrorBanner,
  LoadingState,
  PolicyPriorityBadge,
  PolicyStatusBadge,
  SyntheticBadge,
} from '../components/ui/Badges';
import { EmptyState, ModalShell, PageHeader } from '../components/ui/PagePrimitives';

const PERSIAN_TEXT_REGEX = /[\u0600-\u06FF]/;

function getDocumentFullContent(doc: KnowledgeDocDto, lang: 'fa' | 'en'): string {
  if (doc.rawContent && doc.rawContent.trim().length > 0) {
    return doc.rawContent;
  }
  if (lang === 'fa') {
    return doc.contentFa || doc.contentEn || doc.content || '';
  }
  return doc.contentEn || doc.contentFa || doc.content || '';
}

function isPersianDoc(doc: KnowledgeDocDto, contentText: string): boolean {
  const docLang = (doc.language || '').toLowerCase();
  if (docLang === 'fa' || docLang === 'persian' || docLang === 'farsi') {
    return true;
  }
  return PERSIAN_TEXT_REGEX.test(contentText);
}

export function KnowledgePage() {
  const { canApprove } = useAuth();
  const { bi, lang, t, fmtNumber } = usePreferences();
  const queryClient = useQueryClient();

  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<KnowledgeSearchResponse | null>(null);
  const [selectedDocCode, setSelectedDocCode] = useState<string | null>(null);
  const [reindexMsg, setReindexMsg] = useState<string | null>(null);
  const [policyMsg, setPolicyMsg] = useState<string | null>(null);

  // Ingest modal state
  const [ingestOpen, setIngestOpen] = useState(false);
  const [docCode, setDocCode] = useState('SOP-CUSTOM-010');
  const [titleEn, setTitleEn] = useState('Synthetic Emergency Dispatch Protocol');
  const [titleFa, setTitleFa] = useState('آیین‌نامه مصنوعی اعزام اضطراری ناوگان');
  const [category, setCategory] = useState('EMERGENCY_LOGISTICS');
  const [version, setVersion] = useState('1.0');
  const [content, setContent] = useState('');

  const docsQuery = useQuery({
    queryKey: ['knowledge-docs'],
    queryFn: api.getKnowledgeDocuments,
  });

  const policiesQuery = useQuery({
    queryKey: ['policies'],
    queryFn: () => api.getPolicies(),
  });

  const invalidatePolicyState = () => {
    queryClient.invalidateQueries({ queryKey: ['policies'] });
    queryClient.invalidateQueries({ queryKey: ['active-policies'] });
    queryClient.invalidateQueries({ queryKey: ['knowledge-docs'] });
    queryClient.invalidateQueries({ queryKey: ['approvals'] });
    queryClient.invalidateQueries({ queryKey: ['recommendations'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard-summary'] });
  };

  const searchMutation = useMutation({
    mutationFn: (q: string) => api.searchKnowledge({ query: q, topK: 5 }),
    onSuccess: (res) => setSearchResults(res),
  });

  const reindexMutation = useMutation({
    mutationFn: api.reindexKnowledge,
    onSuccess: (res) => {
      setReindexMsg(
        bi(
          `بازسازی شاخص برداری انجام شد: ${res.documentsIndexed} سند و ${res.chunksIndexed} قطعه.`,
          `Reindexed ${res.documentsIndexed} documents and ${res.chunksIndexed} chunks.`,
        ),
      );
      queryClient.invalidateQueries({ queryKey: ['knowledge-docs'] });
    },
  });

  const ingestMutation = useMutation({
    mutationFn: api.ingestKnowledgeDocument,
    onSuccess: () => {
      setIngestOpen(false);
      setContent('');
      invalidatePolicyState();
    },
  });

  const extractPolicyMutation = useMutation({
    mutationFn: (targetDocCode: string) => api.extractPolicies(targetDocCode),
    onSuccess: (extracted, targetDocCode) => {
      setPolicyMsg(
        extracted.length > 0
          ? bi(
              `${fmtNumber(extracted.length, 0)} قانون کاندید از سند ${targetDocCode} استخراج شد.`,
              `Extracted ${extracted.length} candidate policy rule(s) from ${targetDocCode}.`,
            )
          : bi(
              `استخراج قانون برای سند ${targetDocCode} انجام شد اما قانون اجرایی جدیدی یافت نشد.`,
              `Extraction completed for ${targetDocCode}; no new enforceable rules found.`,
            ),
      );
      invalidatePolicyState();
    },
  });

  const approvePolicyMutation = useMutation({
    mutationFn: (policyCode: string) =>
      api.approvePolicy(policyCode, 'Approved from Knowledge Base Policy Engine'),
    onSuccess: (updated) => {
      setPolicyMsg(
        bi(
          `قانون ${updated.policyCode} تأیید شد (وضعیت: ${updated.status}).`,
          `Policy ${updated.policyCode} approved (status: ${updated.status}).`,
        ),
      );
      invalidatePolicyState();
    },
  });

  const activatePolicyMutation = useMutation({
    mutationFn: (policyCode: string) =>
      api.activatePolicy(policyCode, 'Activated from Knowledge Base Policy Engine'),
    onSuccess: (updated) => {
      setPolicyMsg(
        bi(
          `قانون ${updated.policyCode} فعال شد و اکنون در موتور بهینه‌سازی و کارتابل تأیید اعمال می‌شود.`,
          `Policy ${updated.policyCode} is now ACTIVE and enforced across optimization and approvals.`,
        ),
      );
      invalidatePolicyState();
    },
  });

  const deactivatePolicyMutation = useMutation({
    mutationFn: (policyCode: string) =>
      api.deactivatePolicy(policyCode, 'Deactivated from Knowledge Base Policy Engine'),
    onSuccess: (updated) => {
      setPolicyMsg(
        bi(
          `قانون ${updated.policyCode} غیرفعال شد.`,
          `Policy ${updated.policyCode} has been deactivated.`,
        ),
      );
      invalidatePolicyState();
    },
  });

  const docs = docsQuery.data || [];
  const allPolicies = policiesQuery.data || [];
  const selectedDoc =
    docs.find((d) => d.docCode === selectedDocCode) || (docs.length > 0 ? docs[0] : null);

  const selectedDocContent = selectedDoc ? getDocumentFullContent(selectedDoc, lang) : '';
  const selectedDocIsRtl = selectedDoc ? isPersianDoc(selectedDoc, selectedDocContent) : lang === 'fa';

  const selectedDocPolicies = useMemo<OrganizationalPolicyDto[]>(() => {
    if (!selectedDoc) return [];
    const byCode = new Map<string, OrganizationalPolicyDto>();
    for (const p of selectedDoc.extractedPolicies || []) {
      byCode.set(p.policyCode, p);
    }
    for (const p of allPolicies) {
      if (p.sourceDocumentCode === selectedDoc.docCode) {
        byCode.set(p.policyCode, p);
      }
    }
    return Array.from(byCode.values());
  }, [selectedDoc, allPolicies]);

  const policyActionPending =
    approvePolicyMutation.isPending ||
    activatePolicyMutation.isPending ||
    deactivatePolicyMutation.isPending;

  const policyActionError =
    extractPolicyMutation.error ||
    approvePolicyMutation.error ||
    activatePolicyMutation.error ||
    deactivatePolicyMutation.error;

  const renderPolicyRuleText = (policy: OrganizationalPolicyDto) => {
    const text = bi(
      policy.ruleTextFa || policy.descriptionFa || policy.rawText || policy.titleFa,
      policy.ruleTextEn || policy.descriptionEn || policy.rawText || policy.titleEn,
    );
    const isRtl = PERSIAN_TEXT_REGEX.test(text || '');
    return (
      <p
        dir={isRtl ? 'rtl' : 'ltr'}
        className="text-xs text-slate-300 leading-relaxed whitespace-pre-line"
      >
        {text || '—'}
      </p>
    );
  };

  const renderPolicyActions = (policy: OrganizationalPolicyDto) => {
    if (!canApprove) return null;
    const status = (policy.status || '').toUpperCase();
    return (
      <div className="flex flex-wrap items-center gap-1.5">
        {status === 'DRAFT' && (
          <button
            type="button"
            data-testid={`approve-policy-${policy.policyCode}`}
            disabled={policyActionPending}
            onClick={() => {
              setPolicyMsg(null);
              approvePolicyMutation.mutate(policy.policyCode);
            }}
            className="inline-flex items-center gap-1 rounded-lg bg-cyan-500 px-2.5 py-1 text-[11px] font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-40 transition"
          >
            <CheckCircle2 className="h-3 w-3" />
            <span>{t.policy.actions.approve}</span>
          </button>
        )}
        {status === 'APPROVED' && (
          <button
            type="button"
            data-testid={`activate-policy-${policy.policyCode}`}
            disabled={policyActionPending}
            onClick={() => {
              setPolicyMsg(null);
              activatePolicyMutation.mutate(policy.policyCode);
            }}
            className="inline-flex items-center gap-1 rounded-lg bg-emerald-500 px-2.5 py-1 text-[11px] font-bold text-slate-950 hover:bg-emerald-400 disabled:opacity-40 transition"
          >
            <Zap className="h-3 w-3" />
            <span>{t.policy.actions.activate}</span>
          </button>
        )}
        {status === 'ACTIVE' && (
          <button
            type="button"
            data-testid={`deactivate-policy-${policy.policyCode}`}
            disabled={policyActionPending}
            onClick={() => {
              setPolicyMsg(null);
              deactivatePolicyMutation.mutate(policy.policyCode);
            }}
            className="inline-flex items-center gap-1 rounded-lg border border-rose-500/40 bg-rose-500/15 px-2.5 py-1 text-[11px] font-semibold text-rose-200 hover:bg-rose-500/25 disabled:opacity-40 transition"
          >
            <Ban className="h-3 w-3" />
            <span>{t.policy.actions.deactivate}</span>
          </button>
        )}
      </div>
    );
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title={t.nav.knowledge}
        subtitle={bi(
          'پایگاه دانش ۹ سند آیین‌نامه مصنوعی دوزبانه (SOP) به همراه جستجوی معنایی RAG و بازسازی شاخص برداری',
          'Bilingual SOP knowledge base (9 synthetic policy documents) with semantic RAG search, ingestion & vector reindexing',
        )}
        actions={
          <>
            <button
              type="button"
              onClick={() => setIngestOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 transition"
            >
              <Plus className="h-4 w-4" />
              <span>{bi('افزودن آیین‌نامه جدید', 'Ingest SOP Document')}</span>
            </button>
            <button
              type="button"
              disabled={reindexMutation.isPending}
              onClick={() => {
                setReindexMsg(null);
                reindexMutation.mutate();
              }}
              className="inline-flex items-center gap-1.5 rounded-xl border border-indigo-500/40 bg-indigo-500/15 px-3.5 py-2 text-xs font-semibold text-indigo-200 hover:bg-indigo-500/25 disabled:opacity-50 transition"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${reindexMutation.isPending ? 'animate-spin' : ''}`} />
              <span>{bi('بازسازی شاخص RAG', 'Reindex Vector Store')}</span>
            </button>
          </>
        }
      />

      {/* Semantic RAG Search Bar */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (searchQuery.trim()) searchMutation.mutate(searchQuery.trim());
        }}
        className="rounded-2xl border border-slate-800 bg-slate-900/80 p-4 flex flex-wrap gap-3"
      >
        <div className="relative flex-1 min-w-[240px]">
          <Search className="pointer-events-none absolute top-1/2 start-3 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder={bi(
              'جستجوی معنایی در آیین‌نامه‌ها (مثلاً: سقف مجوز مدیر لجستیک، انتقال اضطراری، زنجیره سرد)...',
              'Semantic RAG search across SOPs (e.g., emergency transfer threshold, cold-chain SLA)...',
            )}
            className="w-full rounded-xl border border-slate-700 bg-slate-950 ps-9 pe-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
          />
        </div>
        <button
          type="submit"
          disabled={searchMutation.isPending || !searchQuery.trim()}
          className="rounded-xl bg-emerald-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-400 disabled:opacity-50"
        >
          {searchMutation.isPending ? bi('در حال جستجو...', 'Searching...') : bi('جستجوی معنایی RAG', 'Semantic Search')}
        </button>
      </form>

      {reindexMsg && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-500/40 bg-emerald-500/15 p-3 text-xs text-emerald-200">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{reindexMsg}</span>
        </div>
      )}

      {policyMsg && (
        <div className="flex items-center gap-2 rounded-xl border border-cyan-500/40 bg-cyan-500/15 p-3 text-xs text-cyan-200">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{policyMsg}</span>
        </div>
      )}

      {searchMutation.isError && <ErrorBanner error={searchMutation.error} />}
      {reindexMutation.isError && <ErrorBanner error={reindexMutation.error} />}
      {Boolean(policyActionError) && <ErrorBanner error={policyActionError} />}

      {/* Search Results */}
      {searchResults && (
        <div className="rounded-2xl border border-indigo-500/35 bg-indigo-950/20 p-5 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-indigo-200">
              {bi('نتایج جستجوی معنایی (RAG)', 'Semantic RAG Search Results')}
            </h2>
            <span className="text-[11px] font-mono text-indigo-300">
              {searchResults.embeddingProvider} · {searchResults.vectorStoreProvider}
            </span>
          </div>
          {searchResults.results.length === 0 ? (
            <p className="text-xs text-slate-400">
              {bi('نتیجه‌ای یافت نشد.', 'No matching chunks found.')}
            </p>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {searchResults.results.map((r, i) => (
                <div
                  key={i}
                  className="rounded-xl border border-slate-800 bg-slate-950/80 p-3.5 text-xs space-y-1.5"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-cyan-300">
                      [{r.docCode} v{r.version}] {bi(r.titleFa, r.titleEn)}
                    </span>
                    <span className="rounded bg-emerald-500/15 px-1.5 py-0.5 font-mono text-[10px] text-emerald-300">
                      {Math.round((r.score || 0) * 100)}%
                    </span>
                  </div>
                  <p className="text-slate-300 leading-relaxed">{r.snippet || r.content}</p>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Documents List & Viewer */}
      {docsQuery.isLoading ? (
        <LoadingState />
      ) : docsQuery.isError ? (
        <ErrorBanner error={docsQuery.error} onRetry={() => docsQuery.refetch()} />
      ) : docs.length === 0 ? (
        <EmptyState message={bi('سندی در پایگاه دانش ثبت نشده است.', 'No SOP documents found.')} />
      ) : (
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
          <div className="xl:col-span-5 space-y-2.5">
            {docs.map((doc) => {
              const isSelected = selectedDoc?.docCode === doc.docCode;
              return (
                <button
                  key={doc.docCode}
                  type="button"
                  onClick={() => setSelectedDocCode(doc.docCode)}
                  className={`w-full text-start rounded-2xl border p-4 transition ${
                    isSelected
                      ? 'border-cyan-500/60 bg-cyan-500/10'
                      : 'border-slate-800 bg-slate-900/75 hover:border-slate-700'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-bold text-cyan-300">
                      {doc.docCode} · v{doc.version || doc.docVersion || '1.0'}
                    </span>
                    {doc.chunkCount !== undefined && (
                      <span className="text-[10px] text-slate-400">
                        {fmtNumber(doc.chunkCount, 0)} chunks
                      </span>
                    )}
                  </div>
                  <div className="mt-1 text-xs font-bold text-slate-100">
                    {bi(doc.titleFa, doc.titleEn)}
                  </div>
                  {doc.category && (
                    <div className="mt-1 text-[11px] text-slate-400">{doc.category}</div>
                  )}
                </button>
              );
            })}
          </div>

          <div className="xl:col-span-7 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4">
            {selectedDoc ? (
              <>
                <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-800 pb-3">
                  <div>
                    <div className="flex items-center gap-2">
                      <BookOpen className="h-4 w-4 text-cyan-400" />
                      <h2 className="text-sm font-bold text-slate-100">
                        {bi(selectedDoc.titleFa, selectedDoc.titleEn)}
                      </h2>
                    </div>
                    <div className="text-xs text-slate-400 font-mono mt-1">
                      {selectedDoc.docCode} · v{selectedDoc.version || selectedDoc.docVersion || '1.0'} ·{' '}
                      {selectedDoc.category || 'SOP'}
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      type="button"
                      data-testid="extract-policy-btn"
                      disabled={extractPolicyMutation.isPending}
                      onClick={() => {
                        setPolicyMsg(null);
                        extractPolicyMutation.mutate(selectedDoc.docCode);
                      }}
                      className="inline-flex items-center gap-1.5 rounded-xl border border-amber-500/40 bg-amber-500/15 px-3 py-1.5 text-xs font-semibold text-amber-200 hover:bg-amber-500/25 disabled:opacity-50 transition"
                    >
                      <Sparkles className="h-3.5 w-3.5" />
                      <span>
                        {extractPolicyMutation.isPending
                          ? bi('در حال استخراج...', 'Extracting...')
                          : t.policy.extractCandidate}
                      </span>
                    </button>
                    {selectedDoc.synthetic && <SyntheticBadge />}
                  </div>
                </div>

                {/* Complete Untruncated Document Content */}
                <div
                  dir={selectedDocIsRtl ? 'rtl' : 'ltr'}
                  className="whitespace-pre-line break-words text-xs leading-7 text-slate-200 rounded-xl border border-slate-800 bg-slate-950/75 p-4"
                >
                  {selectedDocContent}
                </div>

                {/* Extracted Policies for Selected Document */}
                <div className="space-y-3 border-t border-slate-800 pt-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-xs font-bold text-slate-100 flex items-center gap-1.5">
                      <ShieldAlert className="h-4 w-4 text-amber-400" />
                      <span>
                        {bi('قوانین استخراج‌شده از این سند', 'Extracted Policies for This Document')} (
                        {selectedDocPolicies.length})
                      </span>
                    </h3>
                  </div>

                  {selectedDocPolicies.length === 0 ? (
                    <div className="rounded-xl border border-slate-800/80 bg-slate-950/50 p-3 text-xs text-slate-400">
                      {bi(
                        'هنوز قانونی از این سند استخراج نشده است. روی دکمه «استخراج قانون کاندید» کلیک کنید.',
                        'No structured policies extracted from this document yet. Click "Extract Candidate Policy" to parse rules.',
                      )}
                    </div>
                  ) : (
                    <div className="space-y-2.5">
                      {selectedDocPolicies.map((policy) => (
                        <div
                          key={policy.policyCode}
                          className="rounded-xl border border-slate-800 bg-slate-950/75 p-3.5 space-y-2"
                        >
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <div className="flex flex-wrap items-center gap-1.5">
                              <span className="font-mono text-xs font-bold text-cyan-300">
                                {policy.policyCode}
                              </span>
                              <span className="rounded bg-slate-800 px-1.5 py-0.5 font-mono text-[10px] text-slate-300">
                                v{policy.policyVersion ?? 1}
                              </span>
                              <PolicyPriorityBadge priority={policy.priority} />
                              <PolicyStatusBadge status={policy.status} />
                            </div>
                            {renderPolicyActions(policy)}
                          </div>
                          <div className="flex flex-wrap items-center gap-2 text-[11px] text-slate-400">
                            <span className="font-mono">{policy.policyType}</span>
                            <span>·</span>
                            <span className="font-mono">{policy.scope}</span>
                            {(policy.warehouseCodes || []).length > 0 && (
                              <>
                                <span>·</span>
                                <div className="flex flex-wrap items-center gap-1">
                                  {policy.warehouseCodes.map((wh) => (
                                    <span
                                      key={wh}
                                      className="rounded border border-amber-500/35 bg-amber-500/15 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-amber-200"
                                    >
                                      {wh}
                                    </span>
                                  ))}
                                </div>
                              </>
                            )}
                          </div>
                          {renderPolicyRuleText(policy)}
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              </>
            ) : null}
          </div>
        </div>
      )}

      {/* Organizational Policy Engine — All Policies Table */}
      <section className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2">
            <ShieldAlert className="h-5 w-5 text-cyan-400" />
            <div>
              <h2 className="text-sm font-bold text-slate-100">{t.policy.engineTitle}</h2>
              <p className="text-xs text-slate-400">
                {bi(
                  'قوانین سازمانی ساختاریافته و نسخه‌بندی‌شده با چرخه تأیید انسانی (DRAFT → APPROVED → ACTIVE / INACTIVE)',
                  'Structured, versioned organizational policies with HITL governance (DRAFT → APPROVED → ACTIVE / INACTIVE)',
                )}
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => policiesQuery.refetch()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-slate-950 px-3 py-1.5 text-xs text-slate-200 hover:border-cyan-500/50 transition"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${policiesQuery.isFetching ? 'animate-spin' : ''}`} />
            <span>{t.refresh}</span>
          </button>
        </div>

        {!canApprove && (
          <div className="flex items-center gap-2 rounded-xl border border-amber-500/35 bg-amber-950/20 p-3 text-xs text-amber-200">
            <ShieldAlert className="h-4 w-4 shrink-0 text-amber-400" />
            <span>
              {bi(
                'برای تأیید، فعال‌سازی یا غیرفعال‌سازی قوانین سازمانی، با نقش manager یا admin وارد شوید.',
                'Switch to manager or admin role to approve, activate, or deactivate organizational policies.',
              )}
            </span>
          </div>
        )}

        {policiesQuery.isLoading ? (
          <LoadingState />
        ) : policiesQuery.isError ? (
          <ErrorBanner error={policiesQuery.error} onRetry={() => policiesQuery.refetch()} />
        ) : allPolicies.length === 0 ? (
          <EmptyState
            message={bi(
              'هنوز قانونی در موتور قوانین سازمانی ثبت نشده است.',
              'No organizational policies registered yet.',
            )}
          />
        ) : (
          <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/60">
            <table className="w-full text-xs text-start">
              <thead className="border-b border-slate-800 bg-slate-950/80 text-slate-400">
                <tr>
                  <th className="px-3.5 py-3 text-start font-semibold">
                    {bi('کد / نسخه', 'Policy Code / Version')}
                  </th>
                  <th className="px-3 py-3 text-start font-semibold">
                    {bi('نوع / دامنه', 'Type / Scope')}
                  </th>
                  <th className="px-3 py-3 text-start font-semibold">
                    {bi('اولویت', 'Priority')}
                  </th>
                  <th className="px-3 py-3 text-start font-semibold">
                    {bi('وضعیت', 'Status')}
                  </th>
                  <th className="px-3 py-3 text-start font-semibold">
                    {bi('انبارهای متأثر', 'Affected Warehouses')}
                  </th>
                  <th className="px-3 py-3 text-start font-semibold">
                    {bi('سند مرجع', 'Source Doc')}
                  </th>
                  <th className="px-3 py-3 text-start font-semibold min-w-[240px]">
                    {bi('متن قانون', 'Rule Text')}
                  </th>
                  {canApprove && (
                    <th className="px-3.5 py-3 text-start font-semibold">
                      {bi('عملیات', 'Actions')}
                    </th>
                  )}
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/70">
                {allPolicies.map((policy) => (
                  <tr key={policy.policyCode} className="hover:bg-slate-800/35 align-top">
                    <td className="px-3.5 py-3">
                      <div className="font-mono font-bold text-cyan-300">{policy.policyCode}</div>
                      <div className="mt-0.5 font-mono text-[10px] text-slate-400">
                        v{policy.policyVersion ?? 1}
                      </div>
                    </td>
                    <td className="px-3 py-3">
                      <div className="font-mono text-slate-200">{policy.policyType}</div>
                      <div className="mt-0.5 font-mono text-[10px] text-slate-400">
                        {policy.scope}
                      </div>
                    </td>
                    <td className="px-3 py-3">
                      <PolicyPriorityBadge priority={policy.priority} />
                    </td>
                    <td className="px-3 py-3">
                      <PolicyStatusBadge status={policy.status} />
                    </td>
                    <td className="px-3 py-3">
                      {(policy.warehouseCodes || []).length > 0 ? (
                        <div className="flex flex-wrap gap-1">
                          {policy.warehouseCodes.map((wh) => (
                            <span
                              key={wh}
                              className="rounded border border-amber-500/35 bg-amber-500/15 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-amber-200"
                            >
                              {wh}
                            </span>
                          ))}
                        </div>
                      ) : (
                        <span className="text-slate-500">—</span>
                      )}
                    </td>
                    <td className="px-3 py-3">
                      {policy.sourceDocumentCode ? (
                        <button
                          type="button"
                          onClick={() => setSelectedDocCode(policy.sourceDocumentCode || null)}
                          className="font-mono text-cyan-400 hover:underline"
                        >
                          {policy.sourceDocumentCode}
                        </button>
                      ) : (
                        <span className="text-slate-500">—</span>
                      )}
                    </td>
                    <td className="px-3 py-3">{renderPolicyRuleText(policy)}</td>
                    {canApprove && <td className="px-3.5 py-3">{renderPolicyActions(policy)}</td>}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Ingest Modal */}
      <ModalShell
        open={ingestOpen}
        onClose={() => setIngestOpen(false)}
        title={bi('ثبت آیین‌نامه مصنوعی جدید در پایگاه دانش', 'Ingest New Synthetic SOP Document')}
      >
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            ingestMutation.mutate({
              docCode: docCode.trim(),
              titleEn: titleEn.trim(),
              titleFa: titleFa.trim(),
              category: category.trim(),
              version: version.trim(),
              content: content.trim(),
              allowedRoles: ['ADMIN', 'LOGISTICS_MANAGER', 'WAREHOUSE_OPERATOR', 'ANALYST', 'AUDITOR'],
              synthetic: true,
            });
          }}
        >
          {ingestMutation.isError && <ErrorBanner error={ingestMutation.error} />}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">Doc Code</label>
              <input
                type="text"
                value={docCode}
                onChange={(e) => setDocCode(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">Category</label>
              <input
                type="text"
                value={category}
                onChange={(e) => setCategory(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">Version</label>
              <input
                type="text"
                value={version}
                onChange={(e) => setVersion(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">Title (English)</label>
              <input
                type="text"
                value={titleEn}
                onChange={(e) => setTitleEn(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-300 mb-1">عنوان (فارسی)</label>
              <input
                type="text"
                value={titleFa}
                onChange={(e) => setTitleFa(e.target.value)}
                required
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-slate-100"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-300 mb-1">
              {bi('متن کامل آیین‌نامه', 'SOP Policy Content')}
            </label>
            <textarea
              rows={6}
              value={content}
              onChange={(e) => setContent(e.target.value)}
              required
              placeholder={bi('متن آیین‌نامه را وارد کنید...', 'Enter SOP rules, thresholds & SLA requirements...')}
              className="w-full rounded-xl border border-slate-700 bg-slate-950 p-3 text-xs text-slate-100"
            />
          </div>

          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setIngestOpen(false)}
              className="rounded-xl border border-slate-700 px-4 py-2 text-xs text-slate-300 hover:bg-slate-800"
            >
              {bi('انصراف', 'Cancel')}
            </button>
            <button
              type="submit"
              disabled={ingestMutation.isPending}
              className="rounded-xl bg-cyan-500 px-4 py-2 text-xs font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-50"
            >
              {ingestMutation.isPending ? bi('در حال ثبت...', 'Ingesting...') : bi('ثبت و شاخص‌گذاری', 'Ingest & Index')}
            </button>
          </div>
        </form>
      </ModalShell>
    </div>
  );
}
