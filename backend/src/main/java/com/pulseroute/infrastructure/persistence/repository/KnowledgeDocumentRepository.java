package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.KnowledgeDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, Long> {
    Optional<KnowledgeDocument> findByDocCode(String docCode);
    List<KnowledgeDocument> findAllByOrderByDocCodeAsc();
}
