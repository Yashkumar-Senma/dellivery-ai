package com.dellivery.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface NdrCaseRepository extends Repository<NdrCaseEntity, UUID> {

    <S extends NdrCaseEntity> S save(S entity);

    Optional<NdrCaseEntity> findByTenantIdAndNdrId(String tenantId, String ndrId);

    Optional<NdrCaseEntity> findByTenantIdAndId(String tenantId, UUID id);

    long countByTenantId(String tenantId);


    org.springframework.data.domain.Page<NdrCaseEntity>
            findAllByTenantIdOrderByAttemptedAtDesc(
                    String tenantId,
                    org.springframework.data.domain.Pageable pageable);

    org.springframework.data.domain.Page<NdrCaseEntity>
            findAllByTenantIdAndReasonCodeOrderByAttemptedAtDesc(
                    String tenantId,
                    String reasonCode,
                    org.springframework.data.domain.Pageable pageable);

    long countByTenantIdAndReasonCode(
            String tenantId, String reasonCode);

    @org.springframework.data.jpa.repository.Query("""
        select n.reasonCode, count(n)
        from NdrCaseEntity n
        where n.tenantId = :tenantId
        group by n.reasonCode
        """)
    java.util.List<Object[]> countGroupedByReason(
            @org.springframework.data.repository.query.Param("tenantId")
            String tenantId);

}
