package com.dellivery.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface PersistentIdempotencyKeyRepository extends Repository<PersistentIdempotencyKeyEntity, UUID> {

    <S extends PersistentIdempotencyKeyEntity> S save(S entity);

    <S extends PersistentIdempotencyKeyEntity> S saveAndFlush(S entity);

    Optional<PersistentIdempotencyKeyEntity> findByTenantIdAndIdempotencyKey(String tenantId, String idempotencyKey);
}
