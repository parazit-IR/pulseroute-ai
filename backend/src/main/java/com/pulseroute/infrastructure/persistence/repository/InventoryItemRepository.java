package com.pulseroute.infrastructure.persistence.repository;

import com.pulseroute.infrastructure.persistence.entity.InventoryItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {

    Optional<InventoryItem> findByWarehouseCodeAndProductSku(String warehouseCode, String productSku);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InventoryItem i WHERE i.warehouseCode = :warehouseCode AND i.productSku = :productSku")
    Optional<InventoryItem> findByWarehouseCodeAndProductSkuForUpdate(
            @Param("warehouseCode") String warehouseCode,
            @Param("productSku") String productSku
    );

    List<InventoryItem> findByWarehouseCode(String warehouseCode);

    List<InventoryItem> findByProductSku(String productSku);
}
