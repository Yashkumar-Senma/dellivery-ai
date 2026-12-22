package com.dellivery.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ShipmentRepository extends Repository<ShipmentEntity, UUID> {

    <S extends ShipmentEntity> S save(S entity);

    Optional<ShipmentEntity> findByTenantIdAndAwb(String tenantId, String awb);

    Optional<ShipmentEntity> findByTenantIdAndId(String tenantId, UUID id);

    long countByTenantId(String tenantId);
}
