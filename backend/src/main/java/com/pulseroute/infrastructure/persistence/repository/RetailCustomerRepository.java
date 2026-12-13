package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.RetailCustomer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RetailCustomerRepository extends JpaRepository<RetailCustomer, Long> {
    Optional<RetailCustomer> findByCustomerCode(String customerCode);
    List<RetailCustomer> findByAssignedWarehouseCode(String assignedWarehouseCode);
}
