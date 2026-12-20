package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.OrganizationalPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrganizationalPolicyRepository extends JpaRepository<OrganizationalPolicy, Long> {
    Optional<OrganizationalPolicy> findByPolicyCode(String policyCode);
    List<OrganizationalPolicy> findByStatusOrderByPolicyCodeAsc(String status);
    List<OrganizationalPolicy> findBySourceDocumentCodeOrderByPolicyCodeAsc(String sourceDocumentCode);
    List<OrganizationalPolicy> findAllByOrderByPolicyCodeAsc();
    Optional<OrganizationalPolicy> findFirstBySourceDocumentCodeAndOriginalRule(String sourceDocumentCode, String originalRule);
}
