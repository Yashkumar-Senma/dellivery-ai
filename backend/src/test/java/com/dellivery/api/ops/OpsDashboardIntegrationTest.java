package com.dellivery.api.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dellivery.agent.ConversationIntentClassifier;
import com.dellivery.evaluation.EvaluationCredentialService;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.ConversationMessageEntity;
import com.dellivery.persistence.ConversationMessageRepository;
import com.dellivery.persistence.TenantRepository;
import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.NdrEventDto;
import com.dellivery.tms.dto.NdrPage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "dellivery.eval.enabled=true",
        "dellivery.ops.enabled=true",
        "dellivery.reminder.enabled=false",
        "dellivery.eval.encryption-key=test-only-evaluation-encryption-key-at-least-32-bytes"
})
@AutoConfigureMockMvc
class OpsDashboardIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EvaluationCredentialService credentialService;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private ConversationMessageRepository messageRepository;
    @Autowired private TenantRepository tenantRepository;

    @MockitoBean private TmsClient tmsClient;
    @MockitoBean private ConversationIntentClassifier intentClassifier;

    private String apiKey;
    private String tenantId;
    private String awb;
    private UUID conversationId;
    private UUID caseId;

    @BeforeEach
    void setup() throws Exception {

        apiKey = "mock-ops-key-" + UUID.randomUUID();
        tenantId = credentialService.tenantIdFor(apiKey);
        awb = "ops-awb-" + UUID.randomUUID();

        conversationId = createConversation(apiKey, awb);

        caseId = conversationRepository
                .findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow()
                .getNdrCaseId();
    }

    private UUID createConversation(
            String key, String shipmentAwb) throws Exception {

        NdrEventDto event = new NdrEventDto(
                "ops-ndr-" + UUID.randomUUID(),
                shipmentAwb,
                "Operations Test Brand",
                "CUSTOMER_UNAVAILABLE",
                "Customer unavailable",
                1,
                OffsetDateTime.now(),
                "cod",
                new BigDecimal("399.00"),
                objectMapper.createObjectNode()
                        .put("name", "Test Customer"),
                objectMapper.createObjectNode()
                        .put("city", "Mumbai"),
                objectMapper.createArrayNode()
        );

        when(tmsClient.getNdrPage(
                "open", 1, 50, shipmentAwb, key))
                .thenReturn(new NdrPage(
                        List.of(event), 1, 50, 1L, null));

        String body = objectMapper.writeValueAsString(
                Map.of(
                        "awb", shipmentAwb,
                        "tms_api_key", key
                ));

        String response = mockMvc.perform(
                        post("/api/eval/conversations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return UUID.fromString(
                objectMapper.readTree(response)
                        .path("conversation_id").asText());
    }

    private String bearer() {
        return "Bearer " + apiKey;
    }

    @Test
    void returnsTenantSummary() throws Exception {

        mockMvc.perform(get("/api/ops/summary")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNdrCases").value(1))
                .andExpect(jsonPath("$.totalShipments").value(1))
                .andExpect(jsonPath("$.totalConversations").value(1))
                .andExpect(jsonPath("$.openConversations").value(1))
                .andExpect(jsonPath("$.humanTakeovers").value(0));
    }

    @Test
    void returnsPaginatedCases() throws Exception {

        mockMvc.perform(get("/api/ops/cases")
                        .header("Authorization", bearer())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.cases.length()").value(1))
                .andExpect(jsonPath("$.cases[0].shipmentStatus").value("NDR"))
                .andExpect(jsonPath("$.cases[0].awb").value(awb))
                .andExpect(jsonPath("$.cases[0].caseId")
                        .value(caseId.toString()));
    }

    @Test
    void filtersCasesByReasonCode() throws Exception {

        mockMvc.perform(get("/api/ops/cases")
                        .header("Authorization", bearer())
                        .param("reasonCode", "CUSTOMER_UNAVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/ops/cases")
                        .header("Authorization", bearer())
                        .param("reasonCode", "UNKNOWN_REASON"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void rejectsInvalidPagination() throws Exception {

        mockMvc.perform(get("/api/ops/cases")
                        .header("Authorization", bearer())
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/ops/cases")
                        .header("Authorization", bearer())
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsCaseDetailsWithoutRawCustomerData() throws Exception {

        mockMvc.perform(get("/api/ops/cases/{id}", caseId)
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shipmentStatus").value("NDR"))
                .andExpect(jsonPath("$.awb").value(awb))
                .andExpect(jsonPath("$.conversationId")
                        .value(conversationId.toString()))
                .andExpect(jsonPath("$.customerData").doesNotExist())
                .andExpect(jsonPath("$.addressData").doesNotExist())
                .andExpect(jsonPath("$.tmsCredentialCiphertext")
                        .doesNotExist());
    }

    @Test
    void returnsShipmentTimeline() throws Exception {

        mockMvc.perform(
                        get("/api/ops/cases/{id}/timeline", caseId)
                                .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void returnsAnalyticsBreakdowns() throws Exception {

        mockMvc.perform(get("/api/ops/analytics")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$.reasonBreakdown.CUSTOMER_UNAVAILABLE")
                        .value(1))
                .andExpect(jsonPath("$.workflowBreakdown.ACTIVE")
                        .value(1))
                .andExpect(jsonPath("$.languageBreakdown").isMap())
                .andExpect(jsonPath("$.eventBreakdown").isMap());
    }

    @Test
    void returnsConversationHistory() throws Exception {

        mockMvc.perform(
                        get("/api/ops/conversations/{id}", conversationId)
                                .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId")
                        .value(conversationId.toString()))
                .andExpect(jsonPath("$.humanTakeover").value(false))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].role")
                        .value("ASSISTANT"))
                .andExpect(jsonPath("$.tmsCredentialCiphertext")
                        .doesNotExist());
    }

    @Test
    void masksSensitiveConversationContent() throws Exception {

        messageRepository.save(new ConversationMessageEntity(
                tenantId,
                conversationId,
                "pii-test-" + UUID.randomUUID(),
                "USER",
                "Call me on 9876543210 or test@example.com",
                null,
                Instant.now()
        ));

        String response = mockMvc.perform(
                        get("/api/ops/conversations/{id}", conversationId)
                                .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(response)
                .doesNotContain("9876543210")
                .doesNotContain("test@example.com")
                .doesNotContain(apiKey);
    }

    @Test
    void rejectsMissingAuthorization() throws Exception {

        mockMvc.perform(get("/api/ops/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsUnknownCredentials() throws Exception {

        mockMvc.perform(get("/api/ops/summary")
                        .header("Authorization", "Bearer unknown-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInactiveTenant() throws Exception {

        var tenant = tenantRepository.findById(tenantId)
                .orElseThrow();

        tenant.setActive(false);
        tenantRepository.save(tenant);

        mockMvc.perform(get("/api/ops/summary")
                        .header("Authorization", bearer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void isolatesTenantSummaryAndCaseList() throws Exception {

        String otherKey = "other-ops-key-" + UUID.randomUUID();

        createConversation(
                otherKey,
                "other-awb-" + UUID.randomUUID());

        mockMvc.perform(get("/api/ops/summary")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNdrCases").value(1));

        mockMvc.perform(get("/api/ops/cases")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.cases[0].shipmentStatus").value("NDR"))
                .andExpect(jsonPath("$.cases[0].awb").value(awb));
    }

    @Test
    void preventsCrossTenantResourceAccess() throws Exception {

        String otherKey = "other-ops-key-" + UUID.randomUUID();

        createConversation(
                otherKey,
                "other-awb-" + UUID.randomUUID());

        String otherBearer = "Bearer " + otherKey;

        mockMvc.perform(get("/api/ops/cases/{id}", caseId)
                        .header("Authorization", otherBearer))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/api/ops/cases/{id}/timeline", caseId)
                                .header("Authorization", otherBearer))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/api/ops/conversations/{id}", conversationId)
                                .header("Authorization", otherBearer))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        post("/api/ops/conversations/{id}/takeover",
                                conversationId)
                                .header("Authorization", otherBearer))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        post("/api/ops/conversations/{id}/release",
                                conversationId)
                                .header("Authorization", otherBearer))
                .andExpect(status().isNotFound());

        assertThat(conversationRepository
                .findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow()
                .isHumanTakeover()).isFalse();
    }

    @Test
    void activatesAndReleasesHumanTakeover() throws Exception {

        mockMvc.perform(
                        post("/api/ops/conversations/{id}/takeover",
                                conversationId)
                                .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.humanTakeover").value(true));

        mockMvc.perform(get("/api/ops/summary")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.humanTakeovers").value(1));

        mockMvc.perform(
                        post("/api/ops/conversations/{id}/release",
                                conversationId)
                                .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.humanTakeover").value(false));

        mockMvc.perform(get("/api/ops/summary")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.humanTakeovers").value(0));
    }

    @Test
    void rejectsUnknownCaseAndConversation() throws Exception {

        UUID unknownId = UUID.randomUUID();

        mockMvc.perform(get("/api/ops/cases/{id}", unknownId)
                        .header("Authorization", bearer()))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/api/ops/conversations/{id}", unknownId)
                                .header("Authorization", bearer()))
                .andExpect(status().isNotFound());
    }
}