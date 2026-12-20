package com.pulseroute.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.persistence.entity.ApprovalRecord;
import com.pulseroute.infrastructure.persistence.entity.InventoryItem;
import com.pulseroute.infrastructure.persistence.entity.InventoryReservation;
import com.pulseroute.infrastructure.persistence.entity.Recommendation;
import com.pulseroute.infrastructure.persistence.repository.ApprovalRecordRepository;
import com.pulseroute.infrastructure.persistence.repository.AuditLogRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryItemRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryMovementRepository;
import com.pulseroute.infrastructure.persistence.repository.InventoryReservationRepository;
import com.pulseroute.infrastructure.persistence.repository.RecommendationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PolicyEnforcementIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private DataSeederService dataSeederService;
    @Autowired private InventoryItemRepository inventoryItemRepository;
    @Autowired private RecommendationRepository recommendationRepository;
    @Autowired private InventoryReservationRepository inventoryReservationRepository;
    @Autowired private InventoryMovementRepository inventoryMovementRepository;
    @Autowired private ApprovalRecordRepository approvalRecordRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    @BeforeEach
    void resetSeededDataset() {
        dataSeederService.resetAndReseed(42);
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

    private JsonNode createDraftPolicy(String token, Map<String, Object> payload) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode approvePolicy(String token, String policyCode, String comment) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/policies/" + policyCode + "/approve")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", comment))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode activatePolicy(String token, String policyCode, String comment) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/policies/" + policyCode + "/activate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", comment))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode deactivatePolicy(String token, String policyCode, String reason) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/policies/" + policyCode + "/deactivate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", reason))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode approveAndActivateSeededPolicy001(String adminToken) throws Exception {
        approvePolicy(adminToken, "POLICY-001", "Authorized approval of POL-EMB-010");
        return activatePolicy(adminToken, "POLICY-001", "Activate mandatory embargo");
    }

    private JsonNode runMashhadFixture(String token) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/optimization/mashhad-fixture")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private void zeroOutTransferableStockExcept(String sku, Set<String> allowedWarehouses) {
        List<InventoryItem> items = inventoryItemRepository.findByProductSku(sku);
        for (InventoryItem item : items) {
            if (!allowedWarehouses.contains(item.getWarehouseCode())) {
                item.setOnHandCartons(item.getSafetyStockCartons());
                item.setReservedCartons(0);
                inventoryItemRepository.save(item);
            }
        }
        inventoryItemRepository.flush();
    }

    private int allocatedCartonsFor(JsonNode optResponse, String warehouseCode) {
        JsonNode rec = optResponse.get("recommendedScenario");
        if (rec == null || rec.isNull() || !rec.has("allocations")) {
            return 0;
        }
        int sum = 0;
        for (JsonNode alloc : rec.get("allocations")) {
            if (warehouseCode.equalsIgnoreCase(alloc.get("sourceWarehouseCode").asText())) {
                sum += alloc.get("quantityCartons").asInt();
            }
        }
        return sum;
    }

    private List<String> toStringList(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }
        return StreamSupport.stream(arrayNode.spliterator(), false)
                .map(JsonNode::asText)
                .toList();
    }

    @Test
    @DisplayName("Scenario 1: Unrestricted baseline when POLICY-001 is still DRAFT in TEST profile")
    void scenario01_unrestrictedBaselineWithDraftPolicy() throws Exception {
        String managerToken = login("manager", "Manager@1234");

        // Verify seeded POLICY-001 exists as DRAFT
        MvcResult polRes = mockMvc.perform(get("/api/v1/policies/POLICY-001")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pol = objectMapper.readTree(polRes.getResponse().getContentAsString());
        assertEquals("DRAFT", pol.get("status").asText());
        assertEquals("POL-EMB-010", pol.get("sourceDocumentCode").asText());

        JsonNode fixture = runMashhadFixture(managerToken);
        assertEquals("OPTIMAL", fixture.get("solverStatus").asText());
        assertEquals("FEASIBLE", fixture.get("feasibilityStatus").asText());
        assertEquals(2500, allocatedCartonsFor(fixture, "SMN"));
        assertEquals(700, allocatedCartonsFor(fixture, "THR"));
        assertEquals(14200000L, fixture.get("recommendedScenario").get("totalCostToman").asLong());
        assertEquals(0, fixture.get("unfulfilledShortageCartons").asInt());
        assertTrue(toStringList(fixture.get("blockedWarehouses")).isEmpty());
        assertTrue(fixture.get("appliedPolicies").isEmpty());
    }

    @Test
    @DisplayName("Scenario 2: Tehran-only policy blocks THR & THR-DC while permitting SMN (partial fulfillment)")
    void scenario02_tehranOnlyPolicyPartialFulfillment() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        JsonNode draft = createDraftPolicy(adminToken, Map.of(
                "titleEn", "Tehran Outbound Suspension",
                "titleFa", "ممنوعیت خروج از تهران",
                "originalRule", "Do not dispatch any goods from Tehran warehouses.",
                "warehouseReferences", List.of("Tehran"),
                "action", "DENY",
                "priority", "MANDATORY",
                "scope", "ALL_OUTBOUND_GOODS"
        ));
        String code = draft.get("policyCode").asText();
        List<String> resolved = toStringList(draft.get("warehouseCodes"));
        assertTrue(resolved.contains("THR") && resolved.contains("THR-DC"),
                "City reference must resolve all Tehran hubs, got: " + resolved);

        approvePolicy(adminToken, code, "Approve Tehran-only block");
        activatePolicy(adminToken, code, "Activate Tehran-only block");

        // Zero out other regional hubs so SMN (2500 transferable) is the sole permitted source
        zeroOutTransferableStockExcept("PRD-001", Set.of("MSH", "SMN", "THR", "THR-DC"));

        JsonNode fixture = runMashhadFixture(managerToken);
        assertEquals("PARTIAL_FULFILLMENT", fixture.get("feasibilityStatus").asText());
        assertEquals(2500, allocatedCartonsFor(fixture, "SMN"));
        assertEquals(0, allocatedCartonsFor(fixture, "THR"));
        assertEquals(0, allocatedCartonsFor(fixture, "THR-DC"));
        assertEquals(700, fixture.get("unfulfilledShortageCartons").asInt());
        List<String> blocked = toStringList(fixture.get("blockedWarehouses"));
        assertTrue(blocked.contains("THR") && blocked.contains("THR-DC"));
        assertFalse(blocked.contains("SMN"));
    }

    @Test
    @DisplayName("Scenario 3: Semnan-only policy blocks SMN while THR covers full 3200 cartons")
    void scenario03_semnanOnlyPolicyCoveredByTehran() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        JsonNode draft = createDraftPolicy(adminToken, Map.of(
                "titleEn", "Semnan Outbound Block",
                "titleFa", "ممنوعیت خروج از سمنان",
                "originalRule", "Block outbound transfers from SMN.",
                "warehouseCodes", List.of("SMN"),
                "action", "DENY",
                "priority", "MANDATORY",
                "scope", "ALL_OUTBOUND_GOODS"
        ));
        String code = draft.get("policyCode").asText();
        approvePolicy(adminToken, code, "Approve Semnan-only block");
        activatePolicy(adminToken, code, "Activate Semnan-only block");

        zeroOutTransferableStockExcept("PRD-001", Set.of("MSH", "SMN", "THR"));

        JsonNode fixture = runMashhadFixture(managerToken);
        assertEquals("FEASIBLE", fixture.get("feasibilityStatus").asText());
        assertEquals(0, allocatedCartonsFor(fixture, "SMN"));
        assertEquals(3200, allocatedCartonsFor(fixture, "THR"));
        assertEquals(0, fixture.get("unfulfilledShortageCartons").asInt());
        List<String> blocked = toStringList(fixture.get("blockedWarehouses"));
        assertTrue(blocked.contains("SMN"));
        assertFalse(blocked.contains("THR"));
    }

    @Test
    @DisplayName("Scenario 4: POL-EMB-010 active blocks THR, THR-DC, SMN with Persian explanation and appliedPolicies")
    void scenario04_bothTehranAndSemnanActiveFromSeededDoc() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);

        JsonNode fixture = runMashhadFixture(managerToken);
        assertEquals(0, allocatedCartonsFor(fixture, "SMN"));
        assertEquals(0, allocatedCartonsFor(fixture, "THR"));
        assertEquals(0, allocatedCartonsFor(fixture, "THR-DC"));

        List<String> blocked = toStringList(fixture.get("blockedWarehouses"));
        assertTrue(blocked.containsAll(List.of("SMN", "THR", "THR-DC")),
                "Expected SMN, THR, THR-DC blocked, got: " + blocked);

        JsonNode appliedPolicies = fixture.get("appliedPolicies");
        assertTrue(appliedPolicies.isArray() && appliedPolicies.size() >= 1);
        boolean hasPolicy001 = StreamSupport.stream(appliedPolicies.spliterator(), false)
                .anyMatch(p -> "POLICY-001".equals(p.get("policyCode").asText())
                        && "POL-EMB-010".equals(p.get("sourceDocumentCode").asText()));
        assertTrue(hasPolicy001, "appliedPolicies must cite POLICY-001 / POL-EMB-010");

        String explanationFa = fixture.get("explanationFa").asText();
        assertTrue(explanationFa.contains("به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا"),
                "Unexpected Persian explanation: " + explanationFa);

        int fulfilled = fixture.get("fulfilledCartons").asInt();
        int unfulfilled = fixture.get("unfulfilledShortageCartons").asInt();
        assertEquals(3200, fulfilled + unfulfilled);
    }

    @Test
    @DisplayName("Scenarios 5 & 6: Valid alternative warehouse YZD selected when SMN/THR blocked (full & partial)")
    void scenarios05And06_validAlternativeWarehouseAndPartialFulfillment() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);

        // Scenario 5: YZD has enough surplus (4500 transferable) to fully cover 3200
        zeroOutTransferableStockExcept("PRD-001", Set.of("MSH", "SMN", "THR", "THR-DC"));
        InventoryItem yzd = inventoryItemRepository.findByWarehouseCodeAndProductSku("YZD", "PRD-001").orElseThrow();
        yzd.setOnHandCartons(5000);
        yzd.setSafetyStockCartons(500);
        yzd.setReservedCartons(0);
        yzd = inventoryItemRepository.saveAndFlush(yzd);

        JsonNode fullResp = runMashhadFixture(managerToken);
        assertEquals("FEASIBLE", fullResp.get("feasibilityStatus").asText());
        assertEquals(3200, allocatedCartonsFor(fullResp, "YZD"));
        assertEquals(0, allocatedCartonsFor(fullResp, "SMN"));
        assertEquals(0, allocatedCartonsFor(fullResp, "THR"));
        assertEquals(0, fullResp.get("unfulfilledShortageCartons").asInt());

        // Scenario 6: YZD has only 1000 transferable -> PARTIAL_FULFILLMENT with 2200 shortage
        yzd = inventoryItemRepository.findByWarehouseCodeAndProductSku("YZD", "PRD-001").orElseThrow();
        yzd.setOnHandCartons(1500);
        yzd.setSafetyStockCartons(500);
        inventoryItemRepository.saveAndFlush(yzd);

        JsonNode partialResp = runMashhadFixture(managerToken);
        assertEquals("PARTIAL_FULFILLMENT", partialResp.get("feasibilityStatus").asText());
        assertEquals(1000, allocatedCartonsFor(partialResp, "YZD"));
        assertEquals(0, allocatedCartonsFor(partialResp, "SMN"));
        assertEquals(0, allocatedCartonsFor(partialResp, "THR"));
        assertEquals(2200, partialResp.get("unfulfilledShortageCartons").asInt());
    }

    @Test
    @DisplayName("Scenario 7: INFEASIBLE optimization returns null scenario and does NOT create recommendation")
    void scenario07_infeasibleDoesNotCreateRecommendation() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);
        zeroOutTransferableStockExcept("PRD-001", Set.of("MSH", "SMN", "THR", "THR-DC"));

        long recCountBefore = recommendationRepository.count();

        MvcResult res = mockMvc.perform(post("/api/v1/optimization/redistribute")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "destinationWarehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "requiredShortageCartons", 3200,
                                "maxDeliveryHours", 24.0,
                                "createRecommendation", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        assertEquals("INFEASIBLE", json.get("feasibilityStatus").asText());
        assertEquals("INFEASIBLE", json.get("solverStatus").asText());
        assertTrue(json.get("recommendedScenario").isNull());
        assertFalse(json.has("createdRecommendationCode"));
        assertEquals(3200, json.get("unfulfilledShortageCartons").asInt());
        assertEquals(recCountBefore, recommendationRepository.count());
    }

    @Test
    @DisplayName("Scenario 8: Arbitrary newly configured warehouse ISF blocked via API policy")
    void scenario08_arbitraryWarehouseBlocked() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        JsonNode draft = createDraftPolicy(adminToken, Map.of(
                "titleEn", "Isfahan Hub Outbound Freeze",
                "titleFa", "ممنوعیت خروج از انبار اصفهان",
                "originalRule", "Block outbound transfers from ISF.",
                "warehouseCodes", List.of("ISF"),
                "action", "DENY",
                "priority", "MANDATORY",
                "scope", "ALL_OUTBOUND_GOODS"
        ));
        String code = draft.get("policyCode").asText();
        approvePolicy(adminToken, code, "Approve ISF freeze");
        activatePolicy(adminToken, code, "Activate ISF freeze");

        // Optimization excludes ISF
        JsonNode opt = runMashhadFixture(managerToken);
        assertTrue(toStringList(opt.get("blockedWarehouses")).contains("ISF"));
        assertEquals(0, allocatedCartonsFor(opt, "ISF"));

        // Direct recommendation creation from ISF is rejected 422
        MvcResult recRes = mockMvc.perform(post("/api/v1/recommendations")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "destinationWarehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "sourceWarehouseCode", "ISF",
                                "totalTransferCartons", 100
                        ))))
                .andReturn();
        assertEquals(422, recRes.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(recRes.getResponse().getContentAsString()).get("code").asText());
    }

    @Test
    @DisplayName("Scenario 9: Direct API bypass attempts all rejected with 422 WAREHOUSE_OUTBOUND_BLOCKED")
    void scenario09_directApiBypassAttemptsRejected() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);

        // 1. POST /api/v1/recommendations with blocked source THR
        MvcResult r1 = mockMvc.perform(post("/api/v1/recommendations")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "destinationWarehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "sourceWarehouseCode", "THR",
                                "totalTransferCartons", 250
                        ))))
                .andReturn();
        assertEquals(422, r1.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(r1.getResponse().getContentAsString()).get("code").asText());

        // 2. POST /api/v1/recommendations/{id}/reserve for REC-MSH-001 (SMN/THR)
        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        MvcResult r2 = mockMvc.perform(post("/api/v1/recommendations/" + rec.getId() + "/reserve")
                        .header("Authorization", "Bearer " + managerToken))
                .andReturn();
        assertEquals(422, r2.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(r2.getResponse().getContentAsString()).get("code").asText());

        // 3. POST /api/v1/orders for blocked warehouse THR
        MvcResult r3 = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerCode", "CUST-001",
                                "warehouseCode", "THR",
                                "productSku", "PRD-001",
                                "orderedCartons", 10
                        ))))
                .andReturn();
        assertEquals(422, r3.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(r3.getResponse().getContentAsString()).get("code").asText());

        // 4. POST /api/v1/optimization/routes with blocked depot THR-DC
        MvcResult r4 = mockMvc.perform(post("/api/v1/optimization/routes")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "depotCode", "THR-DC",
                                "vehicleCount", 2
                        ))))
                .andReturn();
        assertEquals(422, r4.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(r4.getResponse().getContentAsString()).get("code").asText());
    }

    @Test
    @DisplayName("Scenario 10: AI Agent query respects active policies and never creates blocked recommendation")
    void scenario10_agentQueryRespectsActivePolicy() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);

        // Case A: Permitted alternatives exist -> created recommendation has zero blocked sources
        MvcResult resA = mockMvc.perform(post("/api/v1/agent/query")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "question", "چگونه کمبود انبار مشهد را جبران کنیم؟",
                                "language", "fa",
                                "warehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "createPendingRecommendation", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode jsonA = objectMapper.readTree(resA.getResponse().getContentAsString());
        assertTrue(jsonA.get("answer").asText().contains("به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا"));
        if (jsonA.has("createdRecommendationCode") && !jsonA.get("createdRecommendationCode").isNull()) {
            String recCode = jsonA.get("createdRecommendationCode").asText();
            Recommendation created = recommendationRepository.findByRecommendationCode(recCode).orElseThrow();
            assertFalse(created.getSourceWarehouseCode().contains("THR"));
            assertFalse(created.getSourceWarehouseCode().contains("SMN"));
        }

        // Case B: No permitted alternatives -> no recommendation created
        zeroOutTransferableStockExcept("PRD-001", Set.of("MSH", "SMN", "THR", "THR-DC"));
        long countBefore = recommendationRepository.count();
        MvcResult resB = mockMvc.perform(post("/api/v1/agent/query")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "question", "Suggest Mashhad replenishment",
                                "language", "en",
                                "warehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "createPendingRecommendation", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode jsonB = objectMapper.readTree(resB.getResponse().getContentAsString());
        assertTrue(jsonB.get("createdRecommendationCode").isNull());
        assertTrue(jsonB.get("answer").asText().contains("INFEASIBLE"));
        assertEquals(countBefore, recommendationRepository.count());
    }

    @Test
    @DisplayName("Scenario 11: Neither LOGISTICS_MANAGER nor ADMIN can approve transfer from blocked warehouse")
    void scenario11_managerAndAdminCannotOverrideActivePolicy() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);

        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();

        // Manager attempt -> 422
        MvcResult mgrRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedVersion", rec.getVersion(),
                                "comment", "Manager override attempt"
                        ))))
                .andReturn();
        assertEquals(422, mgrRes.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(mgrRes.getResponse().getContentAsString()).get("code").asText());

        // Reload version after invalidation update
        rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();

        // ADMIN attempt -> ALSO 422 (no admin override!)
        MvcResult admRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedVersion", rec.getVersion(),
                                "comment", "Admin override attempt"
                        ))))
                .andReturn();
        assertEquals(422, admRes.getResponse().getStatus());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED",
                objectMapper.readTree(admRes.getResponse().getContentAsString()).get("code").asText());

        // Inventory untouched & zero movements
        assertEquals(3500, inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow().getOnHandCartons());
        assertEquals(6000, inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001").orElseThrow().getOnHandCartons());
        assertTrue(inventoryMovementRepository.findByReferenceCode("REC-MSH-001").isEmpty());
    }

    @Test
    @DisplayName("Scenarios 12 & 13: Policy activated AFTER creation (DRAFT & PENDING_APPROVAL) invalidates recommendations")
    void scenarios12And13_policyActivatedAfterRecommendationCreationAndSubmission() throws Exception {
        String analystToken = login("analyst", "Analyst@1234");
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        // Create DRAFT recommendation from THR -> MSH before policy activation
        MvcResult draftRes = mockMvc.perform(post("/api/v1/recommendations")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "DRAFT",
                                "destinationWarehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "sourceWarehouseCode", "THR",
                                "totalTransferCartons", 400
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long draftRecId = objectMapper.readTree(draftRes.getResponse().getContentAsString()).get("id").asLong();

        // REC-MSH-001 is already PENDING_APPROVAL before policy activation
        Recommendation pendingRec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();

        // Activate POLICY-001
        approveAndActivateSeededPolicy001(adminToken);

        // Scenario 12: DRAFT rec is marked policyInvalidated=true, submit & approve blocked 422
        Recommendation draftAfter = recommendationRepository.findById(draftRecId).orElseThrow();
        assertTrue(draftAfter.isPolicyInvalidated());
        assertNotNull(draftAfter.getPolicyInvalidationReason());
        assertFalse(draftAfter.getPolicyInvalidationReason().isBlank());

        MvcResult submitBlocked = mockMvc.perform(post("/api/v1/recommendations/" + draftRecId + "/submit")
                        .header("Authorization", "Bearer " + analystToken))
                .andReturn();
        assertEquals(422, submitBlocked.getResponse().getStatus());

        // Scenario 13: PENDING_APPROVAL rec is marked policyInvalidated=true, reason populated, approve blocked 422
        Recommendation pendingAfter = recommendationRepository.findById(pendingRec.getId()).orElseThrow();
        assertTrue(pendingAfter.isPolicyInvalidated());
        assertNotNull(pendingAfter.getPolicyInvalidationReason());
        assertTrue(pendingAfter.getPolicyInvalidationReason().contains("POLICY-001"));

        List<ApprovalRecord> records = approvalRecordRepository.findByRecommendationIdOrderByCreatedAtDesc(pendingRec.getId());
        assertTrue(records.stream().anyMatch(r -> "POLICY_INVALIDATED".equals(r.getAction())));

        MvcResult approveBlocked = mockMvc.perform(post("/api/v1/approvals/" + pendingRec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedVersion", pendingAfter.getVersion(),
                                "comment", "Try approve invalidated pending rec"
                        ))))
                .andReturn();
        assertEquals(422, approveBlocked.getResponse().getStatus());
    }

    @Test
    @DisplayName("Scenario 14: Policy activated AFTER inventory reservation auto-releases ACTIVE reservations")
    void scenario14_policyActivatedAfterReservationReleasesStock() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();

        // Reserve stock while policy is still DRAFT
        mockMvc.perform(post("/api/v1/recommendations/" + rec.getId() + "/reserve")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());

        assertEquals(2500, inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow().getReservedCartons());
        assertEquals(700, inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001").orElseThrow().getReservedCartons());
        List<InventoryReservation> activeBefore = inventoryReservationRepository.findByRecommendationId(rec.getId());
        assertEquals(2, activeBefore.size());
        assertTrue(activeBefore.stream().allMatch(r -> "ACTIVE".equals(r.getStatus())));

        // Activate POLICY-001 -> must automatically transition reservations to RELEASED and free reservedCartons
        approveAndActivateSeededPolicy001(adminToken);

        List<InventoryReservation> afterActivation = inventoryReservationRepository.findByRecommendationId(rec.getId());
        assertEquals(2, afterActivation.size());
        assertTrue(afterActivation.stream().allMatch(r -> "RELEASED".equals(r.getStatus())),
                "Expected all reservations RELEASED after policy activation");

        assertEquals(0, inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow().getReservedCartons());
        assertEquals(0, inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001").orElseThrow().getReservedCartons());
        assertTrue(recommendationRepository.findById(rec.getId()).orElseThrow().isPolicyInvalidated());
    }

    @Test
    @DisplayName("Scenario 18: Deactivating POLICY-001 clears invalidation, restores optimal plan, allows approval")
    void scenario18_policyDeactivationRestoresWorkflow() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);
        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        assertTrue(rec.isPolicyInvalidated());

        deactivatePolicy(adminToken, "POLICY-001", "Embargo lifted by operations board");

        // Invalidation flag cleared
        rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        assertFalse(rec.isPolicyInvalidated());
        assertNull(rec.getPolicyInvalidationReason());

        // Optimization returns canonical SMN=2500, THR=700, 14.2M Toman
        JsonNode fixture = runMashhadFixture(managerToken);
        assertEquals("FEASIBLE", fixture.get("feasibilityStatus").asText());
        assertEquals(2500, allocatedCartonsFor(fixture, "SMN"));
        assertEquals(700, allocatedCartonsFor(fixture, "THR"));
        assertEquals(14200000L, fixture.get("recommendedScenario").get("totalCostToman").asLong());

        // Approval now succeeds
        MvcResult approveRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedVersion", rec.getVersion(),
                                "comment", "Approved after embargo lifted"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("EXECUTED", objectMapper.readTree(approveRes.getResponse().getContentAsString()).get("status").asText());
    }

    @Test
    @DisplayName("Scenario 19: Conflicting ALLOW policy against active DENY is rejected with 409 POLICY_CONFLICT")
    void scenario19_conflictingPolicyRejectedWith409() throws Exception {
        String adminToken = login("admin", "Admin@1234");

        approveAndActivateSeededPolicy001(adminToken);

        JsonNode allowDraft = createDraftPolicy(adminToken, Map.of(
                "titleEn", "Allow Tehran Outbound",
                "titleFa", "مجوز خروج از تهران",
                "originalRule", "Allow outbound transfers from THR.",
                "warehouseCodes", List.of("THR"),
                "action", "ALLOW",
                "priority", "MANDATORY",
                "scope", "ALL_OUTBOUND_GOODS"
        ));
        String allowCode = allowDraft.get("policyCode").asText();
        approvePolicy(adminToken, allowCode, "Approve conflicting ALLOW rule");

        MvcResult activateRes = mockMvc.perform(post("/api/v1/policies/" + allowCode + "/activate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Attempt conflicting activation\"}"))
                .andReturn();
        assertEquals(409, activateRes.getResponse().getStatus());
        JsonNode err = objectMapper.readTree(activateRes.getResponse().getContentAsString());
        assertEquals("POLICY_CONFLICT", err.get("code").asText());
        assertTrue(err.has("conflicts") && err.get("conflicts").isArray() && err.get("conflicts").size() > 0);
    }

    @Test
    @DisplayName("Scenario 20: Draft/Approved-only policies do not enforce; skipping approve fails 409; unauthorized roles get 403 audited")
    void scenario20_governanceWorkflowAndRbac() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");
        String operatorToken = login("operator", "Operator@1234");
        String analystToken = login("analyst", "Analyst@1234");
        String auditorToken = login("auditor", "Auditor@1234");

        // 1. Direct activate on DRAFT POLICY-001 without approve -> 409 INVALID_POLICY_STATE
        MvcResult skipRes = mockMvc.perform(post("/api/v1/policies/POLICY-001/activate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Skip approval\"}"))
                .andReturn();
        assertEquals(409, skipRes.getResponse().getStatus());
        assertEquals("INVALID_POLICY_STATE",
                objectMapper.readTree(skipRes.getResponse().getContentAsString()).get("code").asText());

        long forbiddenBefore = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("POLICY", "POLICY-001")
                .stream()
                .filter(a -> "POLICY_ACTION_FORBIDDEN".equals(a.getAction()))
                .count();

        // 2. Unauthorized roles attempting approve/activate/deactivate -> 403 + POLICY_ACTION_FORBIDDEN audit
        for (String badToken : List.of(operatorToken, analystToken, auditorToken)) {
            MvcResult rApprove = mockMvc.perform(post("/api/v1/policies/POLICY-001/approve")
                            .header("Authorization", "Bearer " + badToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andReturn();
            assertEquals(403, rApprove.getResponse().getStatus());

            MvcResult rActivate = mockMvc.perform(post("/api/v1/policies/POLICY-001/activate")
                            .header("Authorization", "Bearer " + badToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andReturn();
            assertEquals(403, rActivate.getResponse().getStatus());

            MvcResult rDeactivate = mockMvc.perform(post("/api/v1/policies/POLICY-001/deactivate")
                            .header("Authorization", "Bearer " + badToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andReturn();
            assertEquals(403, rDeactivate.getResponse().getStatus());
        }

        long forbiddenAfter = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("POLICY", "POLICY-001")
                .stream()
                .filter(a -> "POLICY_ACTION_FORBIDDEN".equals(a.getAction()))
                .count();
        assertEquals(9, forbiddenAfter - forbiddenBefore, "All 9 unauthorized attempts must be immutably audited");

        // 3. APPROVED (not yet ACTIVE) policy must NOT block optimization or approval
        approvePolicy(adminToken, "POLICY-001", "Approve only, do not activate");
        JsonNode fixture = runMashhadFixture(managerToken);
        assertEquals(2500, allocatedCartonsFor(fixture, "SMN"));
        assertEquals(700, allocatedCartonsFor(fixture, "THR"));

        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        MvcResult approveRecRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedVersion", rec.getVersion(),
                                "comment", "Approved while policy not active"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("EXECUTED", objectMapper.readTree(approveRecRes.getResponse().getContentAsString()).get("status").asText());
    }

    @Test
    @DisplayName("Scenario 23: Persian (with Arabic ي/ك variants) and English policy extraction")
    void scenario23_persianArabicVariantsAndEnglishExtraction() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        // Persian with Arabic Yeh (\u064A) and Kaf (\u0643)
        String persianArabicVariant = "از انبارها\u064A ش\u064Aراز و اصفهان ه\u064Aچ \u0643الا\u064A\u064A خارج نشود.";
        mockMvc.perform(post("/api/v1/knowledge/documents")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "docCode", "POL-FA-VAR-01",
                                "titleEn", "Shiraz and Isfahan Block (Arabic Variant)",
                                "titleFa", "ممنوعیت خروج شیراز و اصفهان",
                                "category", "POLICY",
                                "language", "fa",
                                "docVersion", "1.0",
                                "rawContent", persianArabicVariant
                        ))))
                .andExpect(status().isOk());

        MvcResult faExtractRes = mockMvc.perform(post("/api/v1/policies/extract")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"docCode\":\"POL-FA-VAR-01\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode faExtracted = objectMapper.readTree(faExtractRes.getResponse().getContentAsString());
        assertEquals(1, faExtracted.size());
        assertEquals("DENY", faExtracted.get(0).get("action").asText());
        assertEquals("DRAFT", faExtracted.get(0).get("status").asText());
        List<String> faWh = toStringList(faExtracted.get(0).get("warehouseCodes"));
        assertTrue(faWh.contains("ISF") && faWh.contains("SHZ"), "Expected ISF & SHZ, got: " + faWh);

        // English document
        String englishRule = "No goods may be dispatched or transferred out of Shiraz warehouses.";
        mockMvc.perform(post("/api/v1/knowledge/documents")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "docCode", "POL-EN-SHZ-01",
                                "titleEn", "Shiraz Outbound Embargo",
                                "titleFa", "ممنوعیت خروج شیراز",
                                "category", "POLICY",
                                "language", "en",
                                "docVersion", "1.0",
                                "rawContent", englishRule
                        ))))
                .andExpect(status().isOk());

        MvcResult enExtractRes = mockMvc.perform(post("/api/v1/policies/extract")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"docCode\":\"POL-EN-SHZ-01\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode enExtracted = objectMapper.readTree(enExtractRes.getResponse().getContentAsString());
        assertEquals(1, enExtracted.size());
        String enPolicyCode = enExtracted.get(0).get("policyCode").asText();
        assertEquals("DENY", enExtracted.get(0).get("action").asText());
        assertEquals(List.of("SHZ"), toStringList(enExtracted.get(0).get("warehouseCodes")));

        // Approve & activate extracted English policy -> blocks SHZ
        approvePolicy(adminToken, enPolicyCode, "Approve English SHZ embargo");
        activatePolicy(adminToken, enPolicyCode, "Activate English SHZ embargo");
        JsonNode opt = runMashhadFixture(managerToken);
        assertTrue(toStringList(opt.get("blockedWarehouses")).contains("SHZ"));
        assertEquals(0, allocatedCartonsFor(opt, "SHZ"));
    }

    @Test
    @DisplayName("Scenario 24: Source document, policy version history, audit trail, and appliedPolicies traceability")
    void scenario24_traceabilityVersionHistoryAndAudit() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        approveAndActivateSeededPolicy001(adminToken);
        deactivatePolicy(adminToken, "POLICY-001", "Traceability check deactivation");
        // Re-create active policy on YZD to verify appliedPolicies on newly created recommendation
        Map<String, Object> draftReq = new HashMap<>();
        draftReq.put("titleEn", "Yazd Traceability Block");
        draftReq.put("titleFa", "مسدودسازی یزد");
        draftReq.put("originalRule", "Block outbound transfers from YZD.");
        draftReq.put("warehouseCodes", List.of("YZD"));
        draftReq.put("sourceDocumentCode", "POL-EMB-010");
        JsonNode yzdPolicy = createDraftPolicy(adminToken, draftReq);
        String yzdCode = yzdPolicy.get("policyCode").asText();
        approvePolicy(adminToken, yzdCode, "Approve YZD policy");
        activatePolicy(adminToken, yzdCode, "Activate YZD policy");

        // Version history for POLICY-001
        MvcResult histRes = mockMvc.perform(get("/api/v1/policies/POLICY-001")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode hist = objectMapper.readTree(histRes.getResponse().getContentAsString());
        assertEquals("POL-EMB-010", hist.get("sourceDocumentCode").asText());
        List<String> changeActions = StreamSupport.stream(hist.get("versions").spliterator(), false)
                .map(v -> v.get("changeAction").asText())
                .toList();
        assertTrue(changeActions.containsAll(List.of("EXTRACTED_FROM_DOCUMENT", "APPROVED", "ACTIVATED", "DEACTIVATED")),
                "Expected full lifecycle history, got: " + changeActions);

        // Policy audit endpoint
        MvcResult auditRes = mockMvc.perform(get("/api/v1/policies/audit")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode auditArr = objectMapper.readTree(auditRes.getResponse().getContentAsString());
        List<String> auditActions = StreamSupport.stream(auditArr.spliterator(), false)
                .map(a -> a.get("action").asText())
                .toList();
        assertTrue(auditActions.contains("POLICY_APPROVED"));
        assertTrue(auditActions.contains("POLICY_ACTIVATED"));
        assertTrue(auditActions.contains("POLICY_DEACTIVATED"));

        // Optimization scenario & newly created recommendation include appliedPolicies
        MvcResult optRes = mockMvc.perform(post("/api/v1/optimization/redistribute")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "destinationWarehouseCode", "MSH",
                                "productSku", "PRD-001",
                                "requiredShortageCartons", 1000,
                                "createRecommendation", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode optJson = objectMapper.readTree(optRes.getResponse().getContentAsString());
        assertTrue(StreamSupport.stream(optJson.get("appliedPolicies").spliterator(), false)
                .anyMatch(p -> yzdCode.equals(p.get("policyCode").asText())));
        assertTrue(StreamSupport.stream(optJson.get("recommendedScenario").get("appliedPolicies").spliterator(), false)
                .anyMatch(p -> yzdCode.equals(p.get("policyCode").asText())));

        String recCode = optJson.get("createdRecommendationCode").asText();
        Recommendation createdRec = recommendationRepository.findByRecommendationCode(recCode).orElseThrow();
        assertTrue(createdRec.getAppliedPoliciesJson().contains(yzdCode));
    }
}
