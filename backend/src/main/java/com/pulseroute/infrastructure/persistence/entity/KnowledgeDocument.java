package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "knowledge_documents")
public class KnowledgeDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "doc_code", length = 64, nullable = false, unique = true)
    private String docCode;

    @Column(name = "title_en", length = 200, nullable = false)
    private String titleEn;

    @Column(name = "title_fa", length = 200, nullable = false)
    private String titleFa;

    @Column(name = "category", length = 64, nullable = false)
    private String category;

    @Column(name = "language", length = 24, nullable = false)
    private String language;

    @Column(name = "doc_version", length = 24, nullable = false)
    private String docVersion = "1.0";

    @Column(name = "allowed_roles", length = 200, nullable = false)
    private String allowedRoles = "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR";

    @Column(name = "is_synthetic", nullable = false)
    private boolean synthetic = true;

    @Column(name = "raw_content", columnDefinition = "TEXT", nullable = false)
    private String rawContent;

    @Column(name = "chunk_count", nullable = false)
    private int chunkCount = 0;

    @Column(name = "indexed_at", nullable = false)
    private Instant indexedAt = Instant.now();

    public KnowledgeDocument() {
    }

    public KnowledgeDocument(String docCode, String titleEn, String titleFa, String category,
                             String language, String docVersion, String allowedRoles,
                             boolean synthetic, String rawContent, int chunkCount, Instant indexedAt) {
        this.docCode = docCode;
        this.titleEn = titleEn;
        this.titleFa = titleFa;
        this.category = category;
        this.language = language;
        this.docVersion = docVersion;
        this.allowedRoles = allowedRoles;
        this.synthetic = synthetic;
        this.rawContent = rawContent;
        this.chunkCount = chunkCount;
        this.indexedAt = indexedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getDocCode() { return docCode; }
    public void setDocCode(String docCode) { this.docCode = docCode; }
    public String getTitleEn() { return titleEn; }
    public void setTitleEn(String titleEn) { this.titleEn = titleEn; }
    public String getTitleFa() { return titleFa; }
    public void setTitleFa(String titleFa) { this.titleFa = titleFa; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getDocVersion() { return docVersion; }
    public void setDocVersion(String docVersion) { this.docVersion = docVersion; }
    public String getAllowedRoles() { return allowedRoles; }
    public void setAllowedRoles(String allowedRoles) { this.allowedRoles = allowedRoles; }
    public boolean isSynthetic() { return synthetic; }
    public void setSynthetic(boolean synthetic) { this.synthetic = synthetic; }
    public String getRawContent() { return rawContent; }
    public void setRawContent(String rawContent) { this.rawContent = rawContent; }
    public int getChunkCount() { return chunkCount; }
    public void setChunkCount(int chunkCount) { this.chunkCount = chunkCount; }
    public Instant getIndexedAt() { return indexedAt; }
    public void setIndexedAt(Instant indexedAt) { this.indexedAt = indexedAt; }
}
