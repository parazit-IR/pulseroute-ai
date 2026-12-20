package com.pulseroute.application.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.domain.exception.ConflictOperationException;
import com.pulseroute.domain.exception.DomainInvariantException;
import com.pulseroute.domain.exception.EntityNotFoundException;
import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.exception.PolicyConflictException;
import com.pulseroute.infrastructure.persistence.entity.*;
import com.pulseroute.infrastructure.persistence.repository.*;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class OrganizationalPolicyService {

    private static final Set<String> GOVERNANCE_ROLES = Set.of("ADMIN", "LOGISTICS_MANAGER");
    private static final Set<String> PENDING_REVALIDATION_STATUSES = Set.of("DRAFT", "PENDING_APPROVAL", "APPROVED", "EXECUTING");

    private final OrganizationalPolicyRepository policyRepository;
    private final OrganizationalPolicyVersionRepository versionRepository;
    private final PolicyEpochFenceRepository epochFenceRepository;
    private final KnowledgeDocumentRepository knowledgeDocumentRepository;
    private final RecommendationRepository recommendationRepository;
    private final ApprovalRecordRepository approvalRecordRepository;
    private final AuditLogRepository auditLogRepository;
    private final WarehouseIdentityResolver warehouseIdentityResolver;
    private final PolicyExtractionService policyExtractionService;
    private final PolicyConflictDetector policyConflictDetector;
    private final PolicyEnforcementService policyEnforcementService;
    private final PolicyInvalidationHelper policyInvalidationHelper;
    private final PolicyCacheService policyCacheService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public OrganizationalPolicyService(
            OrganizationalPolicyRepository policyRepository,
            OrganizationalPolicyVersionRepository versionRepository,
            PolicyEpochFenceRepository epochFenceRepository,
            KnowledgeDocumentRepository knowledgeDocumentRepository,
            RecommendationRepository recommendationRepository,
            ApprovalRecordRepository approvalRecordRepository,
            AuditLogRepository auditLogRepository,
            WarehouseIdentityResolver warehouseIdentityResolver,
            PolicyExtractionService policyExtractionService,
            PolicyConflictDetector policyConflictDetector,
            PolicyEnforcementService policyEnforcementService,
            PolicyInvalidationHelper policyInvalidationHelper,
            PolicyCacheService policyCacheService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.policyRepository = policyRepository;
        this.versionRepository = versionRepository;
        this.epochFenceRepository = epochFenceRepository;
        this.knowledgeDocumentRepository = knowledgeDocumentRepository;
        this.recommendationRepository = recommendationRepository;
        this.approvalRecordRepository = approvalRecordRepository;
        this.auditLogRepository = auditLogRepository;
        this.warehouseIdentityResolver = warehouseIdentityResolver;
        this.policyExtractionService = policyExtractionService;
        this.policyConflictDetector = policyConflictDetector;
        this.policyEnforcementService = policyEnforcementService;
        this.policyInvalidationHelper = policyInvalidationHelper;
        this.policyCacheService = policyCacheService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPolicies(String status, String sourceDocumentCode, String warehouseCode) {
        String st = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        String doc = sourceDocumentCode != null ? sourceDocumentCode.trim() : "";
        String wh = warehouseCode != null ? warehouseCode.trim().toUpperCase(Locale.ROOT) : "";

        return policyRepository.findAllByOrderByPolicyCodeAsc().stream()
                .filter(p -> st.isEmpty() || p.getStatus().equalsIgnoreCase(st))
                .filter(p -> doc.isEmpty() || doc.equalsIgnoreCase(p.getSourceDocumentCode()))
                .filter(p -> wh.isEmpty() || policyEnforcementService.parseWarehouseCodes(p.getWarehouseCodesJson()).contains(wh))
                .map(this::toPolicyDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getActivePolicies() {
        return policyRepository.findByStatusOrderByPolicyCodeAsc("ACTIVE").stream()
                .map(this::toPolicyDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPolicyWithHistory(String policyCode) {
        OrganizationalPolicy policy = policyRepository.findByPolicyCode(policyCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("OrganizationalPolicy", policyCode));
        Map<String, Object> dto = toPolicyDto(policy);
        List<Map<String, Object>> versions = versionRepository
                .findByPolicyCodeOrderByPolicyVersionDescCreatedAtDesc(policy.getPolicyCode()).stream()
                .map(this::toVersionDto)
                .toList();
        dto.put("versions", versions);
        return dto;
    }

    @Transactional
    public Map<String, Object> createDraftPolicy(Map<String, Object> req) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        String originalRule = str(req, "originalRule", "");
        String titleEn = str(req, "titleEn", "");
        String titleFa = str(req, "titleFa", titleEn);
        if (originalRule.isBlank()) {
            throw new DomainInvariantException("Policy requires originalRule");
        }
        if (titleEn.isBlank()) {
            titleEn = "Organizational Policy Rule";
        }

        List<String> resolvedWarehouses = resolveWarehousesFromRequest(req, originalRule);
        if (resolvedWarehouses.isEmpty()) {
            throw new DomainInvariantException("Could not resolve any valid warehouse codes for policy");
        }

        String policyCode = str(req, "policyCode", "");
        if (policyCode.isBlank()) {
            policyCode = generateNextPolicyCode();
        }
        if (policyRepository.findByPolicyCode(policyCode).isPresent()) {
            throw new ConflictOperationException("POLICY_ALREADY_EXISTS", "Policy code already exists: " + policyCode);
        }

        Instant now = Instant.now();
        OrganizationalPolicy policy = new OrganizationalPolicy();
        policy.setPolicyCode(policyCode);
        policy.setSourceDocumentCode(blankToNull(str(req, "sourceDocumentCode", "")));
        policy.setSourceDocumentVersion(blankToNull(str(req, "sourceDocumentVersion", "1.0")));
        policy.setOriginalRule(originalRule);
        policy.setTitleEn(titleEn);
        policy.setTitleFa(titleFa);
        policy.setPolicyType(str(req, "policyType", "WAREHOUSE_OUTBOUND_BLOCK").toUpperCase(Locale.ROOT));
        policy.setWarehouseCodesJson(toJson(resolvedWarehouses));
        policy.setAction(str(req, "action", "DENY").toUpperCase(Locale.ROOT));
        policy.setPriority(str(req, "priority", "MANDATORY").toUpperCase(Locale.ROOT));
        policy.setScope(str(req, "scope", "ALL_OUTBOUND_GOODS").toUpperCase(Locale.ROOT));
        policy.setStatus("DRAFT");
        policy.setPolicyVersion(1);
        policy.setEffectiveFrom(parseInstant(req.get("effectiveFrom"), now));
        policy.setEffectiveUntil(parseInstant(req.get("effectiveUntil"), null));
        policy.setCreatedBy(actor.username());
        policy.setCreatedAt(now);
        policy.setUpdatedAt(now);

        OrganizationalPolicy saved = policyRepository.saveAndFlush(policy);
        recordVersionSnapshot(saved, "CREATED_DRAFT", actor.username(), str(req, "comment", "Draft policy created"), now);
        auditService.record("POLICY", "POLICY_DRAFT_CREATED", "POLICY", saved.getPolicyCode(), Map.of(
                "policyCode", saved.getPolicyCode(),
                "policyVersion", saved.getPolicyVersion(),
                "warehouseCodes", resolvedWarehouses,
                "action", saved.getAction(),
                "status", saved.getStatus()
        ));
        return toPolicyDto(saved);
    }

    @Transactional
    public List<Map<String, Object>> extractFromDocument(String docCode) {
        if (docCode == null || docCode.isBlank()) {
            throw new DomainInvariantException("docCode is required for policy extraction");
        }
        KnowledgeDocument doc = knowledgeDocumentRepository.findByDocCode(docCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("KnowledgeDocument", docCode));
        AuthenticatedActor actor = SecurityConfig.currentActor();

        List<PolicyExtractionService.ExtractedPolicyCandidate> candidates =
                policyExtractionService.extractCandidates(doc.getRawContent());
        List<Map<String, Object>> results = new ArrayList<>();
        Instant now = Instant.now();

        for (PolicyExtractionService.ExtractedPolicyCandidate candidate : candidates) {
            Optional<OrganizationalPolicy> existing = policyRepository
                    .findFirstBySourceDocumentCodeAndOriginalRule(doc.getDocCode(), candidate.originalRule());
            if (existing.isPresent()) {
                results.add(toPolicyDto(existing.get()));
                continue;
            }

            OrganizationalPolicy policy = new OrganizationalPolicy();
            policy.setPolicyCode(generateNextPolicyCode());
            policy.setSourceDocumentCode(doc.getDocCode());
            policy.setSourceDocumentVersion(doc.getDocVersion());
            policy.setOriginalRule(candidate.originalRule());
            policy.setTitleEn(candidate.titleEn());
            policy.setTitleFa(candidate.titleFa());
            policy.setPolicyType(candidate.policyType());
            policy.setWarehouseCodesJson(toJson(candidate.warehouseCodes()));
            policy.setAction(candidate.action());
            policy.setPriority(candidate.priority());
            policy.setScope(candidate.scope());
            policy.setStatus("DRAFT");
            policy.setPolicyVersion(1);
            policy.setEffectiveFrom(now);
            policy.setEffectiveUntil(null);
            policy.setCreatedBy(actor.username());
            policy.setCreatedAt(now);
            policy.setUpdatedAt(now);

            OrganizationalPolicy saved = policyRepository.saveAndFlush(policy);
            recordVersionSnapshot(saved, "EXTRACTED_FROM_DOCUMENT", actor.username(),
                    "Extracted draft candidate from knowledge document " + doc.getDocCode(), now);
            auditService.record("POLICY", "POLICY_EXTRACTED_DRAFT", "POLICY", saved.getPolicyCode(), Map.of(
                    "sourceDocumentCode", doc.getDocCode(),
                    "sourceDocumentVersion", doc.getDocVersion(),
                    "warehouseCodes", candidate.warehouseCodes(),
                    "action", candidate.action(),
                    "status", "DRAFT"
            ));
            results.add(toPolicyDto(saved));
        }
        return results;
    }

    @Transactional
    public Map<String, Object> updatePolicyVersion(String policyCode, Map<String, Object> req) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        OrganizationalPolicy policy = policyRepository.findByPolicyCode(policyCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("OrganizationalPolicy", policyCode));

        Instant now = Instant.now();
        String newRule = str(req, "originalRule", policy.getOriginalRule());
        policy.setOriginalRule(newRule);
        if (req.containsKey("titleEn")) {
            policy.setTitleEn(str(req, "titleEn", policy.getTitleEn()));
        }
        if (req.containsKey("titleFa")) {
            policy.setTitleFa(str(req, "titleFa", policy.getTitleFa()));
        }
        if (req.containsKey("policyType")) {
            policy.setPolicyType(str(req, "policyType", policy.getPolicyType()).toUpperCase(Locale.ROOT));
        }
        if (req.containsKey("action")) {
            policy.setAction(str(req, "action", policy.getAction()).toUpperCase(Locale.ROOT));
        }
        if (req.containsKey("priority")) {
            policy.setPriority(str(req, "priority", policy.getPriority()).toUpperCase(Locale.ROOT));
        }
        if (req.containsKey("scope")) {
            policy.setScope(str(req, "scope", policy.getScope()).toUpperCase(Locale.ROOT));
        }
        if (req.containsKey("warehouseCodes") || req.containsKey("warehouseReferences")) {
            List<String> resolved = resolveWarehousesFromRequest(req, newRule);
            if (resolved.isEmpty()) {
                throw new DomainInvariantException("Could not resolve any valid warehouse codes for policy update");
            }
            policy.setWarehouseCodesJson(toJson(resolved));
        }
        if (req.containsKey("effectiveFrom")) {
            policy.setEffectiveFrom(parseInstant(req.get("effectiveFrom"), policy.getEffectiveFrom()));
        }
        if (req.containsKey("effectiveUntil")) {
            policy.setEffectiveUntil(parseInstant(req.get("effectiveUntil"), null));
        }
        policy.setPolicyVersion(policy.getPolicyVersion() + 1);
        policy.setStatus("DRAFT");
        policy.setApprovedBy(null);
        policy.setApprovedAt(null);
        policy.setUpdatedAt(now);

        OrganizationalPolicy saved = policyRepository.saveAndFlush(policy);
        recordVersionSnapshot(saved, "VERSION_UPDATED", actor.username(),
                str(req, "comment", "Updated policy to v" + saved.getPolicyVersion() + " (DRAFT)"), now);
        auditService.record("POLICY", "POLICY_VERSION_UPDATED", "POLICY", saved.getPolicyCode(), Map.of(
                "policyVersion", saved.getPolicyVersion(),
                "status", saved.getStatus()
        ));
        return toPolicyDto(saved);
    }

    @Transactional
    public Map<String, Object> approvePolicy(String policyCode, String comment) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        assertGovernanceRole(actor, "APPROVE_POLICY", policyCode);

        OrganizationalPolicy policy = policyRepository.findByPolicyCode(policyCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("OrganizationalPolicy", policyCode));
        if (!"DRAFT".equalsIgnoreCase(policy.getStatus())) {
            throw new ConflictOperationException("INVALID_POLICY_STATE",
                    "Only DRAFT policies can be approved; current status=" + policy.getStatus());
        }

        Instant now = Instant.now();
        policy.setStatus("APPROVED");
        policy.setApprovedBy(actor.username());
        policy.setApprovedAt(now);
        policy.setUpdatedAt(now);
        OrganizationalPolicy saved = policyRepository.saveAndFlush(policy);

        recordVersionSnapshot(saved, "APPROVED", actor.username(),
                comment != null && !comment.isBlank() ? comment : "Policy approved", now);
        auditService.record("POLICY", "POLICY_APPROVED", "POLICY", saved.getPolicyCode(), Map.of(
                "policyVersion", saved.getPolicyVersion(),
                "approvedBy", actor.username(),
                "comment", comment != null ? comment : ""
        ));
        return toPolicyDto(saved);
    }

    @Transactional
    public Map<String, Object> activatePolicy(String policyCode, String comment) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        assertGovernanceRole(actor, "ACTIVATE_POLICY", policyCode);
        return activatePolicyInternal(policyCode, actor.username(), actor.role(), comment);
    }

    @Transactional
    public Map<String, Object> activateSeededPolicyAsSystem(String policyCode, String actorUsername, String comment) {
        OrganizationalPolicy policy = policyRepository.findByPolicyCode(policyCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("OrganizationalPolicy", policyCode));
        Instant now = Instant.now();
        if ("DRAFT".equalsIgnoreCase(policy.getStatus())) {
            policy.setStatus("APPROVED");
            policy.setApprovedBy(actorUsername);
            policy.setApprovedAt(now);
            policy.setUpdatedAt(now);
            policy = policyRepository.saveAndFlush(policy);
            recordVersionSnapshot(policy, "APPROVED", actorUsername,
                    "Controlled demo seed approval for " + policy.getSourceDocumentCode(), now);
            auditService.recordAs(
                    new AuthenticatedActor(actorUsername, "ADMIN", "System Seed", "بذر اولیه سیستم", null),
                    "POLICY", "POLICY_APPROVED", "POLICY", policy.getPolicyCode(),
                    Map.of("policyVersion", policy.getPolicyVersion(), "seeded", true)
            );
        }
        return activatePolicyInternal(policyCode, actorUsername, "ADMIN", comment);
    }

    private Map<String, Object> activatePolicyInternal(String policyCode, String actorUsername, String actorRole, String comment) {
        PolicyEpochFence fence = policyEnforcementService.acquireEpochFenceLock();

        OrganizationalPolicy policy = policyRepository.findByPolicyCode(policyCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("OrganizationalPolicy", policyCode));
        if (!"APPROVED".equalsIgnoreCase(policy.getStatus())) {
            throw new ConflictOperationException("INVALID_POLICY_STATE",
                    "Only APPROVED policies can be activated (DRAFT cannot skip approval); current status=" + policy.getStatus());
        }

        ActivePolicySnapshot candidateSnap = policyEnforcementService.toSnapshot(policy);
        List<ActivePolicySnapshot> currentlyActive = policyEnforcementService.loadAllActiveSnapshotsFromDb();
        List<Map<String, Object>> conflicts = policyConflictDetector.detectConflicts(candidateSnap, currentlyActive);
        if (!conflicts.isEmpty()) {
            auditService.recordIsolated("POLICY", "POLICY_ACTIVATION_CONFLICT", "POLICY", policy.getPolicyCode(), Map.of(
                    "policyCode", policy.getPolicyCode(),
                    "conflicts", conflicts
            ));
            throw new PolicyConflictException(
                    "Cannot activate policy " + policy.getPolicyCode() + " due to conflict with active policy/policies",
                    conflicts
            );
        }

        Instant now = Instant.now();
        policy.setStatus("ACTIVE");
        policy.setActivatedBy(actorUsername);
        policy.setActivatedAt(now);
        policy.setUpdatedAt(now);
        OrganizationalPolicy saved = policyRepository.saveAndFlush(policy);

        long newEpoch = fence.getPolicyEpoch() + 1L;
        fence.setPolicyEpoch(newEpoch);
        fence.setUpdatedAt(now);
        epochFenceRepository.saveAndFlush(fence);

        policyCacheService.evict();

        recordVersionSnapshot(saved, "ACTIVATED", actorUsername,
                comment != null && !comment.isBlank() ? comment : "Policy activated (epoch " + newEpoch + ")", now);
        auditService.recordAs(
                new AuthenticatedActor(actorUsername, actorRole, actorUsername, actorUsername, null),
                "POLICY", "POLICY_ACTIVATED", "POLICY", saved.getPolicyCode(), Map.of(
                        "policyVersion", saved.getPolicyVersion(),
                        "policyEpoch", newEpoch,
                        "warehouseCodes", policyEnforcementService.parseWarehouseCodes(saved.getWarehouseCodesJson()),
                        "comment", comment != null ? comment : ""
                )
        );

        int invalidatedCount = revalidatePendingRecommendationsAndReleaseReservations(newEpoch, saved.getPolicyCode(), actorUsername, actorRole);

        Map<String, Object> dto = toPolicyDto(saved);
        dto.put("policyEpoch", newEpoch);
        dto.put("invalidatedRecommendationsCount", invalidatedCount);
        return dto;
    }

    @Transactional
    public Map<String, Object> deactivatePolicy(String policyCode, String reason) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        assertGovernanceRole(actor, "DEACTIVATE_POLICY", policyCode);

        PolicyEpochFence fence = policyEnforcementService.acquireEpochFenceLock();

        OrganizationalPolicy policy = policyRepository.findByPolicyCode(policyCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("OrganizationalPolicy", policyCode));
        if (!"ACTIVE".equalsIgnoreCase(policy.getStatus())) {
            throw new ConflictOperationException("INVALID_POLICY_STATE",
                    "Only ACTIVE policies can be deactivated; current status=" + policy.getStatus());
        }

        Instant now = Instant.now();
        String finalReason = reason != null && !reason.isBlank() ? reason.trim() : "Deactivated by administrator";
        policy.setStatus("INACTIVE");
        policy.setDeactivatedBy(actor.username());
        policy.setDeactivatedAt(now);
        policy.setDeactivationReason(finalReason);
        policy.setUpdatedAt(now);
        OrganizationalPolicy saved = policyRepository.saveAndFlush(policy);

        long newEpoch = fence.getPolicyEpoch() + 1L;
        fence.setPolicyEpoch(newEpoch);
        fence.setUpdatedAt(now);
        epochFenceRepository.saveAndFlush(fence);

        policyCacheService.evict();

        recordVersionSnapshot(saved, "DEACTIVATED", actor.username(), finalReason, now);
        auditService.record("POLICY", "POLICY_DEACTIVATED", "POLICY", saved.getPolicyCode(), Map.of(
                "policyVersion", saved.getPolicyVersion(),
                "policyEpoch", newEpoch,
                "reason", finalReason
        ));

        revalidatePendingRecommendationsAndReleaseReservations(newEpoch, saved.getPolicyCode(), actor.username(), actor.role());

        Map<String, Object> dto = toPolicyDto(saved);
        dto.put("policyEpoch", newEpoch);
        return dto;
    }

    @Transactional
    public int revalidatePendingRecommendationsAndReleaseReservations(long newEpoch, String triggerPolicyCode) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        return revalidatePendingRecommendationsAndReleaseReservations(newEpoch, triggerPolicyCode, actor.username(), actor.role());
    }

    private int revalidatePendingRecommendationsAndReleaseReservations(
            long newEpoch,
            String triggerPolicyCode,
            String actorUsername,
            String actorRole
    ) {
        Instant now = Instant.now();
        List<ActivePolicySnapshot> activeMandatory = policyEnforcementService.loadActiveMandatoryFromDb(now);
        Map<String, ActivePolicySnapshot> blockedMap = policyEnforcementService.buildBlockedWarehouseMap(activeMandatory, "INTER_WAREHOUSE_TRANSFER");

        int invalidatedCount = 0;
        for (Recommendation rec : recommendationRepository.findAll()) {
            if (!PENDING_REVALIDATION_STATUSES.contains(rec.getStatus())) {
                continue;
            }
            List<Map<String, Object>> allocations = parseJsonList(rec.getAllocationsJson());
            List<String> blockedSources = new ArrayList<>();
            ActivePolicySnapshot primaryPolicy = null;

            for (Map<String, Object> alloc : allocations) {
                String src = alloc.get("sourceWarehouseCode") != null
                        ? String.valueOf(alloc.get("sourceWarehouseCode")).trim().toUpperCase(Locale.ROOT)
                        : "";
                ActivePolicySnapshot hit = blockedMap.get(src);
                if (hit != null) {
                    if (!blockedSources.contains(src)) {
                        blockedSources.add(src);
                    }
                    if (primaryPolicy == null) {
                        primaryPolicy = hit;
                    }
                }
            }

            if (!blockedSources.isEmpty() && primaryPolicy != null) {
                String joined = String.join(", ", blockedSources);
                String reasonEn = "Invalidated by mandatory outbound block policy " + primaryPolicy.policyCode()
                        + " (v" + primaryPolicy.policyVersion() + ") covering warehouse(s): " + joined + ".";
                String reasonFa = "به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا (" + primaryPolicy.policyCode()
                        + " نسخه " + primaryPolicy.policyVersion() + ") برای انبار(های) " + joined + " نامعتبر شد.";
                String combinedReason = reasonEn + " | " + reasonFa;

                int releasedCartons = policyInvalidationHelper.releaseReservationsInternal(rec.getId(), now);

                rec.setPolicyInvalidated(true);
                rec.setPolicyInvalidationReason(combinedReason);
                rec.setAppliedPoliciesJson(toJson(policyEnforcementService.buildPolicySummaryList(List.of(primaryPolicy))));
                rec.setUpdatedAt(now);
                Recommendation savedRec = recommendationRepository.saveAndFlush(rec);

                approvalRecordRepository.save(new ApprovalRecord(
                        savedRec.getId(),
                        "POLICY_INVALIDATED",
                        actorUsername,
                        actorRole,
                        combinedReason,
                        savedRec.getVersion(),
                        now
                ));
                auditService.recordAs(
                        new AuthenticatedActor(actorUsername, actorRole, actorUsername, actorUsername, null),
                        "POLICY",
                        "RECOMMENDATION_INVALIDATED_BY_POLICY",
                        "RECOMMENDATION",
                        savedRec.getRecommendationCode(),
                        Map.of(
                                "triggerPolicyCode", triggerPolicyCode != null ? triggerPolicyCode : "",
                                "policyCode", primaryPolicy.policyCode(),
                                "policyEpoch", newEpoch,
                                "blockedSources", blockedSources,
                                "releasedCartons", releasedCartons
                        )
                );
                invalidatedCount++;
            } else if (rec.isPolicyInvalidated()) {
                rec.setPolicyInvalidated(false);
                rec.setPolicyInvalidationReason(null);
                rec.setUpdatedAt(now);
                recommendationRepository.saveAndFlush(rec);
                auditService.recordAs(
                        new AuthenticatedActor(actorUsername, actorRole, actorUsername, actorUsername, null),
                        "POLICY",
                        "RECOMMENDATION_REVALIDATED_CLEAR",
                        "RECOMMENDATION",
                        rec.getRecommendationCode(),
                        Map.of("triggerPolicyCode", triggerPolicyCode != null ? triggerPolicyCode : "", "policyEpoch", newEpoch)
                );
            }
        }
        return invalidatedCount;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPolicyAudit() {
        return auditLogRepository
                .findByEventCategoryOrderByCreatedAtDesc("POLICY", org.springframework.data.domain.PageRequest.of(0, 200))
                .getContent().stream()
                .map(auditService::toDto)
                .toList();
    }

    public Map<String, Object> toPolicyDto(OrganizationalPolicy p) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", p.getId());
        dto.put("policyCode", p.getPolicyCode());
        dto.put("sourceDocumentCode", p.getSourceDocumentCode());
        dto.put("sourceDocumentVersion", p.getSourceDocumentVersion());
        dto.put("originalRule", p.getOriginalRule());
        dto.put("titleEn", p.getTitleEn());
        dto.put("titleFa", p.getTitleFa());
        dto.put("policyType", p.getPolicyType());
        dto.put("warehouseCodes", policyEnforcementService.parseWarehouseCodes(p.getWarehouseCodesJson()));
        dto.put("action", p.getAction());
        dto.put("priority", p.getPriority());
        dto.put("scope", p.getScope());
        dto.put("status", p.getStatus());
        dto.put("policyVersion", p.getPolicyVersion());
        dto.put("effectiveFrom", p.getEffectiveFrom() != null ? p.getEffectiveFrom().toString() : null);
        dto.put("effectiveUntil", p.getEffectiveUntil() != null ? p.getEffectiveUntil().toString() : null);
        dto.put("createdBy", p.getCreatedBy());
        dto.put("approvedBy", p.getApprovedBy());
        dto.put("approvedAt", p.getApprovedAt() != null ? p.getApprovedAt().toString() : null);
        dto.put("activatedBy", p.getActivatedBy());
        dto.put("activatedAt", p.getActivatedAt() != null ? p.getActivatedAt().toString() : null);
        dto.put("deactivatedBy", p.getDeactivatedBy());
        dto.put("deactivatedAt", p.getDeactivatedAt() != null ? p.getDeactivatedAt().toString() : null);
        dto.put("deactivationReason", p.getDeactivationReason());
        dto.put("createdAt", p.getCreatedAt() != null ? p.getCreatedAt().toString() : null);
        dto.put("updatedAt", p.getUpdatedAt() != null ? p.getUpdatedAt().toString() : null);
        dto.put("version", p.getVersion());
        return dto;
    }

    private Map<String, Object> toVersionDto(OrganizationalPolicyVersion v) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", v.getId());
        dto.put("policyCode", v.getPolicyCode());
        dto.put("policyVersion", v.getPolicyVersion());
        dto.put("status", v.getStatus());
        dto.put("changeAction", v.getChangeAction());
        dto.put("changedBy", v.getChangedBy());
        dto.put("comment", v.getComment());
        dto.put("snapshotJson", v.getSnapshotJson());
        dto.put("createdAt", v.getCreatedAt().toString());
        return dto;
    }

    private void assertGovernanceRole(AuthenticatedActor actor, String attemptedAction, String policyCode) {
        String role = actor.role() != null ? actor.role().trim().toUpperCase(Locale.ROOT) : "";
        if (!GOVERNANCE_ROLES.contains(role)) {
            auditService.recordIsolated("SECURITY", "POLICY_ACTION_FORBIDDEN", "POLICY", policyCode, Map.of(
                    "attemptedAction", attemptedAction,
                    "attemptedBy", actor.username(),
                    "role", role
            ));
            throw new ForbiddenOperationException("FORBIDDEN_POLICY_ACTION",
                    "Role " + role + " is not authorized to perform " + attemptedAction + " on policy " + policyCode);
        }
    }

    private void recordVersionSnapshot(OrganizationalPolicy policy, String action, String changedBy, String comment, Instant now) {
        versionRepository.save(new OrganizationalPolicyVersion(
                policy.getPolicyCode(),
                policy.getPolicyVersion(),
                policy.getStatus(),
                toJson(toPolicyDto(policy)),
                action,
                changedBy,
                comment,
                now
        ));
    }

    private String generateNextPolicyCode() {
        int max = 0;
        for (OrganizationalPolicy p : policyRepository.findAll()) {
            String code = p.getPolicyCode();
            if (code != null && code.startsWith("POLICY-")) {
                try {
                    int n = Integer.parseInt(code.substring("POLICY-".length()));
                    if (n > max) {
                        max = n;
                    }
                } catch (NumberFormatException ignored) {}
            }
        }
        return String.format("POLICY-%03d", max + 1);
    }

    private List<String> resolveWarehousesFromRequest(Map<String, Object> req, String fallbackRuleText) {
        List<String> refs = new ArrayList<>();
        Object rawList = req.containsKey("warehouseCodes") ? req.get("warehouseCodes") : req.get("warehouseReferences");
        if (rawList instanceof List<?> list) {
            for (Object o : list) {
                if (o != null && !o.toString().isBlank()) {
                    refs.add(o.toString().trim());
                }
            }
        } else if (rawList instanceof String s && !s.isBlank()) {
            for (String part : s.split(",")) {
                if (!part.isBlank()) {
                    refs.add(part.trim());
                }
            }
        }
        if (!refs.isEmpty()) {
            return warehouseIdentityResolver.resolveAllReferences(refs);
        }
        return warehouseIdentityResolver.extractMentionedWarehouseCodes(fallbackRuleText);
    }

    private List<Map<String, Object>> parseJsonList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private static String str(Map<String, Object> map, String key, String def) {
        Object v = map != null ? map.get(key) : null;
        return v != null ? v.toString().trim() : def;
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }

    private static Instant parseInstant(Object val, Instant def) {
        if (val == null) {
            return def;
        }
        String s = val.toString().trim();
        if (s.isEmpty()) {
            return def;
        }
        try {
            return Instant.parse(s);
        } catch (Exception ex) {
            return def;
        }
    }
}
