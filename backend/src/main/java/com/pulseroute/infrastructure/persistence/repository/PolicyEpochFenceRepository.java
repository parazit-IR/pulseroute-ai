package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.PolicyEpochFence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PolicyEpochFenceRepository extends JpaRepository<PolicyEpochFence, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM PolicyEpochFence f WHERE f.id = :id")
    Optional<PolicyEpochFence> findByIdForUpdate(@Param("id") Integer id);
}
