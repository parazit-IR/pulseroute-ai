package com.pulseroute.domain.model;

import com.pulseroute.domain.exception.ConflictOperationException;
import com.pulseroute.domain.exception.DomainInvariantException;

public final class InventoryStockCalculator {

    public record RiskAssessment(int projectedShortageCartons, double riskScore, String riskLevel) {}

    private InventoryStockCalculator() {
    }

    public static int availableCartons(int onHandCartons, int reservedCartons) {
        if (onHandCartons < 0 || reservedCartons < 0) {
            throw new DomainInvariantException("Inventory quantities cannot be negative");
        }
        if (reservedCartons > onHandCartons) {
            throw new DomainInvariantException("Reserved cartons (" + reservedCartons
                    + ") cannot exceed on-hand cartons (" + onHandCartons + ")");
        }
        return onHandCartons - reservedCartons;
    }

    public static int transferableCartons(int onHandCartons, int reservedCartons, int safetyStockCartons) {
        int available = availableCartons(onHandCartons, reservedCartons);
        return Math.max(0, available - Math.max(0, safetyStockCartons));
    }

    public static void assertTransferFeasible(
            String warehouseCode,
            String productSku,
            int onHandCartons,
            int reservedCartons,
            int safetyStockCartons,
            int requestedQuantity,
            boolean emergencyOverrideAuthorized
    ) {
        if (requestedQuantity <= 0) {
            throw new DomainInvariantException("INVALID_TRANSFER_QUANTITY",
                    "Transfer quantity must be strictly positive");
        }
        int available = availableCartons(onHandCartons, reservedCartons);
        if (requestedQuantity > available) {
            throw new ConflictOperationException("INSUFFICIENT_INVENTORY",
                    "Insufficient physical available inventory at " + warehouseCode + " for " + productSku
                            + ": available=" + available + ", requested=" + requestedQuantity);
        }
        int maxTransferable = emergencyOverrideAuthorized ? available : Math.max(0, available - safetyStockCartons);
        if (requestedQuantity > maxTransferable) {
            throw new ConflictOperationException("INSUFFICIENT_INVENTORY",
                    "Insufficient transferable inventory above safety stock at " + warehouseCode + " for " + productSku
                            + ": transferable=" + maxTransferable + ", requested=" + requestedQuantity);
        }
    }

    public static void assertConservationAfterTransfer(
            int sourceBefore,
            int destinationBefore,
            int sourceAfter,
            int destinationAfter,
            int transferredCartons
    ) {
        if (sourceAfter < 0 || destinationAfter < 0) {
            throw new DomainInvariantException("Post-transfer stock cannot be negative");
        }
        if (sourceBefore - sourceAfter != transferredCartons || destinationAfter - destinationBefore != transferredCartons) {
            throw new DomainInvariantException("Inventory transfer conservation law violated");
        }
        if ((long) sourceBefore + destinationBefore != (long) sourceAfter + destinationAfter) {
            throw new DomainInvariantException("Total network cartons not conserved across transfer");
        }
    }

    public static RiskAssessment assessStockoutRisk(
            int onHandCartons,
            int reservedCartons,
            int inboundCartons,
            int safetyStockCartons,
            int predicted7dDemandCartons
    ) {
        int effectiveSupply = Math.max(0, onHandCartons - reservedCartons) + Math.max(0, inboundCartons);
        int shortage = Math.max(0, predicted7dDemandCartons - effectiveSupply);
        if (predicted7dDemandCartons <= 0) {
            return new RiskAssessment(0, 0.05, "LOW");
        }
        if (shortage > 0) {
            double ratio = (double) shortage / predicted7dDemandCartons;
            double score = Math.min(0.99, Math.round((0.55 + 0.44 * ratio) * 100.0) / 100.0);
            String level = ratio >= 0.35 || shortage >= 1500 ? "CRITICAL" : "HIGH";
            return new RiskAssessment(shortage, score, level);
        }
        int bufferAboveDemand = effectiveSupply - predicted7dDemandCartons;
        if (bufferAboveDemand < safetyStockCartons) {
            double score = 0.42;
            return new RiskAssessment(0, score, "MEDIUM");
        }
        return new RiskAssessment(0, 0.12, "LOW");
    }
}
