package com.pulseroute.application.service;

import com.pulseroute.domain.exception.DomainInvariantException;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import com.pulseroute.infrastructure.persistence.entity.KnowledgeDocument;
import com.pulseroute.infrastructure.persistence.entity.OrganizationalPolicy;
import com.pulseroute.infrastructure.persistence.repository.KnowledgeDocumentRepository;
import com.pulseroute.infrastructure.persistence.repository.OrganizationalPolicyRepository;
import com.pulseroute.infrastructure.security.AiServiceClient;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class KnowledgeService {

    private final KnowledgeDocumentRepository documentRepository;
    private final OrganizationalPolicyRepository policyRepository;
    private final OrganizationalPolicyService organizationalPolicyService;
    private final AiServiceClient aiServiceClient;
    private final PulseRouteProperties properties;
    private final AuditService auditService;

    public KnowledgeService(
            KnowledgeDocumentRepository documentRepository,
            OrganizationalPolicyRepository policyRepository,
            OrganizationalPolicyService organizationalPolicyService,
            AiServiceClient aiServiceClient,
            PulseRouteProperties properties,
            AuditService auditService
    ) {
        this.documentRepository = documentRepository;
        this.policyRepository = policyRepository;
        this.organizationalPolicyService = organizationalPolicyService;
        this.aiServiceClient = aiServiceClient;
        this.properties = properties;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDocuments() {
        return documentRepository.findAllByOrderByDocCodeAsc().stream().map(this::toDocDto).toList();
    }

    @Transactional
    public Map<String, Object> ingestDocument(Map<String, Object> payload) {
        String docCode = String.valueOf(payload.getOrDefault("docCode", "POL-CUST-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase())).trim();
        String titleEn = String.valueOf(payload.getOrDefault("titleEn", "")).trim();
        String titleFa = String.valueOf(payload.getOrDefault("titleFa", titleEn)).trim();
        String category = String.valueOf(payload.getOrDefault("category", "OPERATIONS")).trim();
        String language = String.valueOf(payload.getOrDefault("language", "bilingual")).trim();
        String version = String.valueOf(payload.getOrDefault("docVersion", "1.0")).trim();
        String allowedRoles = String.valueOf(payload.getOrDefault("allowedRoles", "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR")).trim();
        String content = String.valueOf(payload.getOrDefault("rawContent", payload.getOrDefault("content", ""))).trim();

        if (titleEn.isBlank() || content.isBlank()) {
            throw new DomainInvariantException("Knowledge document requires titleEn and rawContent");
        }

        int chunks = Math.max(1, (int) Math.ceil(content.length() / 240.0));
        KnowledgeDocument doc = documentRepository.findByDocCode(docCode).orElseGet(KnowledgeDocument::new);
        doc.setDocCode(docCode);
        doc.setTitleEn(titleEn);
        doc.setTitleFa(titleFa);
        doc.setCategory(category);
        doc.setLanguage(language);
        doc.setDocVersion(version);
        doc.setAllowedRoles(allowedRoles);
        doc.setSynthetic(true);
        doc.setRawContent(content);
        doc.setChunkCount(chunks);
        doc.setIndexedAt(Instant.now());

        KnowledgeDocument saved = documentRepository.save(doc);

        // Best-effort index into ai-service vector store
        aiServiceClient.postJson("/internal/v1/rag/ingest", Map.of(
                "doc_code", saved.getDocCode(),
                "title", saved.getTitleEn(),
                "language", saved.getLanguage(),
                "category", saved.getCategory(),
                "version", saved.getDocVersion(),
                "allowed_roles", Arrays.asList(saved.getAllowedRoles().split(",")),
                "content", saved.getRawContent(),
                "is_synthetic", true
        ), Duration.ofSeconds(5));

        auditService.record("KNOWLEDGE", "KNOWLEDGE_DOCUMENT_INGESTED", "KNOWLEDGE_DOCUMENT", saved.getDocCode(),
                Map.of("category", saved.getCategory(), "chunks", saved.getChunkCount()));

        // Never auto-activate any policy on document ingestion; optionally extract DRAFT candidates only
        if (Boolean.TRUE.equals(payload.get("autoExtractDraft"))) {
            organizationalPolicyService.extractFromDocument(saved.getDocCode());
        }
        return toDocDto(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> search(String query, int topK) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        int safeTopK = Math.min(20, Math.max(1, topK));

        Optional<Map<String, Object>> aiResp = aiServiceClient.postJson("/internal/v1/rag/retrieve", Map.of(
                "query", query != null ? query : "",
                "user_role", actor.role(),
                "top_k", safeTopK
        ), Duration.ofSeconds(5));

        if (aiResp.isPresent() && aiResp.get().get("chunks") instanceof List<?> chunks) {
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("embeddingProvider", aiResp.get().getOrDefault("embedding_provider", properties.getProviders().getEmbedding()));
            resp.put("vectorStoreProvider", aiResp.get().getOrDefault("vector_store_provider", properties.getProviders().getVectorStore()));
            resp.put("results", chunks);
            return resp;
        }

        // Role-filtered local lexical fallback
        String qLower = query != null ? query.toLowerCase(Locale.ROOT) : "";
        String[] terms = qLower.split("\\s+");
        List<Map<String, Object>> scored = new ArrayList<>();
        for (KnowledgeDocument doc : documentRepository.findAllByOrderByDocCodeAsc()) {
            if (!doc.getAllowedRoles().contains(actor.role()) && !"ADMIN".equals(actor.role())) {
                continue;
            }
            String hay = (doc.getDocCode() + " " + doc.getTitleEn() + " " + doc.getTitleFa() + " " + doc.getRawContent()).toLowerCase(Locale.ROOT);
            int hits = 0;
            for (String t : terms) {
                if (!t.isBlank() && hay.contains(t)) hits++;
            }
            double score = terms.length == 0 ? 0.5 : Math.min(0.98, 0.45 + 0.5 * ((double) hits / Math.max(1, terms.length)));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("docCode", doc.getDocCode());
            item.put("titleEn", doc.getTitleEn());
            item.put("titleFa", doc.getTitleFa());
            item.put("version", doc.getDocVersion());
            item.put("snippet", doc.getRawContent().length() > 260 ? doc.getRawContent().substring(0, 260) + "..." : doc.getRawContent());
            item.put("score", Math.round(score * 100.0) / 100.0);
            scored.add(item);
        }
        scored.sort((a, b) -> Double.compare((double) b.get("score"), (double) a.get("score")));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("embeddingProvider", properties.getProviders().getEmbedding());
        resp.put("vectorStoreProvider", properties.getProviders().getVectorStore());
        resp.put("results", scored.stream().limit(safeTopK).toList());
        return resp;
    }

    @Transactional
    public Map<String, Object> reindex() {
        List<KnowledgeDocument> docs = documentRepository.findAllByOrderByDocCodeAsc();
        int totalChunks = 0;
        Instant now = Instant.now();
        for (KnowledgeDocument doc : docs) {
            doc.setIndexedAt(now);
            totalChunks += Math.max(1, doc.getChunkCount());
            documentRepository.save(doc);
            aiServiceClient.postJson("/internal/v1/rag/ingest", Map.of(
                    "doc_code", doc.getDocCode(),
                    "title", doc.getTitleEn(),
                    "language", doc.getLanguage(),
                    "category", doc.getCategory(),
                    "version", doc.getDocVersion(),
                    "allowed_roles", Arrays.asList(doc.getAllowedRoles().split(",")),
                    "content", doc.getRawContent(),
                    "is_synthetic", true
            ), Duration.ofSeconds(3));
        }
        auditService.record("KNOWLEDGE", "KNOWLEDGE_REINDEXED", "KNOWLEDGE_BASE", "ALL",
                Map.of("documentsIndexed", docs.size(), "chunksIndexed", totalChunks));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("documentsIndexed", docs.size());
        resp.put("chunksIndexed", totalChunks);
        return resp;
    }

    private Map<String, Object> toDocDto(KnowledgeDocument doc) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", doc.getId());
        dto.put("docCode", doc.getDocCode());
        dto.put("titleEn", doc.getTitleEn());
        dto.put("titleFa", doc.getTitleFa());
        dto.put("category", doc.getCategory());
        dto.put("language", doc.getLanguage());
        dto.put("docVersion", doc.getDocVersion());
        dto.put("allowedRoles", doc.getAllowedRoles());
        dto.put("synthetic", doc.isSynthetic());
        dto.put("rawContent", doc.getRawContent());
        dto.put("chunkCount", doc.getChunkCount());
        dto.put("indexedAt", doc.getIndexedAt().toString());
        List<OrganizationalPolicy> linked = policyRepository.findBySourceDocumentCodeOrderByPolicyCodeAsc(doc.getDocCode());
        dto.put("extractedPolicies", linked.stream().map(organizationalPolicyService::toPolicyDto).toList());
        return dto;
    }
}
