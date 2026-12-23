package com.dellivery.api.ops;

import com.dellivery.agent.ConversationAgentService;
import com.dellivery.agent.ConversationNotFoundException;
import com.dellivery.agent.PiiMasker;

import com.dellivery.persistence.ConversationEntity;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.ConversationMessageRepository;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OpsConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final ConversationAgentService agentService;

    public OpsConversationService(
            ConversationRepository conversationRepository,
            ConversationMessageRepository messageRepository,
            ConversationAgentService agentService) {

        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.agentService = agentService;
    }

    @Transactional(readOnly = true)
    public OpsConversationResponse getConversation(
            String tenantId, UUID conversationId) {

        ConversationEntity conversation =
                findConversation(tenantId, conversationId);

        List<OpsConversationResponse.MessageResponse> messages =
                messageRepository
                        .findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                                tenantId, conversationId)
                        .stream()
                        .filter(message -> message.getContent() != null
                                && !message.getContent().isBlank())
                        .map(message ->
                                new OpsConversationResponse.MessageResponse(
                                        message.getMessageId(),
                                        message.getRole(),
                                        PiiMasker.mask(message.getContent()),
                                        message.getIntent(),
                                        message.getCreatedAt()
                                ))
                        .toList();

        return new OpsConversationResponse(
                conversation.getId(),
                conversation.getState(),
                conversation.getWorkflowStatus(),
                conversation.getLanguage(),
                conversation.isHumanTakeover(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt(),
                messages
        );
    }

    @Transactional
    public OpsConversationResponse activateTakeover(
            String tenantId, UUID conversationId) {

        findConversation(tenantId, conversationId);

        try {
            agentService.activateHumanTakeover(
                    tenantId, conversationId);
        } catch (ConversationNotFoundException exception) {
            throw notFound();
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation is not available for takeover");
        }

        return getConversation(tenantId, conversationId);
    }

    @Transactional
    public OpsConversationResponse releaseTakeover(
            String tenantId, UUID conversationId) {

        findConversation(tenantId, conversationId);

        try {
            agentService.releaseHumanTakeover(
                    tenantId, conversationId);
        } catch (ConversationNotFoundException exception) {
            throw notFound();
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Conversation cannot be released");
        }

        return getConversation(tenantId, conversationId);
    }

    private ConversationEntity findConversation(
            String tenantId, UUID conversationId) {

        return conversationRepository
                .findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow(this::notFound);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Conversation not found");
    }
}