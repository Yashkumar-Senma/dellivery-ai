package com.dellivery.customer;

import com.dellivery.agent.ConversationAgentService;
import com.dellivery.agent.ConversationMessageRequest;
import com.dellivery.agent.ConversationView;
import com.dellivery.evaluation.EvaluationCredentialService;
import com.dellivery.persistence.ConversationEntity;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.CustomerChatSessionEntity;
import com.dellivery.persistence.CustomerChatSessionRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class CustomerChatService {

    private final CustomerChatSessionRepository sessionRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationAgentService agentService;
    private final EvaluationCredentialService credentialService;
    private final Clock clock;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    public CustomerChatService(
            CustomerChatSessionRepository sessionRepository,
            ConversationRepository conversationRepository,
            ConversationAgentService agentService,
            EvaluationCredentialService credentialService,
            Clock clock) {

        this.sessionRepository = sessionRepository;
        this.conversationRepository = conversationRepository;
        this.agentService = agentService;
        this.credentialService = credentialService;
        this.clock = clock;
    }

    @Transactional
    public SessionResponse createSession(
            String tenantId,
            UUID conversationId,
            String apiKey) {

        ConversationEntity conversation =
                conversationRepository
                        .findTenantConversationForUpdate(
                                tenantId, conversationId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND));

        if (!tenantId.equals(
                credentialService.tenantIdFor(apiKey))) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN);
        }

        if ("CLOSED".equals(conversation.getState())
                || "COMPLETED".equals(
                        conversation.getWorkflowStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is closed");
        }

        String opening = agentService.initializeOpeningMessage(
                tenantId, conversationId);

        if (opening == null || opening.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is unavailable");
        }

        conversation.setTmsCredentialCiphertext(
                credentialService.encrypt(apiKey));

        conversationRepository.save(conversation);

        Instant now = clock.instant();
        Instant expiresAt = now.plus(Duration.ofDays(7));

        revokeExistingSessions(
                tenantId, conversationId, now);

        String token = CustomerChatToken.generate();

        sessionRepository.save(
                new CustomerChatSessionEntity(
                        tenantId,
                        conversationId,
                        CustomerChatToken.hash(token),
                        now,
                        expiresAt));

        return new SessionResponse(
                conversationId, token, expiresAt);
    }

    @Transactional
    public void revokeSessions(
            String tenantId,
            UUID conversationId) {

        conversationRepository
                .findTenantConversationForUpdate(
                        tenantId, conversationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND));

        revokeExistingSessions(
                tenantId,
                conversationId,
                clock.instant());
    }

    private void revokeExistingSessions(
            String tenantId,
            UUID conversationId,
            Instant now) {

        sessionRepository
                .findAllByTenantIdAndConversationId(
                        tenantId, conversationId)
                .forEach(session -> {
                    if (session.isActive(now)) {
                        session.revoke(now);
                        sessionRepository.save(session);
                    }
                });
    }

    private CustomerChatSessionEntity authenticate(
            String token) {

        String hash;

        try {
            hash = CustomerChatToken.hash(token);
        } catch (IllegalArgumentException exception) {
            throw unauthorized();
        }

        CustomerChatSessionEntity session =
                sessionRepository.findByTokenHash(hash)
                        .orElseThrow(this::unauthorized);

        if (!session.isActive(clock.instant())) {
            throw unauthorized();
        }

        return session;
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid or expired customer session");
    }

    @Transactional(readOnly = true)
    public ChatResponse getChat(String token) {

        CustomerChatSessionEntity session =
                authenticate(token);

        return buildChatResponse(session);
    }

    @Transactional
    public ChatResponse sendMessage(
            String token,
            String messageId,
            String text) {

        if (messageId == null
                || !messageId.matches(
                        "[A-Za-z0-9_-]{1,80}")
                || text == null
                || text.isBlank()
                || text.length() > 4000) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid message");
        }

        CustomerChatSessionEntity session =
                authenticate(token);

        ConversationEntity conversation =
                conversationRepository
                        .findTenantConversationForUpdate(
                                session.getTenantId(),
                                session.getConversationId())
                        .orElseThrow(this::unauthorized);

        entityManager.refresh(session);

        if (!session.isActive(clock.instant())) {
            throw unauthorized();
        }

        if (!session.tryConsumeMessage(clock.instant(), 10)) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Customer message limit exceeded");
        }

        String apiKey = credentialService.decrypt(
                conversation.getTmsCredentialCiphertext());

        if (!session.getTenantId().equals(
                credentialService.tenantIdFor(apiKey))) {
            throw unauthorized();
        }

        String internalMessageId =
                "customer-" + messageId;

        agentService.handleMessage(
                session.getConversationId(),
                new ConversationMessageRequest(
                        session.getTenantId(),
                        internalMessageId,
                        text),
                apiKey);

        return buildChatResponse(session);
    }

    private ChatResponse buildChatResponse(
            CustomerChatSessionEntity session) {

        ConversationEntity conversation =
                conversationRepository
                        .findByTenantIdAndId(
                                session.getTenantId(),
                                session.getConversationId())
                        .orElseThrow(this::unauthorized);

        ConversationView view =
                agentService.getConversation(
                        session.getTenantId(),
                        session.getConversationId());

        List<ChatMessage> messages = view.messages()
                .stream()
                .filter(message ->
                        message.content() != null
                        && !message.content().isBlank())
                .map(message -> new ChatMessage(
                        message.messageId(),
                        message.role(),
                        message.content(),
                        message.createdAt()))
                .toList();

        return new ChatResponse(
                view.state(),
                view.workflowStatus(),
                conversation.getLanguage(),
                conversation.isHumanTakeover(),
                session.getExpiresAt(),
                messages);
    }

    public record SessionResponse(
            UUID conversationId,
            String token,
            Instant expiresAt) {}

    public record ChatResponse(
            String state,
            String workflowStatus,
            String language,
            boolean humanTakeover,
            Instant expiresAt,
            List<ChatMessage> messages) {}

    public record ChatMessage(
            String messageId,
            String role,
            String text,
            Instant createdAt) {}
}