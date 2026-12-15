import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { BookOpen, CheckCircle2, Plus, RefreshCw, Search } from 'lucide-react';
import { api } from '../api/client';
import { usePreferences } from '../context/PreferencesContext';
import type { KnowledgeSearchResponse } from '../types/api';
import { ErrorBanner, LoadingState, SyntheticBadge } from '../components/ui/Badges';
import { EmptyState, ModalShell, PageHeader } from '../components/ui/PagePrimitives';

export function KnowledgePage() {
  const { bi, t, fmtNumber } = usePreferences();
  const queryClient = useQueryClient();

  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<KnowledgeSearchResponse | null>(null);
  const [selectedDocCode, setSelectedDocCode] = useState<string | null>(null);
  const [reindexMsg, setReindexMsg] = useState<string | null>(null);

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
      queryClient.invalidateQueries({ queryKey: ['knowledge-docs'] });
    },
  });

  const docs = docsQuery.data || [];
  const selectedDoc =
    docs.find((d) => d.docCode === selectedDocCode) || (docs.length > 0 ? docs[0] : null);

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

      {searchMutation.isError && <ErrorBanner error={searchMutation.error} />}
      {reindexMutation.isError && <ErrorBanner error={reindexMutation.error} />}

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
                      {doc.docCode} · v{doc.version}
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
                      {selectedDoc.docCode} · v{selectedDoc.version} · {selectedDoc.category || 'SOP'}
                    </div>
                  </div>
                  {selectedDoc.synthetic && <SyntheticBadge />}
                </div>

                <div className="whitespace-pre-line text-xs leading-7 text-slate-200 rounded-xl border border-slate-800 bg-slate-950/75 p-4 max-h-[520px] overflow-y-auto">
                  {bi(
                    selectedDoc.contentFa || selectedDoc.content,
                    selectedDoc.contentEn || selectedDoc.content,
                  )}
                </div>
              </>
            ) : null}
          </div>
        </div>
      )}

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
