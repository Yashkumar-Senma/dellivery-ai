package com.dellivery.persistence;

import java.util.UUID;
import java.util.Optional;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface ConversationRepository extends Repository<ConversationEntity, UUID> {

    <S extends ConversationEntity> S save(S entity);

    boolean existsByTenantIdAndNdrCaseId(String tenantId, UUID ndrCaseId);

    Optional<ConversationEntity> findByTenantIdAndId(String tenantId, UUID id);

    Optional<ConversationEntity> findById(UUID id);

    Optional<ConversationEntity> findByTenantIdAndNdrCaseId(String tenantId, UUID ndrCaseId);

    List<ConversationEntity> findAllByTenantId(String tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select conversation from ConversationEntity conversation where conversation.tenantId = :tenantId and conversation.id = :id")
    Optional<ConversationEntity> findTenantConversationForUpdate(
            @Param("tenantId") String tenantId, @Param("id") UUID id);

    long countByTenantId(String tenantId);

    @Query("""
        select c from ConversationEntity c
        where c.state = 'OPEN'
        and c.workflowStatus = 'ACTIVE'
        and c.humanTakeover = false
        and c.reminderSentAt is null
        and c.lastCustomerMessageAt is null
        and c.createdAt <= :cutoff
        order by c.createdAt asc
        """)
    List<ConversationEntity> findReminderCandidates(
            @Param("cutoff") java.time.Instant cutoff,
            org.springframework.data.domain.Pageable pageable);


    long countByTenantIdAndWorkflowStatus(
            String tenantId, String workflowStatus);

    long countByTenantIdAndState(
            String tenantId, String state);

    long countByTenantIdAndHumanTakeoverTrue(
            String tenantId);

    long countByTenantIdAndReminderSentAtIsNotNull(
            String tenantId);

    @Query("""
        select c.workflowStatus, count(c)
        from ConversationEntity c
        where c.tenantId = :tenantId
        group by c.workflowStatus
        """)
    List<Object[]> countGroupedByWorkflowStatus(
            @Param("tenantId") String tenantId);

    @Query("""
        select c.language, count(c)
        from ConversationEntity c
        where c.tenantId = :tenantId
        group by c.language
        """)
    List<Object[]> countGroupedByLanguage(
            @Param("tenantId") String tenantId);

}
