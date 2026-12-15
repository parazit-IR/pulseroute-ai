package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.AgentExecutionTrace;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AgentExecutionTraceRepository extends JpaRepository<AgentExecutionTrace, Long> {
    Optional<AgentExecutionTrace> findByTraceId(String traceId);
    List<AgentExecutionTrace> findTop50ByOrderByCreatedAtDesc();
}
