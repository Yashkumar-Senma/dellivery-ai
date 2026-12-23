package com.dellivery.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dellivery.persistence.ConversationMessageRepository;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.NdrCaseRepository;
import com.dellivery.persistence.NdrIngestionService;
import com.dellivery.persistence.PersistentIdempotencyKeyRepository;
import com.dellivery.persistence.PersistentIdempotencyKeyEntity;
import com.dellivery.persistence.ShipmentRepository;
import com.dellivery.persistence.ShipmentTimelineRepository;
import com.dellivery.persistence.TenantService;
import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.AttemptSlot;
import com.dellivery.tms.dto.NdrEventDto;
import com.dellivery.tms.dto.NdrPage;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "dellivery.customer.identity-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "dellivery.reminder.enabled=false"
})
@ActiveProfiles("local")
class ConversationAgentIntegrationTest {

    @Autowired private TenantService tenantService;
    @Autowired private NdrIngestionService ingestionService;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private ConversationMessageRepository messageRepository;
    @Autowired private NdrCaseRepository ndrCaseRepository;
    @Autowired private ShipmentRepository shipmentRepository;
    @Autowired private ShipmentTimelineRepository timelineRepository;
    @Autowired private PersistentIdempotencyKeyRepository idempotencyRepository;
    @Autowired private ConversationAgentService agentService;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private TmsClient tmsClient;
    @MockitoBean private ConversationIntentClassifier intentClassifier;

    private String tenantId;
    private String awb;
    private UUID conversationId;

    @BeforeEach
    void initializeNdrAndConversation() {
        tenantId = "agent-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        awb = "awb-agent-" + UUID.randomUUID();
        tenantService.register(tenantId, "Conversation test tenant");
        NdrEventDto event = new NdrEventDto("ndr-" + UUID.randomUUID(), awb, "Test brand",
                "CUSTOMER_UNAVAILABLE", "no response", 1,
                OffsetDateTime.now(), "cod", new BigDecimal("20.00"),
                objectMapper.createObjectNode().put("name", "Test Customer"),
                objectMapper.createObjectNode().put("city", "Pune"), objectMapper.createArrayNode());
        doAnswer(invocation -> {
            Consumer<NdrPage> consumer = invocation.getArgument(3);
            consumer.accept(new NdrPage(List.of(event), 1, 50, 1L, null));
            return null;
        }).when(tmsClient).forEachNdrPage(eq("open"), anyInt(), isNull(),
                org.mockito.ArgumentMatchers.<Consumer<NdrPage>>any());
        ingestionService.ingestOpenNdr(tenantId);
        var ndrCase = ndrCaseRepository.findByTenantIdAndNdrId(tenantId, event.ndrId()).orElseThrow();
        conversationId = conversationRepository.findAllByTenantId(tenantId).getFirst().getId();
        assertThat(ndrCase.getShipmentId()).isEqualTo(
                shipmentRepository.findByTenantIdAndAwb(tenantId, awb).orElseThrow().getId());
    }

    @Test
        void persistsHistoryCollectsDateAndSlotThenWritesOnlyAfterConfirmationOnce() throws Exception {
        LocalDate date = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(2);
        if (date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) date = date.plusDays(1);
        when(intentClassifier.classify("Please try delivery again")).thenReturn(
                new ClassifiedIntent(ConversationIntent.REATTEMPT, date, "afternoon"));

        ConversationMessageResponse first = agentService.handleMessage(conversationId,
                new ConversationMessageRequest(tenantId, "customer-message-1", "Please try delivery again"));

        assertThat(first.workflowStatus()).isEqualTo("AWAITING_CONFIRMATION");
        assertThat(first.assistantMessage()).contains(date.toString()).contains("afternoon");
        verify(tmsClient, times(0)).reattempt(any(), any(), any());

        ConversationMessageResponse confirmed = agentService.handleMessage(conversationId,
                new ConversationMessageRequest(tenantId, "customer-message-2", "Yes, please confirm"));
        assertThat(confirmed.workflowStatus()).isEqualTo("COMPLETED");
        assertThat(confirmed.action()).isEqualTo("REATTEMPT_SUBMITTED");

        var reattempt = new com.dellivery.tms.dto.ReattemptRequest(
                date, AttemptSlot.AFTERNOON, "Customer confirmed via Dellivery AI");
        verify(tmsClient, times(1)).reattempt(awb, reattempt, "conversation-" + conversationId + "-reattempt-v1");
        assertThat(messageRepository.findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                tenantId, conversationId)).hasSize(4);
        assertThat(timelineRepository.countByTenantIdAndShipmentId(tenantId,
                shipmentRepository.findByTenantIdAndAwb(tenantId, awb).orElseThrow().getId())).isEqualTo(2);
        assertThat(idempotencyRepository.findByTenantIdAndIdempotencyKey(
                tenantId, "conversation-" + conversationId + "-reattempt-v1").orElseThrow().getState())
                .isEqualTo(PersistentIdempotencyKeyEntity.State.SUCCEEDED);

        assertThat(agentService.getConversation(tenantId, conversationId).workflowStatus()).isEqualTo("COMPLETED");
    }

    @Test
        void validatesDateAndSlotAndNeverWritesWithoutConfirmation() throws Exception {
        when(intentClassifier.classify("Try again"))
                .thenReturn(new ClassifiedIntent(ConversationIntent.REATTEMPT,
                        LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(1), "night"));
        ConversationMessageResponse response = agentService.handleMessage(conversationId,
                new ConversationMessageRequest(tenantId, "date-invalid", "Try again"));
        assertThat(response.action()).isEqualTo("INVALID_DATE");
        assertThat(response.workflowStatus()).isEqualTo("AWAITING_DATE");
        verify(tmsClient, times(0)).reattempt(any(), any(), any());

        LocalDate validDate = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(3);
        if (validDate.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) validDate = validDate.minusDays(1);
        when(intentClassifier.classify("Tomorrow afternoon"))
                .thenReturn(new ClassifiedIntent(ConversationIntent.REATTEMPT, validDate, "night"));
        response = agentService.handleMessage(conversationId,
                new ConversationMessageRequest(tenantId, "slot-invalid", "Tomorrow afternoon"));
        assertThat(response.action()).isEqualTo("AWAITING_SLOT");
        assertThat(response.assistantMessage()).contains("morning, afternoon, or evening");
        verify(tmsClient, times(0)).reattempt(any(), any(), any());
    }

    @Test
    void stopClosesConversationAndWritesOptOutWithoutCallingBedrockOrReattempt() {
        ConversationMessageResponse response = agentService.handleMessage(conversationId,
                new ConversationMessageRequest(tenantId, "stop-message", "STOP"));
        assertThat(response.action()).isEqualTo("STOP");
        assertThat(conversationRepository.findByTenantIdAndId(tenantId, conversationId).orElseThrow().getState())
                .isEqualTo("CLOSED");
        verify(intentClassifier, times(0)).classify(any());
        verify(tmsClient, times(0)).reattempt(any(), any(), any());
        var shipment = shipmentRepository.findByTenantIdAndAwb(tenantId, awb).orElseThrow();
        assertThat(shipment.getOptedOut()).isTrue();
        verify(tmsClient).optOut(awb, "shipment-" + shipment.getId() + "-opt-out-v1");
    }

    @Test
    void replayingSameMessageIdReturnsStoredAssistantReplyWithoutReprocessing() {
        LocalDate date = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(4);
        when(intentClassifier.classify("Please reattempt"))
                .thenReturn(new ClassifiedIntent(ConversationIntent.REATTEMPT, date, "morning"));
        ConversationMessageRequest request = new ConversationMessageRequest(tenantId, "stable-message-1", "Please reattempt");

        ConversationMessageResponse first = agentService.handleMessage(conversationId, request);
        ConversationMessageResponse replay = agentService.handleMessage(conversationId, request);

        assertThat(replay.replayed()).isTrue();
        assertThat(replay.assistantMessage()).isEqualTo(first.assistantMessage());
        verify(intentClassifier, times(1)).classify("Please reattempt");
    }

        @Test
        void conversationHistoryIsTenantScoped() {
                String otherTenant = "other-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
                tenantService.register(otherTenant, "Other tenant");

                assertThatThrownBy(() -> agentService.getConversation(otherTenant, conversationId))
                                .isInstanceOf(ConversationNotFoundException.class);
        }

    @Test
    void sendsOnlyOneReminder() {
        agentService.initializeOpeningMessage(
                tenantId, conversationId);

        var cutoff = java.time.Instant.now().plusSeconds(5);

        assertThat(agentService.sendReminder(
                tenantId, conversationId, cutoff)).isTrue();

        assertThat(agentService.sendReminder(
                tenantId, conversationId, cutoff)).isFalse();

        var conversation = conversationRepository
                .findById(conversationId).orElseThrow();

        assertThat(conversation.getReminderSentAt()).isNotNull();

        assertThat(messageRepository
                .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                        tenantId, conversationId)).hasSize(2);

        verify(intentClassifier, times(0)).classify(any());
    }

    @Test
    void doesNotSendReminderBeforeWaitingPeriod() {
        agentService.initializeOpeningMessage(
                tenantId, conversationId);

        assertThat(agentService.sendReminder(
                tenantId, conversationId,
                java.time.Instant.now().minusSeconds(7200)))
                .isFalse();
    }

    @Test
    void doesNotSendReminderWithoutOpeningMessage() {
        assertThat(agentService.sendReminder(
                tenantId, conversationId,
                java.time.Instant.now().plusSeconds(5)))
                .isFalse();
    }

    @Test
    void customerResponsePreventsReminder() {
        agentService.initializeOpeningMessage(
                tenantId, conversationId);

        agentService.handleMessage(conversationId,
                new ConversationMessageRequest(
                        tenantId, "customer-replied", "Hello"));

        assertThat(agentService.sendReminder(
                tenantId, conversationId,
                java.time.Instant.now().plusSeconds(5)))
                .isFalse();
    }

    @Test
    void humanTakeoverSuspendsAutomatedReplies() {
        var response = agentService.handleMessage(
                conversationId,
                new ConversationMessageRequest(
                        tenantId, "human-request", "human agent"));

        assertThat(response.action())
                .isEqualTo("HUMAN_TAKEOVER");

        assertThat(conversationRepository
                .findById(conversationId).orElseThrow()
                .isHumanTakeover()).isTrue();

        var next = agentService.handleMessage(
                conversationId,
                new ConversationMessageRequest(
                        tenantId, "human-followup",
                        "Please deliver tomorrow"));

        assertThat(next.assistantMessage()).isEmpty();

        verify(intentClassifier, times(0)).classify(any());
        verify(tmsClient, times(0)).reattempt(any(), any(), any());
    }

    @Test
    void humanTakeoverPreventsReminder() {
        agentService.initializeOpeningMessage(
                tenantId, conversationId);

        agentService.activateHumanTakeover(
                tenantId, conversationId);

        assertThat(agentService.sendReminder(
                tenantId, conversationId,
                java.time.Instant.now().plusSeconds(5)))
                .isFalse();
    }

    @Test
    void stopStillWorksDuringHumanTakeover() {
        agentService.activateHumanTakeover(
                tenantId, conversationId);

        var response = agentService.handleMessage(
                conversationId,
                new ConversationMessageRequest(
                        tenantId, "stop-during-human", "STOP"));

        assertThat(response.action()).isEqualTo("STOP");

        assertThat(shipmentRepository
                .findByTenantIdAndAwb(tenantId, awb)
                .orElseThrow().getOptedOut()).isTrue();

        assertThat(agentService.sendReminder(
                tenantId, conversationId,
                java.time.Instant.now().plusSeconds(5)))
                .isFalse();

        verify(intentClassifier, times(0)).classify(any());
    }

    @Test
    void releasingHumanTakeoverRestoresAiProcessing() {
        agentService.activateHumanTakeover(
                tenantId, conversationId);

        agentService.releaseHumanTakeover(
                tenantId, conversationId);

        assertThat(conversationRepository
                .findById(conversationId).orElseThrow()
                .isHumanTakeover()).isFalse();

        when(intentClassifier.classify("Hello again"))
                .thenReturn(ClassifiedIntent.other());

        agentService.handleMessage(conversationId,
                new ConversationMessageRequest(
                        tenantId, "after-release", "Hello again"));

        verify(intentClassifier).classify("Hello again");
    }

    private UUID createCustomerConversation(
            String targetTenant, String phone) {

        String newAwb = "awb-" + UUID.randomUUID();

        NdrEventDto event = new NdrEventDto(
                "ndr-" + UUID.randomUUID(),
                newAwb,
                "Test brand",
                "CUSTOMER_UNAVAILABLE",
                "no response",
                1,
                OffsetDateTime.now(),
                "cod",
                new BigDecimal("20.00"),
                objectMapper.createObjectNode()
                        .put("name", "Test Customer")
                        .put("phone", phone),
                objectMapper.createObjectNode()
                        .put("city", "Pune"),
                objectMapper.createArrayNode());

        doAnswer(invocation -> {
            Consumer<NdrPage> consumer =
                    invocation.getArgument(3);

            consumer.accept(new NdrPage(
                    List.of(event), 1, 50, 1L, null));

            return null;

        }).when(tmsClient).forEachNdrPage(
                eq("open"), anyInt(), isNull(),
                org.mockito.ArgumentMatchers
                        .<Consumer<NdrPage>>any());

        ingestionService.ingestOpenNdr(targetTenant);

        var ndr = ndrCaseRepository
                .findByTenantIdAndNdrId(
                        targetTenant, event.ndrId())
                .orElseThrow();

        return conversationRepository
                .findByTenantIdAndNdrCaseId(
                        targetTenant, ndr.getId())
                .orElseThrow()
                .getId();
    }

    private void stopCustomer(UUID id) {
        var response = agentService.handleMessage(
                id,
                new ConversationMessageRequest(
                        tenantId,
                        "stop-" + UUID.randomUUID(),
                        "STOP"));

        assertThat(response.action()).isEqualTo("STOP");
    }

    @Test
    void customerOptOutSuppressesFutureShipmentOpening() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        stopCustomer(first);

        UUID second = createCustomerConversation(
                tenantId, "9876543210");

        assertThat(agentService.initializeOpeningMessage(
                tenantId, second)).isEmpty();

        assertThat(messageRepository
                .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                        tenantId, second)).isEmpty();

        verify(intentClassifier, times(0)).classify(any());
    }

    @Test
    void customerOptOutSuppressesExistingShipmentReminder() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        UUID second = createCustomerConversation(
                tenantId, "9876543210");

        assertThat(agentService.initializeOpeningMessage(
                tenantId, second)).isNotBlank();

        stopCustomer(first);

        assertThat(agentService.sendReminder(
                tenantId,
                second,
                java.time.Instant.now().plusSeconds(5)))
                .isFalse();

        assertThat(conversationRepository
                .findById(second).orElseThrow()
                .getReminderSentAt()).isNull();
    }

    @Test
    void customerOptOutPreventsAiOnAnotherShipment() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        UUID second = createCustomerConversation(
                tenantId, "9876543210");

        stopCustomer(first);

        var response = agentService.handleMessage(
                second,
                new ConversationMessageRequest(
                        tenantId,
                        "blocked-message",
                        "Please deliver tomorrow"));

        assertThat(response.action())
                .isEqualTo("CUSTOMER_OPTED_OUT");

        assertThat(response.assistantMessage()).isEmpty();

        verify(intentClassifier, times(0)).classify(any());
        verify(tmsClient, times(0))
                .reattempt(any(), any(), any());
    }

    @Test
    void repeatedMessagesRemainSuppressed() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        UUID second = createCustomerConversation(
                tenantId, "9876543210");

        stopCustomer(first);

        for (int i = 0; i < 3; i++) {

            var response = agentService.handleMessage(
                    second,
                    new ConversationMessageRequest(
                            tenantId,
                            "blocked-" + i,
                            "Hello"));

            assertThat(response.assistantMessage())
                    .isEmpty();
        }

        verify(intentClassifier, times(0)).classify(any());
    }

    @Test
    void customerOptOutDoesNotAffectDifferentCustomer() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        stopCustomer(first);

        UUID second = createCustomerConversation(
                tenantId, "9876543211");

        assertThat(agentService.initializeOpeningMessage(
                tenantId, second)).isNotBlank();
    }

    @Test
    void customerOptOutDoesNotCrossTenantBoundary() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        stopCustomer(first);

        String anotherTenant =
                "other-" + UUID.randomUUID();

        tenantService.register(
                anotherTenant, "Another tenant");

        UUID second = createCustomerConversation(
                anotherTenant, "9876543210");

        assertThat(agentService.initializeOpeningMessage(
                anotherTenant, second)).isNotBlank();
    }

    @Test
    void normalizedPhoneSuppressesAnotherShipment() {

        UUID first = createCustomerConversation(
                tenantId, "9876543210");

        stopCustomer(first);

        UUID second = createCustomerConversation(
                tenantId, "+91 98765-43210");

        assertThat(agentService.initializeOpeningMessage(
                tenantId, second)).isEmpty();
    }

    @Test
    void humanTakeoverSuppressesRepeatedOpening() {

        agentService.initializeOpeningMessage(
                tenantId, conversationId);

        agentService.activateHumanTakeover(
                tenantId, conversationId);

        assertThat(agentService.initializeOpeningMessage(
                tenantId, conversationId)).isEmpty();
    }
}
