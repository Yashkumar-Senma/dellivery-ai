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

    @Autowired
    private com.dellivery.customer.CustomerChatService customerChatService;

    @Autowired
    private com.dellivery.persistence.CustomerChatSessionRepository customerSessionRepository;

    private String createCustomerToken() {
        return customerChatService.createSession(
                tenantId,
                conversationId,
                apiKey
        ).token();
    }

    @Test
    void customerSessionUsesHashedToken() {

        String token = createCustomerToken();

        assertThat(token).hasSize(43);

        String hash =
                com.dellivery.customer.CustomerChatToken.hash(token);

        var session = customerSessionRepository
                .findByTokenHash(hash)
                .orElseThrow();

        assertThat(session.getTokenHash())
                .hasSize(64)
                .isNotEqualTo(token);

        assertThat(session.getTenantId())
                .isEqualTo(tenantId);

        assertThat(session.getConversationId())
                .isEqualTo(conversationId);
    }

    @Test
    void customerCanReadOpeningWithoutOperatorKey() {

        String token = createCustomerToken();

        var chat = customerChatService.getChat(token);

        assertThat(chat.messages()).isNotEmpty();

        assertThat(chat.messages().get(0).role())
                .isEqualTo("ASSISTANT");
    }

    @Test
    void customerResponseDoesNotExposeInternalCredentials()
            throws Exception {

        String token = createCustomerToken();

        String response = objectMapper.writeValueAsString(
                customerChatService.getChat(token));

        assertThat(response)
                .doesNotContain(apiKey)
                .doesNotContain(token)
                .doesNotContain(tenantId)
                .doesNotContain(conversationId.toString());

        assertThat(objectMapper.readTree(response)
                .has("conversationId")).isFalse();
    }

    @Test
    void customerRejectsInvalidToken() {

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.getChat("invalid-token"))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class)
                .satisfies(error -> {
                    var exception =
                            (org.springframework.web.server.ResponseStatusException) error;

                    assertThat(exception.getStatusCode().value())
                            .isEqualTo(401);
                });
    }

    @Test
    void customerRejectsUnknownWellFormedToken() {

        String unknown =
                com.dellivery.customer.CustomerChatToken.generate();

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.getChat(unknown))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void customerRejectsExpiredSession() {

        String token =
                com.dellivery.customer.CustomerChatToken.generate();

        Instant now = Instant.now();

        customerSessionRepository.save(
                new com.dellivery.persistence.CustomerChatSessionEntity(
                        tenantId,
                        conversationId,
                        com.dellivery.customer.CustomerChatToken.hash(token),
                        now.minusSeconds(3600),
                        now.minusSeconds(1)));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.getChat(token))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void regeneratingCustomerLinkInvalidatesPreviousToken() {

        String first = createCustomerToken();
        String second = createCustomerToken();

        assertThat(first).isNotEqualTo(second);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.getChat(first))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class);

        assertThat(customerChatService.getChat(second)
                .messages()).isNotEmpty();
    }

    @Test
    void revokingCustomerLinkBlocksReadingAndSending() {

        String token = createCustomerToken();

        customerChatService.revokeSessions(
                tenantId, conversationId);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.getChat(token))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.sendMessage(
                        token, "revoked-test", "hello"))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void customerMessageRetryDoesNotDuplicateHistory() {

        String token = createCustomerToken();

        customerChatService.sendMessage(
                token,
                "duplicate-test",
                "I want to speak to a human agent.");

        var first = customerChatService.getChat(token);

        customerChatService.sendMessage(
                token,
                "duplicate-test",
                "I want to speak to a human agent.");

        var second = customerChatService.getChat(token);

        assertThat(second.messages())
                .hasSameSizeAs(first.messages());

        assertThat(second.humanTakeover()).isTrue();
    }

    @Test
    void customerRejectsBlankMessage() {

        String token = createCustomerToken();

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.sendMessage(
                        token, "blank-test", "   "))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class)
                .satisfies(error -> {
                    var exception =
                            (org.springframework.web.server.ResponseStatusException) error;

                    assertThat(exception.getStatusCode().value())
                            .isEqualTo(400);
                });
    }

    @Test
    void customerSessionCannotBeCreatedForAnotherTenant()
            throws Exception {

        String otherKey =
                "customer-other-key-" + UUID.randomUUID();

        createConversation(
                otherKey,
                "customer-other-awb-" + UUID.randomUUID());

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.createSession(
                        tenantId,
                        conversationId,
                        otherKey))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class)
                .satisfies(error -> {
                    var exception =
                            (org.springframework.web.server.ResponseStatusException) error;

                    assertThat(exception.getStatusCode().value())
                            .isEqualTo(403);
                });
    }

    @Test
    void customerMessageLimitIsEnforcedByService() {

        String token = createCustomerToken();

        customerChatService.sendMessage(
                token,
                "limit-0",
                "I want to speak to a human agent.");

        for (int i = 1; i < 10; i++) {
            customerChatService.sendMessage(
                    token,
                    "limit-" + i,
                    "Hello");
        }

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> customerChatService.sendMessage(
                        token, "limit-10", "Hello"))
                .isInstanceOf(
                        org.springframework.web.server.ResponseStatusException.class)
                .satisfies(error -> {
                    var exception =
                            (org.springframework.web.server.ResponseStatusException) error;

                    assertThat(exception.getStatusCode().value())
                            .isEqualTo(429);
                });
    }

    @Test
    void customerMessageAppearsBeforeAssistantReply() {

        Instant timestamp = Instant.now().plusSeconds(10);

        messageRepository.save(new ConversationMessageEntity(
                tenantId,
                conversationId,
                "ordering-turn-1",
                "ASSISTANT",
                "Please confirm your delivery request.",
                "CONFIRMATION",
                timestamp));

        messageRepository.save(new ConversationMessageEntity(
                tenantId,
                conversationId,
                "ordering-turn-1",
                "USER",
                "Please deliver tomorrow.",
                null,
                timestamp));

        var messages = messageRepository
                .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                        tenantId, conversationId)
                .stream()
                .filter(message ->
                        "ordering-turn-1".equals(message.getMessageId()))
                .toList();

        assertThat(messages)
                .extracting(ConversationMessageEntity::getRole)
                .containsExactly("USER", "ASSISTANT");
    }

    @Test
    void multipleConversationTurnsRemainCorrectlyOrdered() {

        Instant firstTime = Instant.now().plusSeconds(10);
        Instant secondTime = firstTime.plusSeconds(1);

        messageRepository.save(new ConversationMessageEntity(
                tenantId, conversationId,
                "ordering-turn-z", "ASSISTANT",
                "Please confirm.", "CONFIRMATION", firstTime));

        messageRepository.save(new ConversationMessageEntity(
                tenantId, conversationId,
                "ordering-turn-z", "USER",
                "Deliver tomorrow.", null, firstTime));

        messageRepository.save(new ConversationMessageEntity(
                tenantId, conversationId,
                "ordering-turn-a", "ASSISTANT",
                "Request received.", "TEST_REPLY", secondTime));

        messageRepository.save(new ConversationMessageEntity(
                tenantId, conversationId,
                "ordering-turn-a", "USER",
                "Yes", null, secondTime));

        var messages = messageRepository
                .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                        tenantId, conversationId)
                .stream()
                .filter(message ->
                        message.getMessageId().startsWith("ordering-turn-"))
                .toList();

        assertThat(messages)
                .extracting(message ->
                        message.getMessageId() + ":" + message.getRole())
                .containsExactly(
                        "ordering-turn-z:USER",
                        "ordering-turn-z:ASSISTANT",
                        "ordering-turn-a:USER",
                        "ordering-turn-a:ASSISTANT");
    }

    @Test
    void customerAndOperationsViewsUseSameMessageOrdering()
            throws Exception {

        String token = createCustomerToken();
        Instant timestamp = Instant.now().plusSeconds(10);

        messageRepository.save(new ConversationMessageEntity(
                tenantId, conversationId,
                "ordering-api-test", "ASSISTANT",
                "Please confirm.", "CONFIRMATION", timestamp));

        messageRepository.save(new ConversationMessageEntity(
                tenantId, conversationId,
                "ordering-api-test", "USER",
                "Deliver tomorrow.", null, timestamp));

        var customerMessages = customerChatService.getChat(token)
                .messages()
                .stream()
                .filter(message ->
                        "ordering-api-test".equals(message.messageId()))
                .map(message -> message.role())
                .toList();

        String response = mockMvc.perform(
                        get("/api/ops/conversations/" + conversationId)
                                .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode messages = objectMapper.readTree(response)
                .path("messages");

        List<String> operationsRoles = new java.util.ArrayList<>();

        for (JsonNode message : messages) {
            if ("ordering-api-test".equals(
                    message.path("messageId").asText())) {

                operationsRoles.add(
                        message.path("role").asText());
            }
        }

        assertThat(customerMessages)
                .containsExactly("USER", "ASSISTANT");

        assertThat(operationsRoles)
                .containsExactlyElementsOf(customerMessages);
    }

    @Test
    void duplicateCustomerMessagePreservesOrderedHistory() {

        String token = createCustomerToken();

        customerChatService.sendMessage(
                token,
                "ordering-retry-test",
                "I want to speak to a human agent.");

        var beforeRetry = customerChatService.getChat(token);

        customerChatService.sendMessage(
                token,
                "ordering-retry-test",
                "I want to speak to a human agent.");

        var afterRetry = customerChatService.getChat(token);

        assertThat(afterRetry.messages())
                .containsExactlyElementsOf(beforeRetry.messages());

        assertThat(afterRetry.messages()
                .stream()
                .filter(message ->
                        "customer-ordering-retry-test"
                                .equals(message.messageId()))
                .map(message -> message.role())
                .toList())
                .containsExactly("USER", "ASSISTANT");

        assertThat(afterRetry.humanTakeover()).isTrue();
    }

}