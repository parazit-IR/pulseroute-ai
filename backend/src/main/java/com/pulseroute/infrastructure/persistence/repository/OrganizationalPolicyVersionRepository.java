package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.OrganizationalPolicyVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrganizationalPolicyVersionRepository extends JpaRepository<OrganizationalPolicyVersion, Long> {
    List<OrganizationalPolicyVersion> findByPolicyCodeOrderByPolicyVersionDescCreatedAtDesc(String policyCode);
}
