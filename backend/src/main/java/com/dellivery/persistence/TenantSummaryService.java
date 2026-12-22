package com.dellivery.persistence;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantSummaryService {

    private final TenantRepository tenantRepository;
    private final NdrCaseRepository ndrCaseRepository;
    private final ShipmentRepository shipmentRepository;
    private final ConversationRepository conversationRepository;
    private final ShipmentTimelineRepository timelineRepository;

    public TenantSummaryService(TenantRepository tenantRepository, NdrCaseRepository ndrCaseRepository,
            ShipmentRepository shipmentRepository, ConversationRepository conversationRepository,
            ShipmentTimelineRepository timelineRepository) {
        this.tenantRepository = tenantRepository;
        this.ndrCaseRepository = ndrCaseRepository;
        this.shipmentRepository = shipmentRepository;
        this.conversationRepository = conversationRepository;
        this.timelineRepository = timelineRepository;
    }

    @Transactional(readOnly = true)
    public TenantSummary getSummary(String tenantId) {
        if (!tenantRepository.existsById(tenantId)) {
            throw new TenantNotFoundException();
        }
        return new TenantSummary(tenantId, ndrCaseRepository.countByTenantId(tenantId),
                shipmentRepository.countByTenantId(tenantId),
                conversationRepository.countByTenantId(tenantId),
                timelineRepository.countByTenantId(tenantId));
    }
}
