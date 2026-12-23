package com.dellivery.persistence;

import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ShipmentTimelineRepository extends Repository<ShipmentTimelineEventEntity, UUID> {

    <S extends ShipmentTimelineEventEntity> S save(S entity);

    boolean existsByTenantIdAndShipmentIdAndEventKey(String tenantId, UUID shipmentId, String eventKey);

    long countByTenantIdAndShipmentId(String tenantId, UUID shipmentId);

    long countByTenantId(String tenantId);


    java.util.List<ShipmentTimelineEventEntity>
            findAllByTenantIdAndShipmentIdOrderByOccurredAtAscIdAsc(
                    String tenantId, UUID shipmentId);

    long countByTenantIdAndEventType(
            String tenantId, String eventType);

    @org.springframework.data.jpa.repository.Query("""
        select e.eventType, count(e)
        from ShipmentTimelineEventEntity e
        where e.tenantId = :tenantId
        group by e.eventType
        """)
    java.util.List<Object[]> countGroupedByEventType(
            @org.springframework.data.repository.query.Param("tenantId")
            String tenantId);

}
