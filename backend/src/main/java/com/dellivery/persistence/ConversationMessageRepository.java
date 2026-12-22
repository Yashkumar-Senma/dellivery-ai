package com.dellivery.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ConversationMessageRepository extends Repository<ConversationMessageEntity, UUID> {

    <S extends ConversationMessageEntity> S save(S entity);

    boolean existsByTenantIdAndConversationIdAndMessageIdAndRole(
            String tenantId, UUID conversationId, String messageId, String role);

    Optional<ConversationMessageEntity> findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
            String tenantId, UUID conversationId, String messageId, String role);

    List<ConversationMessageEntity> findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
            String tenantId, UUID conversationId);
}
