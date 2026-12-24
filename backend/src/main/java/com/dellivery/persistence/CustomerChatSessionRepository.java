package com.dellivery.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface CustomerChatSessionRepository
        extends Repository<CustomerChatSessionEntity, UUID> {

    <S extends CustomerChatSessionEntity> S save(S entity);

    Optional<CustomerChatSessionEntity> findByTokenHash(
            String tokenHash);

    List<CustomerChatSessionEntity>
            findAllByTenantIdAndConversationId(
                    String tenantId,
                    UUID conversationId);
}
