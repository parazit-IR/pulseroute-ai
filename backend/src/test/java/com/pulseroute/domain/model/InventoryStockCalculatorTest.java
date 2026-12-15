package com.pulseroute.domain.model;

import com.pulseroute.domain.exception.ConflictOperationException;
import com.pulseroute.domain.exception.DomainInvariantException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InventoryStockCalculatorTest {

    @Test
    void availableAndTransferableStockRespectBounds() {
        assertEquals(3500, InventoryStockCalculator.availableCartons(3500, 0));
        assertEquals(2500, InventoryStockCalculator.transferableCartons(3500, 0, 1000));
        assertEquals(4500, InventoryStockCalculator.transferableCartons(6000, 0, 1500));
        assertEquals(0, InventoryStockCalculator.transferableCartons(800, 200, 1000));

        assertThrows(DomainInvariantException.class, () -> InventoryStockCalculator.availableCartons(-1, 0));
        assertThrows(DomainInvariantException.class, () -> InventoryStockCalculator.availableCartons(100, 150));
    }

    @Test
    void transferFeasibilityProtectsSafetyStockAndPhysicalAvailable() {
        assertDoesNotThrow(() -> InventoryStockCalculator.assertTransferFeasible(
                "SMN", "PRD-001", 3500, 0, 1000, 2500, false));

        // Breaching safety stock without override -> 409 Conflict
        assertThrows(ConflictOperationException.class, () -> InventoryStockCalculator.assertTransferFeasible(
                "SMN", "PRD-001", 3500, 0, 1000, 2501, false));

        // Emergency override allows using safety stock up to physical available
        assertDoesNotThrow(() -> InventoryStockCalculator.assertTransferFeasible(
                "SMN", "PRD-001", 3500, 0, 1000, 3000, true));

        // Exceeding physical available is always blocked
        assertThrows(ConflictOperationException.class, () -> InventoryStockCalculator.assertTransferFeasible(
                "SMN", "PRD-001", 3500, 500, 1000, 3001, true));

        // Non-positive transfer quantity rejected
        assertThrows(DomainInvariantException.class, () -> InventoryStockCalculator.assertTransferFeasible(
                "SMN", "PRD-001", 3500, 0, 1000, 0, false));
    }

    @Test
    void conservationLawVerifiedAcrossTransfers() {
        assertDoesNotThrow(() -> InventoryStockCalculator.assertConservationAfterTransfer(
                3500, 1800, 1000, 4300, 2500));

        assertThrows(DomainInvariantException.class, () -> InventoryStockCalculator.assertConservationAfterTransfer(
                3500, 1800, 1000, 4200, 2500));

        assertThrows(DomainInvariantException.class, () -> InventoryStockCalculator.assertConservationAfterTransfer(
                100, 1800, -50, 1950, 150));
    }

    @Test
    void mashhadCrisisRiskAssessmentMatchesFixture() {
        InventoryStockCalculator.RiskAssessment before = InventoryStockCalculator.assessStockoutRisk(
                1800, 0, 0, 600, 5000);
        assertEquals(3200, before.projectedShortageCartons());
        assertEquals("CRITICAL", before.riskLevel());

        InventoryStockCalculator.RiskAssessment after = InventoryStockCalculator.assessStockoutRisk(
                1800, 0, 3200, 600, 5000);
        assertEquals(0, after.projectedShortageCartons());
        assertNotEquals("CRITICAL", after.riskLevel());
    }
}
