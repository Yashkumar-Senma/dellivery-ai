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
import com.dellivery.tms.dto.RtoRequest;
import com.dellivery.tms.dto.PaymentMode;
import com.dellivery.tms.dto.PaymentModeRequest;
import com.dellivery.tms.TmsClientException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists turns and controls customer-confirmed delivery resolution workflows. */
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
            return handleOptOut(conversation, request, tmsApiKey, now);
        }
        if ("CLOSED".equals(conversation.getState()) || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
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
        // Model output can propose an action, but cannot authorize or confirm a write.
        if (fastIntent == null && (classified.intent() == ConversationIntent.CONFIRM
                || classified.intent() == ConversationIntent.REJECT
                || classified.intent() == ConversationIntent.STOP)) {
            classified = ClassifiedIntent.other();
        }

        if (classified.intent() == ConversationIntent.ABUSE) {
            conversation.setPendingAttempt(null, null, now);
            conversation.setWorkflowStatus("ACTIVE", now);
            conversation.close(now);
            recordTimeline(conversation, "abuse", "CONVERSATION_CLOSED", "Closed after abusive message", now);
            return saveReply(conversation, request, "ABUSE", "I will end this conversation now. "
                    + "Please contact support if you need further help.", now);
        }

        String status = conversation.getWorkflowStatus();
        if ("AWAITING_RTO_CONFIRMATION".equals(status)
                || "AWAITING_PREPAID_CONFIRMATION".equals(status)) {
            if (fastIntent == ConversationIntent.CONFIRM) {
                return confirmOtherAction(conversation, request, tmsApiKey, now);
            }
            if (fastIntent == ConversationIntent.REJECT) {
                conversation.setWorkflowStatus("ACTIVE", now);
                return saveReply(conversation, request, "REJECTED",
                        "No change was made. How can I help with your delivery?", now);
            }
            if (classified.intent() != ConversationIntent.REATTEMPT
                    && classified.intent() != ConversationIntent.REFUSAL
                    && classified.intent() != ConversationIntent.PREPAID) {
                return saveReply(conversation, request, status, otherConfirmationPrompt(status), now);
            }
            conversation.setWorkflowStatus("ACTIVE", now);
        }

        if (classified.intent() == ConversationIntent.REFUSAL
                || classified.intent() == ConversationIntent.PREPAID) {
            conversation.setPendingAttempt(null, null, now);
            String pending = classified.intent() == ConversationIntent.REFUSAL
                    ? "AWAITING_RTO_CONFIRMATION" : "AWAITING_PREPAID_CONFIRMATION";
            conversation.setWorkflowStatus(pending, now);
            return saveReply(conversation, request, pending, otherConfirmationPrompt(pending), now);
        }

        if ("AWAITING_CONFIRMATION".equals(conversation.getWorkflowStatus())) {
            if (fastIntent == ConversationIntent.CONFIRM) {
                                return confirmReattempt(conversation, request, tmsApiKey, now);
            }
            if (fastIntent == ConversationIntent.REJECT) {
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
        if ("CLOSED".equals(conversation.getState()) || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
            conversation.close(clock.instant());
            return "This conversation is closed.";
        }
        String openingMessageId = "evaluation-opening-v1";
        var existing = messageRepository
                .findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                        tenantId, conversationId, openingMessageId, ASSISTANT_ROLE);
        if (existing.isPresent()) {
            return existing.get().getContent();
        }
        String openingText = openingFor(ndrFor(conversation).getReasonCode());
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

    private String openingFor(String reasonCode) {
        String reason = reasonCode == null ? "" : reasonCode.toUpperCase(Locale.ROOT);
        if (reason.contains("ADDRESS")) {
            return "Hello! There was an address issue with your delivery. Address correction needs support; "
                    + "please do not share your full address here yet.";
        }
        if (reason.contains("REFUS") || reason.contains("NOT_ORDER")) {
            return "Hello! The delivery was not accepted. Do you still want the parcel, or would you like to return it?";
        }
        if (reason.contains("FUTURE") || reason.contains("RESCHEDULE") || reason.contains("LATER")) {
            return "Hello! We could not deliver at the previous time. Which new date and slot would work for you?";
        }
        if (reason.contains("COD") || reason.contains("PAYMENT") || reason.contains("CASH")) {
            return "Hello! We could not complete the cash-on-delivery attempt. "
                    + "Would you like another delivery attempt or to switch to prepaid?";
        }
        return "Hello! I can help arrange another delivery attempt. Would you like to choose a date and delivery slot?";
    }

    private String otherConfirmationPrompt(String workflowStatus) {
        if ("AWAITING_RTO_CONFIRMATION".equals(workflowStatus)) {
            return "Please confirm: do you want the parcel returned to the sender instead of delivered? "
                    + "Reply yes to confirm or no to keep it.";
        }
        return "Please confirm: should I request a switch to prepaid? "
                + "Reply yes to submit or no to keep cash on delivery.";
    }

    private ConversationMessageResponse confirmOtherAction(ConversationEntity conversation,
            ConversationMessageRequest request, String apiKey, Instant now) {
        ShipmentEntity shipment = shipmentFor(conversation);
        String key = "conversation-" + conversation.getId();
        if ("AWAITING_RTO_CONFIRMATION".equals(conversation.getWorkflowStatus())) {
            tmsActionService.markRto(conversation.getTenantId(), shipment.getAwb(),
                    new RtoRequest("Customer confirmed return via Dellivery AI"), key + "-rto-v1", apiKey);
            conversation.setWorkflowStatus("COMPLETED", now);
            conversation.close(now);
            recordTimeline(conversation, "rto", "RTO_CONFIRMED", "Customer confirmed return to sender", now);
            return saveReply(conversation, request, "RTO_CONFIRMED",
                    "Your return-to-sender request has been recorded. Thank you.", now);
        }
        tmsActionService.updatePaymentMode(conversation.getTenantId(), shipment.getAwb(),
                new PaymentModeRequest(PaymentMode.PREPAID), key + "-prepaid-v1", apiKey);
        // Requesting a payment-mode change does not prove that payment was received.
        conversation.setWorkflowStatus("ACTIVE", now);
        recordTimeline(conversation, "prepaid", "PREPAID_REQUESTED", "Customer confirmed prepaid request", now);
        return saveReply(conversation, request, "PREPAID_REQUESTED",
                "Your request to switch to prepaid has been submitted. "
                + "Please follow the official payment instructions. Would you like to choose another delivery slot?", now);
    }

    private ConversationMessageResponse handleOptOut(ConversationEntity conversation,
            ConversationMessageRequest request, String apiKey, Instant now) {
        ShipmentEntity shipment = shipmentFor(conversation);
        // Local suppression is immediate, including when the external API is unavailable.
        shipment.setOptedOut(true);
        conversation.setPendingAttempt(null, null, now);
        conversation.close(now);
        String key = "shipment-" + shipment.getId() + "-opt-out-v1";
        try {
            tmsActionService.optOut(conversation.getTenantId(), shipment.getAwb(), key, apiKey);
        } catch (TmsClientException exception) {
            conversation.setWorkflowStatus("STOP_PENDING", now);
            recordTimeline(conversation, "opt-out-pending", "OPT_OUT_PENDING", "Local opt-out recorded; TMS sync uncertain", now);
            return saveReply(conversation, request, "STOP", "Understood. We have stopped this chat. "
                    + "Your opt-out is recorded; the transport system update is pending.", now);
        }
        conversation.setWorkflowStatus("STOPPED", now);
        recordTimeline(conversation, "opt-out", "OPT_OUT_CONFIRMED", "Customer opted out", now);
        return saveReply(conversation, request, "STOP", "Understood. You have opted out of delivery messages.", now);
    }

    private NdrCaseEntity ndrFor(ConversationEntity conversation) {
        return ndrCaseRepository.findByTenantIdAndId(conversation.getTenantId(), conversation.getNdrCaseId())
                .orElseThrow(ConversationNotFoundException::new);
    }

    private ShipmentEntity shipmentFor(ConversationEntity conversation) {
        return shipmentRepository.findByTenantIdAndId(conversation.getTenantId(), ndrFor(conversation).getShipmentId())
                .orElseThrow(ConversationNotFoundException::new);
    }

    private void recordTimeline(ConversationEntity conversation, String action, String eventType,
            String description, Instant now) {
        NdrCaseEntity ndr = ndrFor(conversation);
        String eventKey = "conversation:" + conversation.getId() + ":" + action + ":v1";
        if (!timelineRepository.existsByTenantIdAndShipmentIdAndEventKey(
                conversation.getTenantId(), ndr.getShipmentId(), eventKey)) {
            timelineRepository.save(new ShipmentTimelineEventEntity(conversation.getTenantId(), ndr.getShipmentId(),
                    eventKey, eventType, description, now, ndr.getNdrId(), now));
        }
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

    if (normalized.matches("i refuse the delivery|i do not want the parcel|i don't want the parcel"
            + "|i did not order this|i didn't order this|not ordered|return to sender|return the parcel"
            + "|parcel nahi chahiye|maine order nahi kiya|मुझे पार्सल नहीं चाहिए|मैंने ऑर्डर नहीं किया"
            + "|எனக்கு பார்சல் வேண்டாம்|நான் ஆர்டர் செய்யவில்லை")) {
        return ConversationIntent.REFUSAL;
    }
    if (normalized.matches("prepaid|switch to prepaid|i want to pay online|pay online"
            + "|online payment karna hai|ऑनलाइन भुगतान करना है|ஆன்லைனில் பணம் செலுத்த வேண்டும்")) {
        return ConversationIntent.PREPAID;
    }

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
                || normalized.contains("நிறுத்து")
                || normalized.contains("மெசேஜ் அனுப்பாதே")
                || normalized.contains("detener")
                || normalized.contains("désabonner");
    }
}
