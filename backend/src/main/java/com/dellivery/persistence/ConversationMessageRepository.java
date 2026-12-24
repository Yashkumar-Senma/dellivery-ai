package com.dellivery.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ConversationMessageRepository
        extends Repository<ConversationMessageEntity, UUID> {

    <S extends ConversationMessageEntity> S save(S entity);

    boolean existsByTenantIdAndConversationIdAndMessageIdAndRole(
            String tenantId,
            UUID conversationId,
            String messageId,
            String role);

    Optional<ConversationMessageEntity>
            findFirstByTenantIdAndConversationIdAndMessageIdAndRoleOrderByCreatedAtDesc(
                    String tenantId,
                    UUID conversationId,
                    String messageId,
                    String role);

    @Query("""
            SELECT m
            FROM ConversationMessageEntity m
            WHERE m.tenantId = :tenantId
              AND m.conversationId = :conversationId
            ORDER BY
                m.createdAt ASC,
                m.messageId ASC,
                CASE
                    WHEN m.role = 'USER' THEN 0
                    ELSE 1
                END ASC,
                m.id ASC
            """)
    List<ConversationMessageEntity>
            findAllByTenantIdAndConversationIdOrderByCreatedAtAscIdAsc(
                    @Param("tenantId") String tenantId,
                    @Param("conversationId") UUID conversationId);
}