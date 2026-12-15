package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.ApprovalRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApprovalRecordRepository extends JpaRepository<ApprovalRecord, Long> {
    List<ApprovalRecord> findByRecommendationIdOrderByCreatedAtDesc(Long recommendationId);
    List<ApprovalRecord> findTop100ByOrderByCreatedAtDesc();
}
