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

@SpringBootTest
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
}
