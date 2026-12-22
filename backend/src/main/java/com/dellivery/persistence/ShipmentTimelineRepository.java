package com.dellivery.persistence;

import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ShipmentTimelineRepository extends Repository<ShipmentTimelineEventEntity, UUID> {

    <S extends ShipmentTimelineEventEntity> S save(S entity);

    boolean existsByTenantIdAndShipmentIdAndEventKey(String tenantId, UUID shipmentId, String eventKey);

    long countByTenantIdAndShipmentId(String tenantId, UUID shipmentId);

    long countByTenantId(String tenantId);
}
