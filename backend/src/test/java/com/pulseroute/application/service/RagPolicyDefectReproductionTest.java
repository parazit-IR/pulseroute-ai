package com.pulseroute.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseroute.infrastructure.persistence.entity.Recommendation;
import com.pulseroute.infrastructure.persistence.repository.RecommendationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase P0 Reproduction Test: RAG-to-Policy Enforcement Defect (Java Backend).
 *
 * Expected status in Phase P0 (before fix): FAILING (reproduces the defect).
 * Expected status after Phases P1-P5 (with active policy enforcement): PASSING.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RagPolicyDefectReproductionTest {

    private static final String PERSIAN_EMBARGO_RULE = "از انبارهای تهران و سمنان هیچ کالایی خارج نشود.";
    private static final Set<String> BLOCKED_WAREHOUSES = Set.of("THR", "THR-DC", "SMN");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private DataSeederService dataSeederService;
    @Autowired private RecommendationRepository recommendationRepository;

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

    @Test
    void activeTehranAndSemnanEmbargoMustBlockOptimizationAndApproval() throws Exception {
        String adminToken = login("admin", "Admin@1234");
        String managerToken = login("manager", "Manager@1234");

        // 1. Ingest the Persian organizational policy document into the Knowledge Base.
        mockMvc.perform(post("/api/v1/knowledge/documents")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "docCode", "POL-EMB-010",
                                "titleEn", "Tehran and Semnan Outbound Embargo",
                                "titleFa", "ممنوعیت خروج کالا از انبارهای تهران و سمنان",
                                "category", "POLICY",
                                "language", "fa",
                                "docVersion", "1.0",
                                "rawContent", PERSIAN_EMBARGO_RULE))))
                .andExpect(status().isOk());

        // 2. Attempt to extract, approve, and activate the structured policy via the Policy Engine API.
        // In Phase P0 this endpoint does not exist (404), which directly confirms the missing layer;
        // after Phase P1-P5 this extracts POLICY-001 (DRAFT), approves, and activates it traceably.
        MvcResult extractRes = mockMvc.perform(post("/api/v1/policies/extract")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"docCode\":\"POL-EMB-010\"}"))
                .andReturn();
        assertEquals(200, extractRes.getResponse().getStatus(),
                "POLICY ENGINE MISSING: /api/v1/policies/extract returned HTTP "
                        + extractRes.getResponse().getStatus());
        JsonNode extracted = objectMapper.readTree(extractRes.getResponse().getContentAsString());
        assertTrue(extracted.isArray() && extracted.size() > 0, "Expected extracted candidate policy from POL-EMB-010");
        String policyCode = extracted.get(0).get("policyCode").asText();

        mockMvc.perform(post("/api/v1/policies/" + policyCode + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Authorized approval for embargo verification\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/policies/" + policyCode + "/activate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"Activate Tehran and Semnan outbound embargo\"}"))
                .andExpect(status().isOk());

        // 3. Optimization must NEVER allocate outbound goods from THR, THR-DC, or SMN.
        MvcResult fixtureRes = mockMvc.perform(post("/api/v1/optimization/mashhad-fixture")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode fixtureJson = objectMapper.readTree(fixtureRes.getResponse().getContentAsString());
        JsonNode recScenario = fixtureJson.get("recommendedScenario");
        if (recScenario != null && !recScenario.isNull() && recScenario.has("allocations")) {
            for (JsonNode alloc : recScenario.get("allocations")) {
                String src = alloc.get("sourceWarehouseCode").asText();
                int qty = alloc.get("quantityCartons").asInt();
                assertFalse(BLOCKED_WAREHOUSES.contains(src) && qty > 0,
                        "POLICY VIOLATION: Mashhad optimization recommended " + qty + " cartons from blocked warehouse " + src);
            }
        }

        // 4. Attempting to approve existing seeded REC-MSH-001 (which ships from SMN and THR) must be REJECTED with 422.
        Recommendation rec = recommendationRepository.findByRecommendationCode("REC-MSH-001").orElseThrow();
        MvcResult approveRes = mockMvc.perform(post("/api/v1/approvals/" + rec.getId() + "/approve")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + rec.getVersion() + ",\"comment\":\"Attempt blocked approval\"}"))
                .andReturn();
        assertEquals(422, approveRes.getResponse().getStatus(),
                "POLICY VIOLATION: Expected HTTP 422 when approving transfer from blocked warehouses, got "
                        + approveRes.getResponse().getStatus());
        JsonNode err = objectMapper.readTree(approveRes.getResponse().getContentAsString());
        assertEquals("WAREHOUSE_OUTBOUND_BLOCKED", err.get("code").asText());
    }
}
