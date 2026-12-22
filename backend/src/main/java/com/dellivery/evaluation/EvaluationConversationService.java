package com.dellivery.evaluation;

import com.dellivery.agent.ConversationAgentService;
import com.dellivery.agent.ConversationMessageRequest;
import com.dellivery.agent.ConversationNotFoundException;
import com.dellivery.persistence.ConversationEntity;
import com.dellivery.persistence.ConversationRepository;
import com.dellivery.persistence.NdrIngestionService;
import com.dellivery.persistence.TenantService;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Orchestrates evaluation startup and message turns without accepting tenant or credential fields on turns. */
@Service
public class EvaluationConversationService {

    private final EvaluationCredentialService credentialService;
    private final TenantService tenantService;
    private final NdrIngestionService ingestionService;
    private final ConversationRepository conversationRepository;
    private final ConversationAgentService agentService;

    public EvaluationConversationService(EvaluationCredentialService credentialService,
            TenantService tenantService, NdrIngestionService ingestionService,
            ConversationRepository conversationRepository, ConversationAgentService agentService) {
        this.credentialService = credentialService;
        this.tenantService = tenantService;
        this.ingestionService = ingestionService;
        this.conversationRepository = conversationRepository;
        this.agentService = agentService;
    }

    public StartedConversation start(String awb, String apiKey) {
        validateStartInput(awb, apiKey);
        String tenantId = credentialService.tenantIdFor(apiKey);
        tenantService.register(tenantId, "Evaluation tenant");
        UUID conversationId = ingestionService.ingestOpenNdrForAwb(tenantId, awb, apiKey);
        ConversationEntity conversation = conversationRepository.findByTenantIdAndId(tenantId, conversationId)
                .orElseThrow(ConversationNotFoundException::new);
        conversation.setTmsCredentialCiphertext(credentialService.encrypt(apiKey));
        conversationRepository.save(conversation);
        String openingMessage = agentService.initializeOpeningMessage(tenantId, conversationId);
        return new StartedConversation(conversationId, openingMessage);
    }

    public String sendMessage(UUID conversationId, String text) {
        if (conversationId == null || text == null || text.isBlank() || text.length() > 4000) {
            throw new IllegalArgumentException("A conversation ID and message text are required");
        }
        ConversationEntity conversation = conversationRepository.findById(conversationId)
                .orElseThrow(ConversationNotFoundException::new);
        String apiKey = credentialService.decrypt(conversation.getTmsCredentialCiphertext());
        String derivedTenantId = credentialService.tenantIdFor(apiKey);
        if (!derivedTenantId.equals(conversation.getTenantId())) {
            throw new ConversationNotFoundException();
        }
        String internalMessageId = "eval-" + UUID.randomUUID();
        var response = agentService.handleMessage(conversationId,
                new ConversationMessageRequest(conversation.getTenantId(), internalMessageId, text), apiKey);
        return response.assistantMessage();
    }

    private void validateStartInput(String awb, String apiKey) {
        if (awb == null || awb.isBlank() || awb.length() > 128
                || apiKey == null || apiKey.isBlank() || apiKey.length() > 4096) {
            throw new IllegalArgumentException("AWB and TMS API key are required");
        }
    }

    public record StartedConversation(UUID conversationId, String openingMessage) { }
}
