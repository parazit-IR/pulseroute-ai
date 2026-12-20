package com.pulseroute.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.domain.exception.PolicyRepositoryUnavailableException;
import com.pulseroute.domain.exception.PolicyViolationException;
import com.pulseroute.infrastructure.persistence.entity.OrganizationalPolicy;
import com.pulseroute.infrastructure.persistence.entity.PolicyEpochFence;
import com.pulseroute.infrastructure.persistence.entity.Warehouse;
import com.pulseroute.infrastructure.persistence.repository.OrganizationalPolicyRepository;
import com.pulseroute.infrastructure.persistence.repository.PolicyEpochFenceRepository;
import com.pulseroute.infrastructure.persistence.repository.WarehouseRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class PolicyEnforcementService {

    public static final int EPOCH_FENCE_ID = 1;

    public record PolicySnapshotBundle(long epoch, List<ActivePolicySnapshot> activeMandatoryPolicies) {}

    private final OrganizationalPolicyRepository policyRepository;
    private final PolicyEpochFenceRepository epochFenceRepository;
    private final WarehouseRepository warehouseRepository;
    private final PolicyCacheService policyCacheService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    private volatile boolean forceRepositoryUnavailableForTesting = false;

    public PolicyEnforcementService(
            OrganizationalPolicyRepository policyRepository,
            PolicyEpochFenceRepository epochFenceRepository,
            WarehouseRepository warehouseRepository,
            PolicyCacheService policyCacheService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.policyRepository = policyRepository;
        this.epochFenceRepository = epochFenceRepository;
        this.warehouseRepository = warehouseRepository;
        this.policyCacheService = policyCacheService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public boolean isForceRepositoryUnavailableForTesting() {
        return forceRepositoryUnavailableForTesting;
    }

    public void setForceRepositoryUnavailableForTesting(boolean forceRepositoryUnavailableForTesting) {
        this.forceRepositoryUnavailableForTesting = forceRepositoryUnavailableForTesting;
    }

    private void checkForcedAvailability() {
        if (forceRepositoryUnavailableForTesting) {
            throw new PolicyRepositoryUnavailableException(
                    "Authoritative policy repository is temporarily unavailable (fail-closed enforcement active)"
            );
        }
    }

    @Transactional
    public PolicyEpochFence ensureEpochFenceInitialized() {
        checkForcedAvailability();
        try {
            return epochFenceRepository.findById(EPOCH_FENCE_ID)
                    .orElseGet(() -> epochFenceRepository.saveAndFlush(
                            new PolicyEpochFence(EPOCH_FENCE_ID, 1L, Instant.now())
                    ));
        } catch (DataAccessException ex) {
            throw new PolicyRepositoryUnavailableException("Failed to initialize policy epoch fence", ex);
        }
    }

    @Transactional
    public PolicyEpochFence acquireEpochFenceLock() {
        checkForcedAvailability();
        try {
            Optional<PolicyEpochFence> locked = epochFenceRepository.findByIdForUpdate(EPOCH_FENCE_ID);
            if (locked.isPresent()) {
                return locked.get();
            }
            PolicyEpochFence created = epochFenceRepository.saveAndFlush(
                    new PolicyEpochFence(EPOCH_FENCE_ID, 1L, Instant.now())
            );
            return epochFenceRepository.findByIdForUpdate(EPOCH_FENCE_ID).orElse(created);
        } catch (DataAccessException ex) {
            throw new PolicyRepositoryUnavailableException("Policy epoch fence lock unavailable (fail-closed)", ex);
        }
    }

    @Transactional(readOnly = true)
    public long getCurrentEpoch() {
        checkForcedAvailability();
        try {
            return epochFenceRepository.findById(EPOCH_FENCE_ID)
                    .map(PolicyEpochFence::getPolicyEpoch)
                    .orElse(1L);
        } catch (DataAccessException ex) {
            throw new PolicyRepositoryUnavailableException("Unable to read authoritative policy epoch", ex);
        }
    }

    @Transactional(readOnly = true)
    public PolicySnapshotBundle getActiveMandatoryPolicySnapshot() {
        return getActiveMandatoryPolicySnapshot(false);
    }

    @Transactional(readOnly = true)
    public PolicySnapshotBundle getActiveMandatoryPolicySnapshot(boolean authoritativeDbRead) {
        checkForcedAvailability();
        try {
            long currentEpoch = epochFenceRepository.findById(EPOCH_FENCE_ID)
                    .map(PolicyEpochFence::getPolicyEpoch)
                    .orElse(1L);
            Instant now = Instant.now();

            if (!authoritativeDbRead) {
                Optional<List<ActivePolicySnapshot>> cached = policyCacheService.getIfEpochMatches(currentEpoch);
                if (cached.isPresent()) {
                    List<ActivePolicySnapshot> effective = cached.get().stream()
                            .filter(p -> p.isMandatoryOutboundBlock() && p.isEffectiveAt(now))
                            .toList();
                    return new PolicySnapshotBundle(currentEpoch, effective);
                }
            }

            List<ActivePolicySnapshot> fromDb = loadActiveMandatoryFromDb(now);
            policyCacheService.put(currentEpoch, fromDb);
            return new PolicySnapshotBundle(currentEpoch, fromDb);
        } catch (PolicyRepositoryUnavailableException ex) {
            throw ex;
        } catch (DataAccessException ex) {
            throw new PolicyRepositoryUnavailableException("Unable to load active organizational policies (fail-closed)", ex);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, ActivePolicySnapshot> getBlockedWarehouseMap(boolean authoritativeDbRead) {
        return getBlockedWarehouseMap(authoritativeDbRead, "ALL_OUTBOUND_GOODS");
    }

    @Transactional(readOnly = true)
    public Map<String, ActivePolicySnapshot> getBlockedWarehouseMap(boolean authoritativeDbRead, String operationScope) {
        PolicySnapshotBundle bundle = getActiveMandatoryPolicySnapshot(authoritativeDbRead);
        return buildBlockedWarehouseMap(bundle.activeMandatoryPolicies(), operationScope);
    }

    public Map<String, ActivePolicySnapshot> buildBlockedWarehouseMap(
            List<ActivePolicySnapshot> policies,
            String operationScope
    ) {
        Instant now = Instant.now();
        Map<String, ActivePolicySnapshot> blocked = new TreeMap<>();
        if (policies == null) {
            return blocked;
        }
        for (ActivePolicySnapshot policy : policies) {
            if (!policy.isMandatoryOutboundBlock() || !policy.isEffectiveAt(now)) {
                continue;
            }
            if (!policy.appliesToScope(operationScope)) {
                continue;
            }
            for (String code : policy.warehouseCodes()) {
                if (code != null && !code.isBlank()) {
                    blocked.putIfAbsent(code.trim().toUpperCase(Locale.ROOT), policy);
                }
            }
        }
        return blocked;
    }

    @Transactional
    public void assertOutboundAllowed(String warehouseCode, String operationScope, boolean acquireFenceLock) {
        if (warehouseCode == null || warehouseCode.isBlank()) {
            return;
        }
        checkForcedAvailability();
        boolean useAuthoritativeDb = acquireFenceLock;
        if (acquireFenceLock) {
            acquireEpochFenceLock();
        }
        Map<String, ActivePolicySnapshot> blocked = getBlockedWarehouseMap(useAuthoritativeDb, operationScope);
        String normalizedCode = warehouseCode.trim().toUpperCase(Locale.ROOT);
        ActivePolicySnapshot violating = blocked.get(normalizedCode);
        if (violating != null) {
            String messageEn = "Outbound dispatch from warehouse " + normalizedCode
                    + " is blocked by mandatory organizational policy " + violating.policyCode()
                    + " (v" + violating.policyVersion()
                    + (violating.sourceDocumentCode() != null ? ", source: " + violating.sourceDocumentCode() : "")
                    + ").";
            String messageFa = "خروج کالا از انبار " + normalizedCode
                    + " به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا (" + violating.policyCode()
                    + " نسخه " + violating.policyVersion()
                    + (violating.sourceDocumentCode() != null ? "، سند مرجع: " + violating.sourceDocumentCode() : "")
                    + ") مسدود است.";

            auditService.recordIsolated("POLICY", "WAREHOUSE_OUTBOUND_BLOCKED", "WAREHOUSE", normalizedCode, Map.of(
                    "warehouseCode", normalizedCode,
                    "operationScope", operationScope != null ? operationScope : "ALL_OUTBOUND_GOODS",
                    "policyCode", violating.policyCode(),
                    "policyVersion", violating.policyVersion(),
                    "sourceDocumentCode", violating.sourceDocumentCode() != null ? violating.sourceDocumentCode() : ""
            ));

            throw new PolicyViolationException(
                    normalizedCode,
                    violating.policyCode(),
                    violating.policyVersion(),
                    violating.sourceDocumentCode(),
                    messageEn,
                    messageFa
            );
        }
    }

    public List<ActivePolicySnapshot> loadActiveMandatoryFromDb(Instant now) {
        List<OrganizationalPolicy> active = policyRepository.findByStatusOrderByPolicyCodeAsc("ACTIVE");
        List<ActivePolicySnapshot> result = new ArrayList<>();
        for (OrganizationalPolicy p : active) {
            ActivePolicySnapshot snap = toSnapshot(p);
            if (snap.isMandatoryOutboundBlock() && snap.isEffectiveAt(now)) {
                result.add(snap);
            }
        }
        return result;
    }

    public List<ActivePolicySnapshot> loadAllActiveSnapshotsFromDb() {
        return policyRepository.findByStatusOrderByPolicyCodeAsc("ACTIVE").stream()
                .map(this::toSnapshot)
                .toList();
    }

    public ActivePolicySnapshot toSnapshot(OrganizationalPolicy p) {
        return new ActivePolicySnapshot(
                p.getPolicyCode(),
                p.getPolicyVersion(),
                p.getSourceDocumentCode(),
                p.getSourceDocumentVersion(),
                p.getTitleEn(),
                p.getTitleFa(),
                p.getOriginalRule(),
                p.getPolicyType(),
                parseWarehouseCodes(p.getWarehouseCodesJson()),
                p.getAction(),
                p.getPriority(),
                p.getScope(),
                p.getStatus(),
                p.getEffectiveFrom(),
                p.getEffectiveUntil()
        );
    }

    public List<Map<String, Object>> buildPolicySummaryList(List<ActivePolicySnapshot> policies) {
        if (policies == null || policies.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (ActivePolicySnapshot p : policies) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("policyCode", p.policyCode());
            m.put("policyVersion", p.policyVersion());
            m.put("sourceDocumentCode", p.sourceDocumentCode());
            m.put("sourceDocumentVersion", p.sourceDocumentVersion());
            m.put("titleEn", p.titleEn());
            m.put("titleFa", p.titleFa());
            m.put("policyType", p.policyType());
            m.put("warehouseCodes", p.warehouseCodes());
            m.put("action", p.action());
            m.put("priority", p.priority());
            m.put("scope", p.scope());
            m.put("status", p.status());
            m.put("effectiveFrom", p.effectiveFrom() != null ? p.effectiveFrom().toString() : null);
            m.put("effectiveUntil", p.effectiveUntil() != null ? p.effectiveUntil().toString() : null);
            out.add(m);
        }
        return out;
    }

    public List<Map<String, Object>> buildBlockedDetailsList(Map<String, ActivePolicySnapshot> blockedMap) {
        if (blockedMap == null || blockedMap.isEmpty()) {
            return List.of();
        }
        Map<String, Warehouse> whByCode = new HashMap<>();
        for (Warehouse w : warehouseRepository.findAll()) {
            whByCode.put(w.getCode().toUpperCase(Locale.ROOT), w);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, ActivePolicySnapshot> e : blockedMap.entrySet()) {
            Warehouse w = whByCode.get(e.getKey());
            ActivePolicySnapshot p = e.getValue();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("warehouseCode", e.getKey());
            item.put("nameEn", w != null ? w.getNameEn() : e.getKey());
            item.put("nameFa", w != null ? w.getNameFa() : e.getKey());
            item.put("cityEn", w != null ? w.getCityEn() : e.getKey());
            item.put("cityFa", w != null ? w.getCityFa() : e.getKey());
            item.put("policyCode", p.policyCode());
            item.put("policyVersion", p.policyVersion());
            item.put("sourceDocumentCode", p.sourceDocumentCode());
            out.add(item);
        }
        return out;
    }

    public List<String> parseWarehouseCodes(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<>() {});
            return list.stream()
                    .filter(s -> s != null && !s.isBlank())
                    .map(s -> s.trim().toUpperCase(Locale.ROOT))
                    .distinct()
                    .sorted()
                    .toList();
        } catch (Exception ex) {
            return List.of();
        }
    }
}
