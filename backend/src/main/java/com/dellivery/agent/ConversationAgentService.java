package com.dellivery.agent;

import com.dellivery.persistence.ConversationEntity;
import com.dellivery.persistence.ConversationMessageEntity;
import com.dellivery.persistence.ConversationMessageRepository;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.NdrCaseEntity;
import com.dellivery.persistence.NdrCaseRepository;
import com.dellivery.persistence.PersistentTmsActionService;
import com.dellivery.persistence.ShipmentEntity;
import com.dellivery.persistence.ShipmentRepository;
import com.dellivery.persistence.ShipmentTimelineEventEntity;
import com.dellivery.persistence.ShipmentTimelineRepository;
import com.dellivery.tms.dto.AttemptSlot;
import com.dellivery.tms.dto.ReattemptRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists turns and controls the single customer-confirmed reattempt workflow. */
@Service
public class ConversationAgentService {

    private static final String USER_ROLE = "USER";
    private static final String ASSISTANT_ROLE = "ASSISTANT";
    private static final int MAX_REATTEMPT_DAYS_AHEAD = 3;

    private final ConversationIntentClassifier intentClassifier;
    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final NdrCaseRepository ndrCaseRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShipmentTimelineRepository timelineRepository;
    private final PersistentTmsActionService tmsActionService;
        private final Clock clock = Clock.systemUTC();

    public ConversationAgentService(ConversationIntentClassifier intentClassifier,
            ConversationRepository conversationRepository, ConversationMessageRepository messageRepository,
            NdrCaseRepository ndrCaseRepository, ShipmentRepository shipmentRepository,
            ShipmentTimelineRepository timelineRepository, PersistentTmsActionService tmsActionService) {
        this.intentClassifier = intentClassifier;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.ndrCaseRepository = ndrCaseRepository;
        this.shipmentRepository = shipmentRepository;
        this.timelineRepository = timelineRepository;
        this.tmsActionService = tmsActionService;
    }

    @Transactional
    public ConversationMessageResponse handleMessage(UUID conversationId, ConversationMessageRequest request) {
        return handleMessage(conversationId, request, null);
    }

    @Transactional
    public ConversationMessageResponse handleMessage(
            UUID conversationId, ConversationMessageRequest request, String tmsApiKey) {
        ConversationEntity conversation = conversationRepository
                .findTenantConversationForUpdate(request.tenantId(), conversationId)
                .orElseThrow(ConversationNotFoundException::new);

        var priorAssistant = messageRepository
                .findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                        request.tenantId(), conversationId, request.messageId(), ASSISTANT_ROLE);
        if (priorAssistant.isPresent()) {
            return new ConversationMessageResponse(conversationId, conversation.getWorkflowStatus(),
                    priorAssistant.get().getContent(), priorAssistant.get().getIntent(), true);
        }

        Instant now = clock.instant();
        messageRepository.save(new ConversationMessageEntity(request.tenantId(), conversationId,
                request.messageId(), USER_ROLE, request.message(), null, now));

        if (isStopRequest(request.message())) {
            conversation.close(now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "STOP", "Understood. This conversation is closed. "
                    + "We will not continue this re-attempt request.", now);
        }
        if ("CLOSED".equals(conversation.getState())) {
            return saveReply(conversation, request, "CLOSED", "This conversation is closed. "
                    + "Contact support if you need further help.", now);
        }
        if ("COMPLETED".equals(conversation.getWorkflowStatus())) {
            return saveReply(conversation, request, "COMPLETED", "The re-attempt request has already been processed.", now);
        }

        ConversationIntent fastIntent = classifyFastResponse(request.message());
        ClassifiedIntent classified = fastIntent == null
                ? intentClassifier.classify(request.message())
                : new ClassifiedIntent(fastIntent, null, null);
                if (classified == null) {
                        classified = ClassifiedIntent.other();
                }

        if ("AWAITING_CONFIRMATION".equals(conversation.getWorkflowStatus())) {
            if (classified.intent() == ConversationIntent.CONFIRM) {
                                return confirmReattempt(conversation, request, tmsApiKey, now);
            }
            if (classified.intent() == ConversationIntent.REJECT) {
                conversation.setPendingAttempt(null, null, now);
                conversation.setWorkflowStatus("ACTIVE", now);
                conversationRepository.save(conversation);
                return saveReply(conversation, request, "REJECTED",
                        "No change was made. Tell me if you would like to try a different date or slot.", now);
            }
            return saveReply(conversation, request, "AWAITING_CONFIRMATION",
                    confirmationPrompt(conversation), now);
        }

        boolean continuingCollection = "AWAITING_DATE".equals(conversation.getWorkflowStatus())
                || "AWAITING_SLOT".equals(conversation.getWorkflowStatus());
        if (classified.intent() != ConversationIntent.REATTEMPT && !continuingCollection) {
            return saveReply(conversation, request, "ACTIVE",
                    "I can help arrange another delivery attempt. Would you like to schedule one?", now);
        }

        LocalDate requestedDate = classified.deliveryDate() != null
                ? classified.deliveryDate() : conversation.getPendingAttemptDate();
        String requestedSlot = validSlot(classified.slot())
                ? classified.slot().toLowerCase(Locale.ROOT) : conversation.getPendingAttemptSlot();

        if (requestedDate != null && !isValidDeliveryDate(requestedDate)) {
            conversation.setPendingAttempt(null, requestedSlot, now);
            conversation.setWorkflowStatus("AWAITING_DATE", now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "INVALID_DATE",
                    "Please choose a delivery date from today through the next 3 days, excluding Sundays.", now);
        }
        if (requestedDate == null) {
            conversation.setPendingAttempt(null, requestedSlot, now);
            conversation.setWorkflowStatus("AWAITING_DATE", now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "AWAITING_DATE",
                    "What date would work for another delivery attempt? Please choose within the next 3 days, excluding Sundays.", now);
        }
        if (requestedSlot == null) {
            conversation.setPendingAttempt(requestedDate, null, now);
            conversation.setWorkflowStatus("AWAITING_SLOT", now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "AWAITING_SLOT",
                    "Which delivery slot do you prefer: morning, afternoon, or evening?", now);
        }

        conversation.setPendingAttempt(requestedDate, requestedSlot, now);
        conversation.setWorkflowStatus("AWAITING_CONFIRMATION", now);
        conversationRepository.save(conversation);
        return saveReply(conversation, request, "AWAITING_CONFIRMATION",
                confirmationPrompt(conversation), now);
    }

    @Transactional
    public String initializeOpeningMessage(String tenantId, UUID conversationId) {
        ConversationEntity conversation = conversationRepository
                .findTenantConversationForUpdate(tenantId, conversationId)
                .orElseThrow(ConversationNotFoundException::new);
        String openingMessageId = "evaluation-opening-v1";
        var existing = messageRepository
                .findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                        tenantId, conversationId, openingMessageId, ASSISTANT_ROLE);
        if (existing.isPresent()) {
            return existing.get().getContent();
        }
        String openingText = "Hello! I can help arrange another delivery attempt. "
                + "Would you like to choose a date and delivery slot?";
        messageRepository.save(new ConversationMessageEntity(tenantId, conversationId,
                openingMessageId, ASSISTANT_ROLE, openingText, "OPENING", clock.instant()));
        return openingText;
    }

    @Transactional(readOnly = true)
    public ConversationView getConversation(String tenantId, UUID conversationId) {
        ConversationEntity conversation = conversationRepository.findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow(ConversationNotFoundException::new);
        List<ConversationView.MessageView> messages = messageRepository
                .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(tenantId, conversationId)
                .stream()
                .map(message -> new ConversationView.MessageView(message.getMessageId(), message.getRole(),
                        message.getContent(), message.getCreatedAt()))
                .toList();
        return new ConversationView(conversation.getId(), tenantId, conversation.getState(),
                conversation.getWorkflowStatus(), messages);
    }

    private ConversationMessageResponse confirmReattempt(ConversationEntity conversation,
            ConversationMessageRequest request, String tmsApiKey, Instant now) {
        LocalDate date = conversation.getPendingAttemptDate();
        String slot = conversation.getPendingAttemptSlot();
        if (date == null || !isValidDeliveryDate(date) || !validSlot(slot)) {
            conversation.setPendingAttempt(null, null, now);
            conversation.setWorkflowStatus("AWAITING_DATE", now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "AWAITING_DATE",
                    "I need a valid delivery date and slot before I can submit the request.", now);
        }

        NdrCaseEntity ndrCase = ndrCaseRepository.findByTenantIdAndId(
                conversation.getTenantId(), conversation.getNdrCaseId())
                .orElseThrow(ConversationNotFoundException::new);
        ShipmentEntity shipment = shipmentRepository.findByTenantIdAndId(
                conversation.getTenantId(), ndrCase.getShipmentId())
                .orElseThrow(ConversationNotFoundException::new);
        String stableKey = "conversation-" + conversation.getId() + "-reattempt-v1";
        ReattemptRequest reattempt = new ReattemptRequest(date, AttemptSlot.fromValue(slot),
                "Customer confirmed via Dellivery AI");
        boolean executed = tmsApiKey == null
                ? tmsActionService.reattempt(conversation.getTenantId(), shipment.getAwb(), reattempt, stableKey)
                : tmsActionService.reattempt(conversation.getTenantId(), shipment.getAwb(),
                        reattempt, stableKey, tmsApiKey);
        conversation.setWorkflowStatus("COMPLETED", now);
        conversationRepository.save(conversation);

        String eventKey = "conversation:" + conversation.getId() + ":reattempt:v1";
        if (!timelineRepository.existsByTenantIdAndShipmentIdAndEventKey(
                conversation.getTenantId(), shipment.getId(), eventKey)) {
            timelineRepository.save(new ShipmentTimelineEventEntity(conversation.getTenantId(), shipment.getId(),
                    eventKey, "REATTEMPT_REQUESTED", "Customer-confirmed re-attempt", now, ndrCase.getNdrId(), now));
        }
        String response = executed
                ? "Your delivery re-attempt is scheduled for " + date + " in the " + slot + " slot."
                : "Your delivery re-attempt request was already submitted for " + date + " in the " + slot + " slot.";
        return saveReply(conversation, request, "REATTEMPT_SUBMITTED", response, now);
    }

    private ConversationMessageResponse saveReply(ConversationEntity conversation,
            ConversationMessageRequest request, String intent, String content, Instant now) {
        messageRepository.save(new ConversationMessageEntity(request.tenantId(), conversation.getId(),
                request.messageId(), ASSISTANT_ROLE, content, intent, now));
        return new ConversationMessageResponse(conversation.getId(), conversation.getWorkflowStatus(),
                content, intent, false);
    }

    private String confirmationPrompt(ConversationEntity conversation) {
        return "Please confirm: should I request another delivery attempt on "
                + conversation.getPendingAttemptDate() + " during the "
                + conversation.getPendingAttemptSlot() + " slot? Reply yes to submit or no to cancel.";
    }

    private boolean isValidDeliveryDate(LocalDate date) {

    if (date == null) {
        return false;
    }

    LocalDate today = LocalDate.now(
        clock.withZone(
            java.time.ZoneId.of("Asia/Kolkata")
        )
    );

    return !date.isBefore(today)
            && !date.isAfter(today.plusDays(3))
            && date.getDayOfWeek()
                != java.time.DayOfWeek.SUNDAY;
}

    private boolean validSlot(String slot) {
        if (slot == null) return false;
        try {
            AttemptSlot.fromValue(slot);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private ConversationIntent classifyFastResponse(String message) {

    String normalized = message.strip()
            .toLowerCase(Locale.ROOT)
            .replaceAll("[,!.?।]+", " ")
            .replaceAll("\\s+", " ")
            .trim();

    // Positive confirmation
    if (normalized.matches(
            "yes|yes please|yes confirm|yes please confirm"
            + "|yes correct|yes go ahead|yes proceed"
            + "|yeah|yep|confirm|confirmed|okay|ok"
            + "|ok confirm|please confirm|go ahead"
            + "|haan|han|haan confirm|haan sahi hai"
            + "|haan please confirm|haan kar do"
            + "|हाँ|हां|हाँ सही है|जी हाँ|हाँ कर दीजिए"
            + "|ஆம்|சரி|ஆம் சரி|சரி செய்யுங்கள்")) {

        return ConversationIntent.CONFIRM;
    }

    // Negative confirmation
    if (normalized.matches(
            "no|no thanks|nope|nah|cancel"
            + "|no cancel|no please cancel"
            + "|nahi|nahin|nahi chahiye"
            + "|नहीं|नहीं चाहिए|रद्द करें"
            + "|இல்லை|வேண்டாம்")) {

        return ConversationIntent.REJECT;
    }

    // Let the normal conversation logic handle other messages
    return null;
}
    private boolean isStopRequest(String message) {
        String normalized = message.toLowerCase(Locale.ROOT);
        return normalized.matches("(?s).*\\b(stop|unsubscribe|opt out|opt-out|quit|end conversation)\\b.*")
                || normalized.contains("बंद करो")
                || normalized.contains("रोकें")
                || normalized.contains("मत भेजो")
                || normalized.contains("detener")
                || normalized.contains("désabonner");
    }
}
