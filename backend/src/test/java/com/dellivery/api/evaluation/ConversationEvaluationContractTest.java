package com.dellivery.api.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dellivery.agent.ClassifiedIntent;
import com.dellivery.agent.ConversationIntent;
import com.dellivery.agent.ConversationIntentClassifier;
import com.dellivery.evaluation.EvaluationCredentialService;
import com.dellivery.persistence.ConversationMessageRepository;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.NdrCaseRepository;
import com.dellivery.persistence.PersistentIdempotencyKeyEntity;
import com.dellivery.persistence.PersistentIdempotencyKeyRepository;
import com.dellivery.persistence.ShipmentRepository;
import com.dellivery.persistence.TenantRepository;
import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.AttemptSlot;
import com.dellivery.tms.dto.NdrEventDto;
import com.dellivery.tms.dto.NdrPage;
import com.dellivery.tms.dto.ReattemptRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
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
        "dellivery.eval.encryption-key=test-only-evaluation-encryption-key-at-least-32-bytes"
})
@AutoConfigureMockMvc
class ConversationEvaluationContractTest {

    private static final String API_KEY = "mock-evaluator-tms-key-never-a-real-secret";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EvaluationCredentialService credentialService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ShipmentRepository shipmentRepository;
    @Autowired private NdrCaseRepository ndrCaseRepository;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private ConversationMessageRepository messageRepository;
    @Autowired private PersistentIdempotencyKeyRepository idempotencyRepository;

    @MockitoBean private TmsClient tmsClient;
    @MockitoBean private ConversationIntentClassifier intentClassifier;

    private String awb;
    private String ndrId;
    private String tenantId;

    @BeforeEach
    void setupMockTmsLookup() {
        awb = "eval-awb-" + UUID.randomUUID();
        ndrId = "eval-ndr-" + UUID.randomUUID();
        tenantId = credentialService.tenantIdFor(API_KEY);
        NdrEventDto ndrEvent = new NdrEventDto(ndrId, awb, "Evaluation Brand",
                "CUSTOMER_UNAVAILABLE", "delivery not completed", 1,
                OffsetDateTime.parse("2026-12-20T10:00:00Z"), "cod", new BigDecimal("25.00"),
                objectMapper.createObjectNode().put("name", "Evaluation Customer"),
                objectMapper.createObjectNode().put("city", "Pune"), objectMapper.createArrayNode());
        when(tmsClient.getNdrPage("open", 1, 50, awb, API_KEY))
                .thenReturn(new NdrPage(List.of(ndrEvent), 1, 50, 1L, null));
    }

    @Test
    void startAcceptsExactRequestAndReturnsOnlyPersistedConversationIdAndOpeningText() throws Exception {
        String request = objectMapper.writeValueAsString(java.util.Map.of("awb", awb, "tms_api_key", API_KEY));

        String responseText = mockMvc.perform(post("/api/eval/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation_id").isString())
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value(
                        "Hello! I can help arrange another delivery attempt. Would you like to choose a date and delivery slot?"))
                .andReturn().getResponse().getContentAsString();

        JsonNode response = objectMapper.readTree(responseText);
        assertThat(fieldNames(response)).containsExactlyInAnyOrder("conversation_id", "messages");
        assertThat(fieldNames(response.path("messages").get(0))).containsExactly("text");
        UUID conversationId = UUID.fromString(response.path("conversation_id").asText());
        var conversation = conversationRepository.findByTenantIdAndId(tenantId, conversationId).orElseThrow();
        assertThat(conversation.getNdrCaseId()).isNotNull();
        assertThat(credentialService.decrypt(conversation.getTmsCredentialCiphertext())).isEqualTo(API_KEY);
        assertThat(conversation.getTmsCredentialCiphertext()).doesNotContain(API_KEY);
        assertThat(tenantRepository.findById(tenantId)).isPresent();
        assertThat(shipmentRepository.findByTenantIdAndAwb(tenantId, awb)).isPresent();
        assertThat(ndrCaseRepository.findByTenantIdAndNdrId(tenantId, ndrId)).isPresent();
        assertThat(messageRepository.findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                tenantId, conversationId)).hasSize(1);
        verify(tmsClient).getNdrPage("open", 1, 50, awb, API_KEY);
        long shipmentsBeforeRestart = shipmentRepository.countByTenantId(tenantId);
        long ndrCasesBeforeRestart = ndrCaseRepository.countByTenantId(tenantId);

        JsonNode repeatedStart = objectMapper.readTree(mockMvc.perform(post("/api/eval/conversations")
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(repeatedStart.path("conversation_id").asText()).isEqualTo(conversationId.toString());
        assertThat(messageRepository.findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                tenantId, conversationId)).hasSize(1);
        assertThat(shipmentRepository.countByTenantId(tenantId)).isEqualTo(shipmentsBeforeRestart);
        assertThat(ndrCaseRepository.countByTenantId(tenantId)).isEqualTo(ndrCasesBeforeRestart);
    }

    @Test
    void exactTextContractUsesPersistedCredentialsAndWaitsForIdempotentTmsWrite() throws Exception {
        String startBody = objectMapper.writeValueAsString(java.util.Map.of("awb", awb, "tms_api_key", API_KEY));
        JsonNode startResponse = objectMapper.readTree(mockMvc.perform(post("/api/eval/conversations")
                        .contentType(MediaType.APPLICATION_JSON).content(startBody))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        UUID conversationId = UUID.fromString(startResponse.path("conversation_id").asText());
        LocalDate date = LocalDate.now().plusDays(2);
        when(intentClassifier.classify("Please try delivery again"))
                .thenReturn(new ClassifiedIntent(ConversationIntent.REATTEMPT, date, "afternoon"));

        String firstMessage = objectMapper.writeValueAsString(java.util.Map.of("text", "Please try delivery again"));
        String firstResponseText = mockMvc.perform(post("/api/eval/conversations/{id}/messages", conversationId)
                        .contentType(MediaType.APPLICATION_JSON).content(firstMessage))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value(org.hamcrest.Matchers.containsString("Please confirm")))
                .andReturn().getResponse().getContentAsString();
        assertThat(fieldNames(objectMapper.readTree(firstResponseText))).containsExactly("messages");
        assertThat(fieldNames(objectMapper.readTree(firstResponseText).path("messages").get(0)))
                .containsExactly("text");
        verify(tmsClient, times(0)).reattempt(any(), any(), any(), any());

        String confirmBody = objectMapper.writeValueAsString(java.util.Map.of("text", "yes"));
        String confirmationResponse = mockMvc.perform(post("/api/eval/conversations/{id}/messages", conversationId)
                        .contentType(MediaType.APPLICATION_JSON).content(confirmBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value(
                        org.hamcrest.Matchers.containsString("scheduled")))
                .andReturn().getResponse().getContentAsString();
        assertThat(fieldNames(objectMapper.readTree(confirmationResponse))).containsExactly("messages");
        assertThat(fieldNames(objectMapper.readTree(confirmationResponse).path("messages").get(0)))
                .containsExactly("text");

        String stableKey = "conversation-" + conversationId + "-reattempt-v1";
        verify(tmsClient, times(1)).reattempt(eq(awb), eq(new ReattemptRequest(
                date, AttemptSlot.AFTERNOON, "Customer confirmed via Dellivery AI")), eq(stableKey), eq(API_KEY));
        assertThat(idempotencyRepository.findByTenantIdAndIdempotencyKey(tenantId, stableKey).orElseThrow().getState())
                .isEqualTo(PersistentIdempotencyKeyEntity.State.SUCCEEDED);

        // A repeated confirmation gets a response only after the completed state is loaded; no second write occurs.
        mockMvc.perform(post("/api/eval/conversations/{id}/messages", conversationId)
                        .contentType(MediaType.APPLICATION_JSON).content(confirmBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(1));
        verify(tmsClient, times(1)).reattempt(any(), any(), any(), any());
    }

    @Test
    void rejectsExtraRequestFieldsSoTenantAndMessageIdsAreNeverEvaluatorSupplied() throws Exception {
        String body = "{\"awb\":\"" + awb + "\",\"tms_api_key\":\"" + API_KEY
                + "\",\"tenantId\":\"attacker-tenant\"}";
        mockMvc.perform(post("/api/eval/conversations")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verify(tmsClient, times(0)).getNdrPage(any(), anyInt(), anyInt(), any(), any());
    }

    private List<String> fieldNames(JsonNode node) {
        var names = new java.util.ArrayList<String>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
