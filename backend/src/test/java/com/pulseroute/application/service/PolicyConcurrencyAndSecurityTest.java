package com.pulseroute.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.domain.exception.ConflictOperationException;
import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.exception.PolicyRepositoryUnavailableException;
import com.pulseroute.domain.exception.PolicyViolationException;
import com.pulseroute.infrastructure.persistence.entity.InventoryItem;
import com.pulseroute.infrastructure.persistence.entity.InventoryReservation;
import com.pulseroute.infrastructure.persistence.entity.Recommendation;
import com.pulseroute.infrastructure.persistence.repository.AuditLogRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryItemRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryMovementRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryReservationRepository;
import com.pulseroute.infrastructure.persistence.repository.RecommendationRepository;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PolicyConcurrencyAndSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private DataSeederService dataSeederService;
    @Autowired private OrganizationalPolicyService policyService;
    @Autowired private PolicyEnforcementService policyEnforcementService;
    @Autowired private PolicyCacheService policyCacheService;
    @Autowired private OptimizationService optimizationService;
    @Autowired private RecommendationApprovalService recommendationApprovalService;
    @Autowired private OperationalQueryService operationalQueryService;
    @Autowired private RecommendationRepository recommendationRepository;
    @Autowired private InventoryItemRepository inventoryItemRepository;
    @Autowired private InventoryReservationRepository inventoryReservationRepository;
    @Autowired private InventoryMovementRepository inventoryMovementRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    @BeforeEach
    void resetSeededDataset() {
        policyEnforcementService.setForceRepositoryUnavailableForTesting(false);
        SecurityContextHolder.clearContext();
        dataSeederService.resetAndReseed(42);
    }

    @AfterEach
    void cleanup() {
        policyEnforcementService.setForceRepositoryUnavailableForTesting(false);
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username, String role) {
        AuthenticatedActor actor = new AuthenticatedActor(username, role, username, username, null);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                actor, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    @DisplayName("Scenario 15: Concurrent activatePolicy vs approveAndExecute strictly serializes via epoch fence")
    void scenario15_concurrentActivatePolicyVsApproveSerializesCleanly() throws Exception {
        int iterations = 6;
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < iterations; i++) {
                if (i > 0) {
                    dataSeederService.resetAndReseed(42);
                }
                authenticateAs("admin", "ADMIN");
                policyService.approvePolicy("POLICY-001", "Pre-approve for race iteration " + i);
                long epochBefore = policyEnforcementService.getCurrentEpoch();
                SecurityContextHolder.clearContext();

                Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
                long recId = rec.getId();
                long recVersion = rec.getVersion();

                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);
                AtomicReference<Throwable> activateErr = new AtomicReference<>();
                AtomicReference<Throwable> approveErr = new AtomicReference<>();
                AtomicReference<Map<String, Object>> activateRes = new AtomicReference<>();
                AtomicReference<Map<String, Object>> approveRes = new AtomicReference<>();

                Future<?> fActivate = executor.submit(() -> {
                    authenticateAs("admin", "ADMIN");
                    ready.countDown();
                    try {
                        start.await();
                        activateRes.set(policyService.activatePolicy("POLICY-001", "Concurrent activation"));
                    } catch (Throwable t) {
                        activateErr.set(t);
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                Future<?> fApprove = executor.submit(() -> {
                    authenticateAs("manager", "LOGISTICS_MANAGER");
                    ready.countDown();
                    try {
                        start.await();
                        approveRes.set(recommendationApprovalService.approveAndExecute(
                                recId, recVersion, "Concurrent approval", null));
                    } catch (Throwable t) {
                        approveErr.set(t);
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                assertTrue(ready.await(5, TimeUnit.SECONDS), "Workers failed to reach barrier");
                start.countDown();

                fActivate.get(15, TimeUnit.SECONDS);
                fApprove.get(15, TimeUnit.SECONDS);

                // Activation must always succeed and increment epoch
                assertNull(activateErr.get(), "Iteration " + i + ": unexpected activate error: " + activateErr.get());
                long epochAfter = policyEnforcementService.getCurrentEpoch();
                assertTrue(epochAfter > epochBefore, "Iteration " + i + ": policyEpoch must advance after activation");

                Recommendation recAfter = recommendationRepository.findById(recId).orElseThrow();
                InventoryItem smnAfter = inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow();
                InventoryItem thrAfter = inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001").orElseThrow();
                InventoryItem mshAfter = inventoryItemRepository.findByWarehouseCodeAndProductSku("MSH", "PRD-001").orElseThrow();

                // No negative or leaked reserved cartons ever
                assertEquals(0, smnAfter.getReservedCartons(), "Iteration " + i + ": leaked SMN reserved cartons");
                assertEquals(0, thrAfter.getReservedCartons(), "Iteration " + i + ": leaked THR reserved cartons");
                assertTrue(mshAfter.getReservedCartons() >= 0);

                List<InventoryReservation> reservations = inventoryReservationRepository.findByRecommendationId(recId);
                assertTrue(reservations.stream().noneMatch(r -> "ACTIVE".equals(r.getStatus())),
                        "Iteration " + i + ": zero ACTIVE reservations may leak");

                if (approveErr.get() != null) {
                    // Outcome (a): Policy activation won first -> approval rejected by either PolicyViolationException
                    // or VERSION_CONFLICT (because activation already invalidated the recommendation & bumped @Version).
                    Throwable err = approveErr.get();
                    boolean expectedRejection = err instanceof PolicyViolationException
                            || (err instanceof ConflictOperationException c && "VERSION_CONFLICT".equals(c.getErrorCode()));
                    assertTrue(expectedRejection,
                            "Iteration " + i + ": expected PolicyViolationException or VERSION_CONFLICT, got " + err);
                    assertEquals("PENDING_APPROVAL", recAfter.getStatus());
                    assertTrue(recAfter.isPolicyInvalidated());
                    assertEquals(3500, smnAfter.getOnHandCartons());
                    assertEquals(6000, thrAfter.getOnHandCartons());
                    assertEquals(0, mshAfter.getInboundCartons());
                    assertTrue(inventoryMovementRepository.findByReferenceCode("REC-MSH-001").isEmpty());
                } else {
                    // Outcome (b): Approval completed strictly BEFORE policy activation
                    assertNotNull(approveRes.get());
                    assertEquals("EXECUTED", recAfter.getStatus());
                    assertEquals(1000, smnAfter.getOnHandCartons());
                    assertEquals(5300, thrAfter.getOnHandCartons());
                    assertEquals(3200, mshAfter.getInboundCartons());
                    // Strict inventory conservation: 3500 + 6000 + 0 == 1000 + 5300 + 3200
                    assertEquals(9500, smnAfter.getOnHandCartons() + thrAfter.getOnHandCartons() + mshAfter.getInboundCartons());
                    assertEquals(2, reservations.size());
                    assertTrue(reservations.stream().allMatch(r -> "CONSUMED".equals(r.getStatus())));
                    assertEquals(4, inventoryMovementRepository.findByReferenceCode("REC-MSH-001").size());
                }
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Scenario 16: Stale policy cache entry is detected via epoch mismatch and reloaded from DB")
    void scenario16_staleCacheDetectedAndEvicted() {
        authenticateAs("admin", "ADMIN");
        policyService.approvePolicy("POLICY-001", "Approve for stale cache test");
        policyService.activatePolicy("POLICY-001", "Activate for stale cache test");

        long currentEpoch = policyEnforcementService.getCurrentEpoch();
        assertTrue(currentEpoch >= 2L);

        // Inject stale empty snapshot at outdated epoch
        policyCacheService.putStaleEntryForTesting(currentEpoch - 1L, List.of());

        PolicyEnforcementService.PolicySnapshotBundle bundle = policyEnforcementService.getActiveMandatoryPolicySnapshot();
        assertEquals(currentEpoch, bundle.epoch());
        assertFalse(bundle.activeMandatoryPolicies().isEmpty(),
                "Stale empty cache must NOT bypass DB reload of active policies");

        Map<String, ActivePolicySnapshot> blocked = policyEnforcementService.getBlockedWarehouseMap(false);
        assertTrue(blocked.containsKey("THR"));
        assertTrue(blocked.containsKey("THR-DC"));
        assertTrue(blocked.containsKey("SMN"));
    }

    @Test
    @DisplayName("Scenario 17: Policy repository unavailable fails closed with PolicyRepositoryUnavailableException and HTTP 503")
    void scenario17_policyRepositoryUnavailableFailsClosed() throws Exception {
        String managerToken = login("manager", "Manager@1234");
        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();

        authenticateAs("manager", "LOGISTICS_MANAGER");
        policyEnforcementService.setForceRepositoryUnavailableForTesting(true);
        try {
            // Direct service calls fail closed
            assertThrows(PolicyRepositoryUnavailableException.class,
                    () -> policyEnforcementService.assertOutboundAllowed("THR", "ALL_OUTBOUND_GOODS", false));

            assertThrows(PolicyRepositoryUnavailableException.class,
                    () -> optimizationService.redistribute(Map.of(
                            "destinationWarehouseCode", "MSH",
                            "productSku", "PRD-001",
                            "requiredShortageCartons", 3200
                    )));

            assertThrows(PolicyRepositoryUnavailableException.class,
                    () -> recommendationApprovalService.approveAndExecute(
                            rec.getId(), rec.getVersion(), "Should fail closed", null));

            assertThrows(PolicyRepositoryUnavailableException.class,
                    () -> operationalQueryService.createOrder(Map.of(
                            "customerCode", "CUST-001",
                            "warehouseCode", "THR",
                            "productSku", "PRD-001",
                            "orderedCartons", 5
                    )));

            // HTTP layer returns 503 POLICY_REPOSITORY_UNAVAILABLE
            MvcResult optRes = mockMvc.perform(post("/api/v1/optimization/mashhad-fixture")
                            .header("Authorization", "Bearer " + managerToken))
                    .andReturn();
            assertEquals(503, optRes.getResponse().getStatus());
            assertEquals("POLICY_REPOSITORY_UNAVAILABLE",
                    objectMapper.readTree(optRes.getResponse().getContentAsString()).get("code").asText());

            MvcResult appRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                            .header("Authorization", "Bearer " + managerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "expectedVersion", rec.getVersion(),
                                    "comment", "Should get 503"
                            ))))
                    .andReturn();
            assertEquals(503, appRes.getResponse().getStatus());
            assertEquals("POLICY_REPOSITORY_UNAVAILABLE",
                    objectMapper.readTree(appRes.getResponse().getContentAsString()).get("code").asText());
        } finally {
            policyEnforcementService.setForceRepositoryUnavailableForTesting(false);
        }
    }

    @Test
    @DisplayName("Security (Scenarios 11/20): Non-governance roles denied & audited; ADMIN cannot bypass mandatory policy")
    void security_rolesAndAdminNoBypass() {
        long auditedBefore = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("POLICY", "POLICY-001")
                .stream()
                .filter(a -> "POLICY_ACTION_FORBIDDEN".equals(a.getAction()))
                .count();

        for (String[] userRole : List.of(
                new String[]{"operator", "WAREHOUSE_OPERATOR"},
                new String[]{"auditor", "AUDITOR"},
                new String[]{"analyst", "ANALYST"}
        )) {
            authenticateAs(userRole[0], userRole[1]);
            assertThrows(ForbiddenOperationException.class,
                    () -> policyService.approvePolicy("POLICY-001", "Unauthorized approve"));
            assertThrows(ForbiddenOperationException.class,
                    () -> policyService.activatePolicy("POLICY-001", "Unauthorized activate"));
            assertThrows(ForbiddenOperationException.class,
                    () -> policyService.deactivatePolicy("POLICY-001", "Unauthorized deactivate"));
        }

        long auditedAfter = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("POLICY", "POLICY-001")
                .stream()
                .filter(a -> "POLICY_ACTION_FORBIDDEN".equals(a.getAction()))
                .count();
        assertEquals(9, auditedAfter - auditedBefore);

        authenticateAs("admin", "ADMIN");
        policyService.approvePolicy("POLICY-001", "Admin approve");
        policyService.activatePolicy("POLICY-001", "Admin activate");

        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        assertThrows(PolicyViolationException.class,
                () -> recommendationApprovalService.approveAndExecute(
                        rec.getId(), rec.getVersion(), "Admin must not override active policy", null));
    }
}
