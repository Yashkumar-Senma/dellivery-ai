package com.dellivery.agent;

import static com.dellivery.agent.LocalizedReply.*;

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
import com.dellivery.tms.TmsClient;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private final TmsClient tmsClient;
    private final ObjectMapper objectMapper;
        private final Clock clock = Clock.systemUTC();

    @org.springframework.beans.factory.annotation.Autowired
    private CustomerOptOutService customerOptOutService;


    public ConversationAgentService(ConversationIntentClassifier intentClassifier,
            ConversationRepository conversationRepository, ConversationMessageRepository messageRepository,
            NdrCaseRepository ndrCaseRepository, ShipmentRepository shipmentRepository,
            ShipmentTimelineRepository timelineRepository, PersistentTmsActionService tmsActionService,
            TmsClient tmsClient, ObjectMapper objectMapper) {
        this.intentClassifier = intentClassifier;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.ndrCaseRepository = ndrCaseRepository;
        this.shipmentRepository = shipmentRepository;
        this.timelineRepository = timelineRepository;
        this.tmsActionService = tmsActionService;
        this.tmsClient = tmsClient;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ConversationMessageResponse handleMessage(UUID conversationId, ConversationMessageRequest request) {
        return handleMessage(conversationId, request, null);
    }

    @Transactional
    public ConversationMessageResponse handleMessage(
            UUID conversationId, ConversationMessageRequest request, String tmsApiKey) {
        ConversationEntity conversation = lockConversation(request.tenantId(), conversationId);

        if (!isStopRequest(request.message())
                && isCustomerOptedOut(conversation)) {

            var previousReply = messageRepository
                    .findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                            request.tenantId(), conversationId,
                            request.messageId(), ASSISTANT_ROLE);

            if (previousReply.isPresent()) {
                return new ConversationMessageResponse(
                        conversationId,
                        conversation.getWorkflowStatus(),
                        "",
                        "CUSTOMER_OPTED_OUT",
                        true);
            }
        }

        var priorAssistant = messageRepository
                .findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                        request.tenantId(), conversationId, request.messageId(), ASSISTANT_ROLE);
        if (priorAssistant.isPresent()) {
            return new ConversationMessageResponse(conversationId, conversation.getWorkflowStatus(),
                    priorAssistant.get().getContent(), priorAssistant.get().getIntent(), true);
        }

        Instant now = clock.instant();
        initializeLanguage(conversation, now);
        ConversationLanguage detected = ConversationLanguage.detect(request.message(), language(conversation));
        if (!detected.code().equals(conversation.getLanguage())) {
            conversation.setLanguage(detected.code(), now);
        }
        messageRepository.save(new ConversationMessageEntity(request.tenantId(), conversationId,
                request.messageId(), USER_ROLE, request.message(), null, now));

        if (isStopRequest(request.message())) {
            return handleOptOut(conversation, request, tmsApiKey, now);
        }
        if (isCustomerOptedOut(conversation)) {
            conversation.close(now);
            conversation.setPendingAttempt(null, null, now);
            clearAddress(conversation, now);

            return saveReply(conversation, request,
                    "CUSTOMER_OPTED_OUT", "", now);
        }

        if ("CLOSED".equals(conversation.getState()) || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
            return saveReply(conversation, request, "CLOSED", msg(conversation, CLOSED), now);
        }
        if ("COMPLETED".equals(conversation.getWorkflowStatus())) {
            return saveReply(conversation, request, "COMPLETED", msg(conversation, PROCESSED), now);
        }

        conversation.recordCustomerMessage(now);

        if (conversation.isHumanTakeover()) {
            return saveReply(conversation, request, "HUMAN_TAKEOVER", "", now);
        }

        if (requestsHumanAgent(request.message())) {
            conversation.activateHumanTakeover(now);
            conversation.setPendingAttempt(null, null, now);
            clearAddress(conversation, now);
            conversation.setWorkflowStatus("ACTIVE", now);

            recordTimeline(conversation, "human-takeover",
                    "HUMAN_TAKEOVER",
                    "Customer requested human assistance", now);

            return saveReply(conversation, request,
                    "HUMAN_TAKEOVER", humanTakeoverMessage(conversation), now);
        }

        ConversationIntent fastIntent = classifyFastResponse(request.message());
        String workflow = conversation.getWorkflowStatus();
        boolean addressWorkflow = "AWAITING_ADDRESS".equals(workflow)
                || "AWAITING_ADDRESS_CONFIRMATION".equals(workflow);
        // Address fields must be processed locally before any model call.
        if (addressWorkflow && (fastIntent == ConversationIntent.REFUSAL
                || fastIntent == ConversationIntent.PREPAID)) {
            clearAddress(conversation, now);
            conversation.setWorkflowStatus("ACTIVE", now);
        } else if (addressWorkflow || (fastIntent == null
                && AddressDraft.startsAddressFlow(request.message()))) {
            return handleAddress(conversation, request, tmsApiKey, fastIntent, now);
        }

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
            return saveReply(conversation, request, "ABUSE", msg(conversation, ABUSE), now);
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
                        msg(conversation, NO_CHANGE), now);
            }
            if (classified.intent() != ConversationIntent.REATTEMPT
                    && classified.intent() != ConversationIntent.REFUSAL
                    && classified.intent() != ConversationIntent.PREPAID) {
                return saveReply(conversation, request, status, otherConfirmationPrompt(conversation, status), now);
            }
            conversation.setWorkflowStatus("ACTIVE", now);
        }

        if (classified.intent() == ConversationIntent.REFUSAL
                || classified.intent() == ConversationIntent.PREPAID) {
            conversation.setPendingAttempt(null, null, now);
            String pending = classified.intent() == ConversationIntent.REFUSAL
                    ? "AWAITING_RTO_CONFIRMATION" : "AWAITING_PREPAID_CONFIRMATION";
            conversation.setWorkflowStatus(pending, now);
            return saveReply(conversation, request, pending, otherConfirmationPrompt(conversation, pending), now);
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
                        msg(conversation, NO_SLOT_CHANGE), now);
            }
            return saveReply(conversation, request, "AWAITING_CONFIRMATION",
                    confirmationPrompt(conversation), now);
        }

        boolean continuingCollection = "AWAITING_DATE".equals(conversation.getWorkflowStatus())
                || "AWAITING_SLOT".equals(conversation.getWorkflowStatus());
        if (classified.intent() != ConversationIntent.REATTEMPT && !continuingCollection) {
            return saveReply(conversation, request, "ACTIVE",
                    msg(conversation, OFFER_REATTEMPT), now);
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
                    msg(conversation, INVALID_DATE), now);
        }
        if (requestedDate == null) {
            conversation.setPendingAttempt(null, requestedSlot, now);
            conversation.setWorkflowStatus("AWAITING_DATE", now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "AWAITING_DATE",
                    msg(conversation, ASK_DATE), now);
        }
        if (requestedSlot == null) {
            conversation.setPendingAttempt(requestedDate, null, now);
            conversation.setWorkflowStatus("AWAITING_SLOT", now);
            conversationRepository.save(conversation);
            return saveReply(conversation, request, "AWAITING_SLOT",
                    msg(conversation, ASK_SLOT), now);
        }

        conversation.setPendingAttempt(requestedDate, requestedSlot, now);
        conversation.setWorkflowStatus("AWAITING_CONFIRMATION", now);
        conversationRepository.save(conversation);
        return saveReply(conversation, request, "AWAITING_CONFIRMATION",
                confirmationPrompt(conversation), now);
    }

    @Transactional
    public String initializeOpeningMessage(String tenantId, UUID conversationId) {
        ConversationEntity conversation = lockConversation(tenantId, conversationId);
        initializeLanguage(conversation, clock.instant());

        if (isCustomerOptedOut(conversation)
                || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())
                || conversation.isHumanTakeover()) {
            return "";
        }
        if ("CLOSED".equals(conversation.getState()) || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
            conversation.close(clock.instant());
            return msg(conversation, CLOSED_SHORT);
        }
        if (isCustomerOptedOut(conversation)) {
            conversation.close(clock.instant());
            return "";
        }

        if (conversation.isHumanTakeover()) {
            return "";
        }

        String openingMessageId = "evaluation-opening-v1";
        var existing = messageRepository
                .findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                        tenantId, conversationId, openingMessageId, ASSISTANT_ROLE);
        if (existing.isPresent()) {
            return existing.get().getContent();
        }
        String reason = ndrFor(conversation).getReasonCode();
        String openingText = openingFor(conversation, reason);
        if (reason != null && reason.toUpperCase(Locale.ROOT).contains("ADDRESS")
                && "ACTIVE".equals(conversation.getWorkflowStatus()) && !addressAlreadyWritten(conversation)) {
            conversation.setWorkflowStatus("AWAITING_ADDRESS", clock.instant());
        }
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

    private String openingFor(ConversationEntity conversation, String reasonCode) {
        String reason = reasonCode == null ? "" : reasonCode.toUpperCase(Locale.ROOT);
        if (reason.contains("ADDRESS")) {
            return msg(conversation, OPEN_ADDRESS, addressInstructions(conversation));
        }
        if (reason.contains("REFUS") || reason.contains("NOT_ORDER")) {
            return msg(conversation, OPEN_REFUSAL);
        }
        if (reason.contains("FUTURE") || reason.contains("RESCHEDULE") || reason.contains("LATER")) {
            return msg(conversation, OPEN_LATER);
        }
        if (reason.contains("COD") || reason.contains("PAYMENT") || reason.contains("CASH")) {
            return msg(conversation, OPEN_COD);
        }
        return msg(conversation, OPEN_DEFAULT);
    }

    private String addressInstructions(ConversationEntity conversation) {
        return msg(conversation, ADDRESS_INSTRUCTIONS);
    }

    private boolean addressAlreadyWritten(ConversationEntity conversation) {
        NdrCaseEntity ndr = ndrFor(conversation);
        return timelineRepository.existsByTenantIdAndShipmentIdAndEventKey(conversation.getTenantId(),
                ndr.getShipmentId(), "conversation:" + conversation.getId() + ":address:v1");
    }

    private AddressDraft pendingAddress(ConversationEntity conversation) {
        return new AddressDraft(conversation.getPendingAddressLine1(), conversation.getPendingAddressCity(),
                conversation.getPendingAddressPincode(), conversation.getPendingAddressLandmark());
    }

    private void storeAddress(ConversationEntity conversation, AddressDraft draft, Instant now) {
        conversation.setPendingAddress(draft.line1(), draft.city(), draft.pincode(), draft.landmark(), now);
    }

    private void clearAddress(ConversationEntity conversation, Instant now) {
        storeAddress(conversation, AddressDraft.empty(), now);
    }

    private AddressDraft existingAddress(ConversationEntity conversation) {
        String json = shipmentFor(conversation).getAddressData();
        if (json == null) json = ndrFor(conversation).getAddressData();
        if (json == null) return AddressDraft.empty();
        try {
            var node = objectMapper.readTree(json);
            return new AddressDraft(node.path("line1").asText(null), node.path("city").asText(null),
                    node.path("pincode").asText(null), node.path("landmark").asText(null));
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            return AddressDraft.empty();
        }
    }

    private ConversationMessageResponse handleAddress(ConversationEntity conversation,
            ConversationMessageRequest request, String apiKey, ConversationIntent fastIntent, Instant now) {
        if (addressAlreadyWritten(conversation)) {
            return saveReply(conversation, request, "ADDRESS_ALREADY_UPDATED",
                    msg(conversation, ADDRESS_ALREADY), now);
        }
        boolean confirming = "AWAITING_ADDRESS_CONFIRMATION".equals(conversation.getWorkflowStatus());
        if (fastIntent == ConversationIntent.REJECT) {
            clearAddress(conversation, now);
            conversation.setWorkflowStatus("ACTIVE", now);
            return saveReply(conversation, request, "REJECTED", msg(conversation, NO_ADDRESS_CHANGE), now);
        }
        AddressDraft draft = pendingAddress(conversation);
        if (confirming && fastIntent == ConversationIntent.CONFIRM) {
            if (!draft.complete() || !draft.validPincode() || !serviceable(draft.pincode(), apiKey)) {
                storeAddress(conversation, draft.withPincode(null), now);
                conversation.setWorkflowStatus("AWAITING_ADDRESS", now);
                return saveReply(conversation, request, "INVALID_PINCODE",
                        msg(conversation, PIN_UNVERIFIED), now);
            }
            ShipmentEntity shipment = shipmentFor(conversation);
            var payload = draft.request();
            tmsActionService.updateAddress(conversation.getTenantId(), shipment.getAwb(), payload,
                    "conversation-" + conversation.getId() + "-address-v1", apiKey);
            // Save what was confirmed; no raw address is written to the shipment timeline.
            shipment.setAddressData(objectMapper.valueToTree(payload).toString());
            recordTimeline(conversation, "address", "ADDRESS_UPDATED", "Customer confirmed corrected address", now);
            clearAddress(conversation, now);
            conversation.setWorkflowStatus("ACTIVE", now);
            return saveReply(conversation, request, "ADDRESS_UPDATED",
                    msg(conversation, ADDRESS_UPDATED), now);
        }
        if (AddressDraft.landmarkOnly(request.message()) && draft.line1() == null) {
            // A landmark-only correction may use the existing TMS address, but must be read back and confirmed.
            draft = existingAddress(conversation);
        }
        AddressDraft update = AddressDraft.parse(request.message(), draft);
        draft = draft.merge(update);
        conversation.setPendingAttempt(null, null, now);
        storeAddress(conversation, draft, now);
        conversation.setWorkflowStatus("AWAITING_ADDRESS", now);
        if (draft.pincode() != null && !draft.validPincode()) {
            storeAddress(conversation, draft.withPincode(null), now);
            return saveReply(conversation, request, "INVALID_PINCODE", msg(conversation, PIN_FORMAT), now);
        }
        if (draft.line1() == null) {
            return saveReply(conversation, request, "AWAITING_ADDRESS", addressInstructions(conversation), now);
        }
        if (draft.city() == null) {
            return saveReply(conversation, request, "AWAITING_ADDRESS", msg(conversation, ASK_CITY), now);
        }
        if (draft.pincode() == null) {
            return saveReply(conversation, request, "AWAITING_ADDRESS", msg(conversation, ASK_PIN), now);
        }
        if (!serviceable(draft.pincode(), apiKey)) {
            storeAddress(conversation, draft.withPincode(null), now);
            return saveReply(conversation, request, "INVALID_PINCODE",
                    msg(conversation, PIN_UNSERVICEABLE), now);
        }
        conversation.setWorkflowStatus("AWAITING_ADDRESS_CONFIRMATION", now);
        String address = draft.line1() + ", " + draft.city() + " " + draft.pincode();
        String landmark = draft.landmark() == null ? msg(conversation, LANDMARK_NONE)
                : msg(conversation, LANDMARK_PRESENT, draft.landmark());
        String summary = msg(conversation, CONFIRM_ADDRESS, address + landmark);
        return saveReply(conversation, request, "AWAITING_ADDRESS_CONFIRMATION", summary, now);
    }

    private boolean serviceable(String pincode, String apiKey) {
        var result = apiKey == null ? tmsClient.getPincode(pincode) : tmsClient.getPincode(pincode, apiKey);
        return result != null && pincode.equals(result.pincode()) && result.valid() && result.serviceable();
    }

    private String otherConfirmationPrompt(ConversationEntity conversation, String workflowStatus) {
        if ("AWAITING_RTO_CONFIRMATION".equals(workflowStatus)) {
            return msg(conversation, CONFIRM_RTO);
        }
        return msg(conversation, CONFIRM_PREPAID);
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
                    msg(conversation, RTO_DONE), now);
        }
        tmsActionService.updatePaymentMode(conversation.getTenantId(), shipment.getAwb(),
                new PaymentModeRequest(PaymentMode.PREPAID), key + "-prepaid-v1", apiKey);
        // Requesting a payment-mode change does not prove that payment was received.
        conversation.setWorkflowStatus("ACTIVE", now);
        recordTimeline(conversation, "prepaid", "PREPAID_REQUESTED", "Customer confirmed prepaid request", now);
        String paymentReply = msg(conversation, PREPAID_DONE);

        var paymentLogger = org.slf4j.LoggerFactory.getLogger(
                ConversationAgentService.class);

        final int maxReadAttempts = 3;

        for (int attempt = 1; attempt <= maxReadAttempts; attempt++) {

            try {
                var currentShipment = apiKey == null
                        ? tmsClient.getShipment(shipment.getAwb())
                        : tmsClient.getShipment(shipment.getAwb(), apiKey);

                if (currentShipment == null) {

                    paymentLogger.warn(
                            "Payment link retrieval returned no shipment; attempt={}",
                            attempt);

                } else if (!shipment.getAwb().equals(
                        currentShipment.awb())) {

                    paymentLogger.warn(
                            "Payment link retrieval rejected: shipment mismatch");

                    break;

                } else if (!"PREPAID_PENDING".equalsIgnoreCase(
                        currentShipment.paymentMode())) {

                    paymentLogger.warn(
                            "Payment link retrieval: prepaid state not available; attempt={}",
                            attempt);

                } else if (currentShipment.paymentLink() == null
                        || currentShipment.paymentLink().isBlank()) {

                    paymentLogger.warn(
                            "Payment link not available yet; attempt={}",
                            attempt);

                } else {

                    var paymentLink = PaymentLinkValidator.validate(
                            currentShipment.paymentLink(),
                            shipment.getAwb());

                    if (paymentLink.isPresent()) {

                        paymentReply = msg(conversation,
                                LocalizedReply.PREPAID_LINK)
                                .formatted(paymentLink.get());

                        paymentLogger.info(
                                "Official payment link retrieved successfully; attempt={}",
                                attempt);

                    } else {

                        paymentLogger.warn(
                                "Payment link rejected by security validation");
                    }

                    break;
                }

            } catch (TmsClientException exception) {

                paymentLogger.warn(
                        "Payment link retrieval failed; attempt={}, errorType={}",
                        attempt,
                        exception.getClass().getSimpleName());
            }

            if (attempt < maxReadAttempts) {
                try {
                    Thread.sleep(500L);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        return saveReply(conversation, request, "PREPAID_REQUESTED",
                paymentReply, now);
    }

    private ConversationMessageResponse handleOptOut(ConversationEntity conversation,
            ConversationMessageRequest request, String apiKey, Instant now) {
        ShipmentEntity shipment = shipmentFor(conversation);
        // Local suppression is immediate, including when the external API is unavailable.
        shipment.setOptedOut(true);
        registerCustomerOptOut(conversation);
        clearAddress(conversation, now);
        conversation.setPendingAttempt(null, null, now);
        conversation.close(now);
        String key = "shipment-" + shipment.getId() + "-opt-out-v1";
        try {
            tmsActionService.optOut(conversation.getTenantId(), shipment.getAwb(), key, apiKey);
        } catch (TmsClientException exception) {
            conversation.setWorkflowStatus("STOP_PENDING", now);
            recordTimeline(conversation, "opt-out-pending", "OPT_OUT_PENDING", "Local opt-out recorded; TMS sync uncertain", now);
            return saveReply(conversation, request, "STOP", msg(conversation, STOP_PENDING), now);
        }
        conversation.setWorkflowStatus("STOPPED", now);
        recordTimeline(conversation, "opt-out", "OPT_OUT_CONFIRMED", "Customer opted out", now);
        return saveReply(conversation, request, "STOP", msg(conversation, STOP_DONE), now);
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
                    msg(conversation, NEED_DATE_SLOT), now);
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
        String response = msg(conversation, executed ? REATTEMPT_DONE : REATTEMPT_ALREADY,
                date, language(conversation).slot(slot));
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
        return msg(conversation, CONFIRM_REATTEMPT, conversation.getPendingAttemptDate(),
                language(conversation).slot(conversation.getPendingAttemptSlot()));
    }

    private ConversationLanguage language(ConversationEntity conversation) {
        return ConversationLanguage.fromHint(conversation.getLanguage());
    }

    private void initializeLanguage(ConversationEntity conversation, Instant now) {
        if (conversation.getLanguage() != null) return;
        String hint = null;
        String customer = ndrFor(conversation).getCustomerData();
        if (customer != null) {
            try {
                var node = objectMapper.readTree(customer);
                for (String field : List.of("language", "preferred_language", "language_preference", "preferred_lang", "lang", "language_code")) {
                    if (node != null && node.path(field).isTextual() && !node.path(field).asText().isBlank()) {
                        hint = node.path(field).asText();
                        break;
                    }
                }
            } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
                // Invalid metadata falls back to English; do not log customer details.
            }
        }
        conversation.setLanguage(ConversationLanguage.fromHint(hint).code(), now);
    }

    private String msg(ConversationEntity conversation, LocalizedReply template, Object... args) {
        return template.render(language(conversation), args);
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

    String normalized = ConversationLanguage.normalize(message);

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
            + "|haan please confirm|haan kar do|ha|ha ji|ji haan|bilkul|sahi hai|kar dijiye|aama|aam|seri|sari|aama seri"
            + "|हाँ|हां|हाँ सही है|जी हाँ|हाँ कर दीजिए|हां सही है|जी हां|ठीक है|कर दीजिए"
            + "|ஆம்|சரி|ஆம் சரி|சரி செய்யுங்கள்|ஆமாம்|ஆமா|சரி தான்|ஆம் உறுதி செய்கிறேன்")) {

        return ConversationIntent.CONFIRM;
    }

    // Negative confirmation
    if (normalized.matches(
            "no|no thanks|nope|nah|cancel"
            + "|no cancel|no please cancel"
            + "|nahi|nahin|nahi chahiye|mat karo|illa|illai|vendam|vendaam"
            + "|नहीं|नहीं चाहिए|रद्द करें|मत करो|नहीं करना"
            + "|இல்லை|வேண்டாம்|ரத்து செய்|ரத்து செய்யுங்கள்")) {

        return ConversationIntent.REJECT;
    }

    // Let the normal conversation logic handle other messages
    return null;
}
    private boolean isStopRequest(String message) {
        return ConversationLanguage.isOptOut(message);
    }

    static boolean requestsHumanAgent(String message) {
        String normalized = ConversationLanguage.normalize(message);

        return normalized.matches(
                "human|human agent|talk to a human"
                + "|speak to a human|talk to an agent"
                + "|customer support|customer care"
                + "|connect me to a human|talk to customer care"
                + "|i want to speak to a human(?: agent)?"
                + "|(?:please )?(?:talk|speak) to (?:a human agent|an agent|customer support)"
                + "|(?:please )?connect me (?:to|with) (?:a human agent|an agent|customer support)"
                + "|(?:i want|i need|i would like) to (?:talk|speak) (?:to|with) (?:a human(?: agent)?|an agent|customer support|customer care)"
                + "|(?:can|could) i (?:talk|speak) (?:to|with) (?:a human(?: agent)?|an agent|customer support)"
                + "|(?:please )?(?:transfer|escalate) (?:me|this) to (?:a human(?: agent)?|an agent|customer support)"
                + "|i need human assistance"
                + "|i need a human agent"
                + "|agent se baat karni hai"
                + "|customer care se baat karni hai"
                + "|मुझे एजेंट से बात करनी है"
                + "|मुझे किसी इंसान से बात करनी है"
                + "|மனித உதவி வேண்டும்"
                + "|வாடிக்கையாளர் சேவை");
    }

    private String humanTakeoverMessage(ConversationEntity conversation) {
        return switch (language(conversation).code()) {
            case "hi" ->
                "आपका अनुरोध मानव सहायता के लिए दर्ज कर लिया गया है।";
            case "hinglish" ->
                "Aapki request human support ke liye register ho gayi hai.";
            case "ta" ->
                "மனித உதவிக்கான உங்கள் கோரிக்கை பதிவு செய்யப்பட்டுள்ளது.";
            default ->
                "Your request for human assistance has been recorded.";
        };
    }

    @Transactional
    public void activateHumanTakeover(String tenantId, UUID conversationId) {
        ConversationEntity conversation = lockConversation(tenantId, conversationId);

        if ("CLOSED".equals(conversation.getState())
                || "COMPLETED".equals(conversation.getWorkflowStatus())
                || isCustomerOptedOut(conversation)
                || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
            throw new IllegalStateException("Conversation is not active");
        }

        Instant now = clock.instant();

        conversation.activateHumanTakeover(now);
        conversation.setPendingAttempt(null, null, now);
        clearAddress(conversation, now);
        conversation.setWorkflowStatus("ACTIVE", now);

        recordTimeline(conversation, "human-takeover",
                "HUMAN_TAKEOVER", "Human takeover activated", now);
    }

    @Transactional
    public void releaseHumanTakeover(String tenantId, UUID conversationId) {
        ConversationEntity conversation = lockConversation(tenantId, conversationId);

        if ("CLOSED".equals(conversation.getState())
                || isCustomerOptedOut(conversation)
                || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
            throw new IllegalStateException("Conversation is closed");
        }

        conversation.releaseHumanTakeover(clock.instant());
    }

    @Transactional
    public boolean sendReminder(String tenantId, UUID conversationId,
            Instant cutoff) {

        ConversationEntity conversation = lockConversation(tenantId, conversationId);

        if (!"OPEN".equals(conversation.getState())
                || !"ACTIVE".equals(conversation.getWorkflowStatus())
                || conversation.isHumanTakeover()
                || conversation.hasReminderBeenSent()
                || conversation.getLastCustomerMessageAt() != null
                || conversation.getCreatedAt().isAfter(cutoff)
                || isCustomerOptedOut(conversation)
                || Boolean.TRUE.equals(shipmentFor(conversation).getOptedOut())) {
            return false;
        }

        var messages = messageRepository
                .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                        tenantId, conversationId);

        if (messages.isEmpty()
                || messages.stream().anyMatch(m ->
                        "CUSTOMER".equalsIgnoreCase(m.getRole())
                        || "USER".equalsIgnoreCase(m.getRole()))
                || messages.stream().noneMatch(m ->
                        ASSISTANT_ROLE.equals(m.getRole())
                        && !m.getContent().isBlank())
                || messages.stream().anyMatch(m ->
                        m.getCreatedAt().isAfter(cutoff))) {
            return false;
        }

        Instant now = clock.instant();

        initializeLanguage(conversation, now);

        messageRepository.save(new ConversationMessageEntity(
                tenantId,
                conversationId,
                "reminder-v1",
                ASSISTANT_ROLE,
                reminderMessage(conversation),
                "REMINDER",
                now));

        conversation.markReminderSent(now);

        recordTimeline(conversation, "reminder",
                "REMINDER_SENT",
                "Delivery reminder recorded in conversation", now);

        return true;
    }

    private String reminderMessage(ConversationEntity conversation) {
        return switch (language(conversation).code()) {
            case "hi" ->
                "नमस्ते! क्या आप अपने पार्सल की डिलीवरी के लिए नई तारीख चुनना चाहेंगे? संदेश बंद करने के लिए STOP लिखें।";
            case "hinglish" ->
                "Namaste! Kya aap parcel delivery ke liye nayi date choose karna chahenge? Messages band karne ke liye STOP likhein.";
            case "ta" ->
                "வணக்கம்! உங்கள் பார்சல் டெலிவரிக்கு புதிய தேதியைத் தேர்வு செய்ய விரும்புகிறீர்களா? செய்திகளை நிறுத்த STOP என அனுப்பவும்.";
            default ->
                "Hello! Would you like to arrange another delivery attempt? Reply STOP to stop receiving messages.";
        };
    }

    private boolean isCustomerOptedOut(
            ConversationEntity conversation) {

        return customerOptOutService.isOptedOut(
                conversation.getTenantId(),
                ndrFor(conversation).getCustomerData());
    }

    private void registerCustomerOptOut(
            ConversationEntity conversation) {

        customerOptOutService.registerOptOut(
                conversation.getTenantId(),
                ndrFor(conversation).getCustomerData(),
                conversation.getId());
    }

    private ConversationEntity lockConversation(
            String tenantId, UUID conversationId) {



        return conversationRepository
                .findTenantConversationForUpdate(
                        tenantId, conversationId)
                .orElseThrow(ConversationNotFoundException::new);
    }
}
