package com.pulseroute.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.persistence.entity.InventoryItem;
import com.pulseroute.infrastructure.persistence.entity.OperationalAlert;
import com.pulseroute.infrastructure.persistence.entity.Recommendation;
import com.pulseroute.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationApprovalWorkflowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private DataSeederService dataSeederService;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private InventoryItemRepository inventoryItemRepository;
    @Autowired private RecommendationRepository recommendationRepository;
    @Autowired private OperationalAlertRepository operationalAlertRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ApprovalRecordRepository approvalRecordRepository;
    @Autowired private InventoryReservationRepository inventoryReservationRepository;
    @Autowired private InventoryMovementRepository inventoryMovementRepository;

    @BeforeEach
    void resetSeededDataset() {
        dataSeederService.resetAndReseed(42);
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-ID"))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void startupSeedingPopulatesCanonicalMashhadScenarioAndEndpoints() throws Exception {
        assertEquals(5, appUserRepository.count());
        assertEquals(13, warehouseRepository.count());
        assertEquals(100, productRepository.count());

        InventoryItem msh = inventoryItemRepository.findByWarehouseCodeAndProductSku("MSH", "PRD-001").orElseThrow();
        InventoryItem smn = inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow();
        InventoryItem thr = inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001").orElseThrow();

        assertEquals(1800, msh.getOnHandCartons());
        assertEquals(600, msh.getSafetyStockCartons());
        assertEquals(3500, smn.getOnHandCartons());
        assertEquals(1000, smn.getSafetyStockCartons());
        assertEquals(6000, thr.getOnHandCartons());
        assertEquals(1500, thr.getSafetyStockCartons());

        String managerToken = loginAndGetToken("manager", "Manager@1234");
        MvcResult fixtureRes = mockMvc.perform(post("/api/v1/optimization/mashhad-fixture")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode fixtureJson = objectMapper.readTree(fixtureRes.getResponse().getContentAsString());
        assertEquals("OPTIMAL", fixtureJson.get("solverStatus").asText());
        assertEquals(14200000L, fixtureJson.get("recommendedScenario").get("totalCostToman").asLong());
        assertEquals(19200000L, fixtureJson.get("baselineComparison").get("baselineCostToman").asLong());
        assertEquals(5000000L, fixtureJson.get("baselineComparison").get("costDifferenceToman").asLong());
    }

    @Test
    void fullHitlApprovalWorkflowWithVersionConflictIdempotencyAndAuditedRbac() throws Exception {
        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        assertEquals("PENDING_APPROVAL", rec.getStatus());

        String operatorToken = loginAndGetToken("operator", "Operator@1234");
        String managerToken = loginAndGetToken("manager", "Manager@1234");

        // 1. Unauthorized role (WAREHOUSE_OPERATOR) -> 403 + audited in audit_logs
        long auditsBefore = auditLogRepository.count();
        mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":0,\"comment\":\"Unauthorized attempt\"}"))
                .andExpect(status().isForbidden());
        assertTrue(auditLogRepository.count() > auditsBefore);
        boolean forbiddenAudited = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("RECOMMENDATION", "REC-MSH-001")
                .stream().anyMatch(a -> "APPROVAL_FORBIDDEN".equals(a.getAction()));
        assertTrue(forbiddenAudited, "Unauthorized approval attempt must be immutably audited");

        // 2. Optimistic version conflict -> 409
        mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":999,\"comment\":\"Stale version\"}"))
                .andExpect(status().isConflict());

        // 3. Valid approval by LOGISTICS_MANAGER with Idempotency-Key -> 200 EXECUTED
        MvcResult approveRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .header("Idempotency-Key", "idem-msh-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":0,\"comment\":\"Approved per POL-TRF-001\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode approvedJson = objectMapper.readTree(approveRes.getResponse().getContentAsString());
        assertEquals("EXECUTED", approvedJson.get("status").asText());
        assertEquals("manager", approvedJson.get("approvedBy").asText());

        // Verify inventory conservation & mutations
        InventoryItem smnAfter = inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow();
        InventoryItem thrAfter = inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001").orElseThrow();
        InventoryItem mshAfter = inventoryItemRepository.findByWarehouseCodeAndProductSku("MSH", "PRD-001").orElseThrow();
        assertEquals(1000, smnAfter.getOnHandCartons());
        assertEquals(0, smnAfter.getReservedCartons());
        assertEquals(5300, thrAfter.getOnHandCartons());
        assertEquals(0, thrAfter.getReservedCartons());
        assertEquals(3200, mshAfter.getInboundCartons());

        // Verify reservations consumed, movements recorded, Mashhad alert resolved
        assertEquals(2, inventoryReservationRepository.findByRecommendationId(rec.getId()).size());
        assertTrue(inventoryReservationRepository.findByRecommendationId(rec.getId())
                .stream().allMatch(r -> "CONSUMED".equals(r.getStatus())));
        assertEquals(4, inventoryMovementRepository.findByReferenceCode("REC-MSH-001").size());

        OperationalAlert mshAlert = operationalAlertRepository.findByAlertCode("ALT-MSH-001").orElseThrow();
        assertEquals("RESOLVED", mshAlert.getStatus());

        // 4. Idempotent replay with same Idempotency-Key -> 200 EXECUTED without double deduction
        mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .header("Idempotency-Key", "idem-msh-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":0,\"comment\":\"Retry\"}"))
                .andExpect(status().isOk());
        assertEquals(1000, inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001").orElseThrow().getOnHandCartons());
        assertEquals(3200, inventoryItemRepository.findByWarehouseCodeAndProductSku("MSH", "PRD-001").orElseThrow().getInboundCartons());

        // Verify approval records persisted
        assertTrue(approvalRecordRepository.findByRecommendationIdOrderByCreatedAtDesc(rec.getId()).size() >= 2);
    }

    @Test
    void draftSubmitRejectAndCancelLifecycleFlowsWork() throws Exception {
        String analystToken = loginAndGetToken("analyst", "Analyst@1234");
        String managerToken = loginAndGetToken("manager", "Manager@1234");

        // Create DRAFT recommendation as analyst
        Map<String, Object> createPayload = Map.of(
                "status", "DRAFT",
                "destinationWarehouseCode", "MSH",
                "productSku", "PRD-001",
                "allocations", List.of(Map.of(
                        "sourceWarehouseCode", "THR",
                        "destinationWarehouseCode", "MSH",
                        "productSku", "PRD-001",
                        "quantityCartons", 500,
                        "vehiclesUsed", 1,
                        "costToman", 3000000,
                        "transitHours", 11.5
                ))
        );

        MvcResult createRes = mockMvc.perform(post("/api/v1/recommendations")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createPayload)))
                .andExpect(status().isOk())
                .andReturn();
        long recId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asLong();

        // Submit DRAFT -> PENDING_APPROVAL
        MvcResult submitRes = mockMvc.perform(post("/api/v1/recommendations/" + recId + "/submit")
                        .header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode submitted = objectMapper.readTree(submitRes.getResponse().getContentAsString());
        assertEquals("PENDING_APPROVAL", submitted.get("status").asText());
        long versionAfterSubmit = submitted.get("version").asLong();

        // Reject PENDING_APPROVAL -> REJECTED as manager
        MvcResult rejectRes = mockMvc.perform(post("/api/v1/approvals/" + recId + "/reject")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + versionAfterSubmit + ",\"reason\":\"Insufficient cost savings\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("REJECTED", objectMapper.readTree(rejectRes.getResponse().getContentAsString()).get("status").asText());

        // Create another DRAFT and CANCEL it
        MvcResult createRes2 = mockMvc.perform(post("/api/v1/recommendations")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createPayload)))
                .andExpect(status().isOk())
                .andReturn();
        long recId2 = objectMapper.readTree(createRes2.getResponse().getContentAsString()).get("id").asLong();

        MvcResult cancelRes = mockMvc.perform(post("/api/v1/recommendations/" + recId2 + "/cancel")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No longer needed\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("CANCELLED", objectMapper.readTree(cancelRes.getResponse().getContentAsString()).get("status").asText());

        // Verify /api/v1/audit endpoint returns immutable records
        mockMvc.perform(get("/api/v1/audit")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());
    }
}
