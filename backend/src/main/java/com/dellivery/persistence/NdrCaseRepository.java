package com.dellivery.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface NdrCaseRepository extends Repository<NdrCaseEntity, UUID> {

    <S extends NdrCaseEntity> S save(S entity);

    Optional<NdrCaseEntity> findByTenantIdAndNdrId(String tenantId, String ndrId);

    Optional<NdrCaseEntity> findByTenantIdAndId(String tenantId, UUID id);

    long countByTenantId(String tenantId);
}
