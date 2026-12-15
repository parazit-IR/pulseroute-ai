package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.Recommendation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {
    Optional<Recommendation> findByRecommendationCode(String recommendationCode);
    Optional<Recommendation> findByIdempotencyKey(String idempotencyKey);
    List<Recommendation> findAllByOrderByCreatedAtDesc();
    List<Recommendation> findByStatusOrderByCreatedAtDesc(String status);
    long countByStatus(String status);
}
