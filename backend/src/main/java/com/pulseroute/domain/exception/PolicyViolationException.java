package com.pulseroute.domain.exception;

public class PolicyViolationException extends DomainException {

    private final String warehouseCode;
    private final String policyId;
    private final int policyVersion;
    private final String sourceDocumentCode;
    private final String messageFa;

    public PolicyViolationException(
            String warehouseCode,
            String policyId,
            int policyVersion,
            String sourceDocumentCode,
            String messageEn,
            String messageFa
    ) {
        this("WAREHOUSE_OUTBOUND_BLOCKED", warehouseCode, policyId, policyVersion, sourceDocumentCode, messageEn, messageFa);
    }

    public PolicyViolationException(
            String errorCode,
            String warehouseCode,
            String policyId,
            int policyVersion,
            String sourceDocumentCode,
            String messageEn,
            String messageFa
    ) {
        super(errorCode, messageEn);
        this.warehouseCode = warehouseCode;
        this.policyId = policyId;
        this.policyVersion = policyVersion;
        this.sourceDocumentCode = sourceDocumentCode;
        this.messageFa = messageFa;
    }

    public String getWarehouseCode() {
        return warehouseCode;
    }

    public String getPolicyId() {
        return policyId;
    }

    public int getPolicyVersion() {
        return policyVersion;
    }

    public String getSourceDocumentCode() {
        return sourceDocumentCode;
    }

    public String getMessageFa() {
        return messageFa;
    }
}
