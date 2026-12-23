package com.dellivery.api.ops;

import com.dellivery.persistence.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class OpsDashboardService {

    private final NdrCaseRepository ndrRepository;
    private final ShipmentRepository shipmentRepository;
    private final ConversationRepository conversationRepository;
    private final ShipmentTimelineRepository timelineRepository;

    public OpsDashboardService(
            NdrCaseRepository ndrRepository,
            ShipmentRepository shipmentRepository,
            ConversationRepository conversationRepository,
            ShipmentTimelineRepository timelineRepository) {

        this.ndrRepository = ndrRepository;
        this.shipmentRepository = shipmentRepository;
        this.conversationRepository = conversationRepository;
        this.timelineRepository = timelineRepository;
    }

    public OpsSummaryResponse getSummary(String tenantId) {

        return new OpsSummaryResponse(
                ndrRepository.countByTenantId(tenantId),
                shipmentRepository.countByTenantId(tenantId),
                conversationRepository.countByTenantId(tenantId),

                conversationRepository.countByTenantIdAndState(
                        tenantId, "OPEN"),

                conversationRepository.countByTenantIdAndState(
                        tenantId, "CLOSED"),

                conversationRepository.countByTenantIdAndWorkflowStatus(
                        tenantId, "COMPLETED"),

                conversationRepository
                        .countByTenantIdAndHumanTakeoverTrue(tenantId),

                shipmentRepository
                        .countByTenantIdAndOptedOutTrue(tenantId),

                conversationRepository
                        .countByTenantIdAndReminderSentAtIsNotNull(tenantId),

                timelineRepository.countByTenantId(tenantId)
        );
    }

    public OpsCasePageResponse getCases(
            String tenantId,
            int page,
            int size,
            String reasonCode) {

        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid pagination parameters");
        }

        PageRequest pageable = PageRequest.of(page, size);

        Page<NdrCaseEntity> result;

        if (reasonCode == null || reasonCode.isBlank()) {

            result = ndrRepository
                    .findAllByTenantIdOrderByAttemptedAtDesc(
                            tenantId, pageable);

        } else {

            result = ndrRepository
                    .findAllByTenantIdAndReasonCodeOrderByAttemptedAtDesc(
                            tenantId, reasonCode.trim(), pageable);
        }

        List<OpsCaseResponse> cases = result.getContent()
                .stream()
                .map(ndr -> toCaseResponse(tenantId, ndr))
                .toList();

        return new OpsCasePageResponse(
                cases,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    public OpsCaseResponse getCase(
            String tenantId, UUID caseId) {

        return toCaseResponse(
                tenantId, findCase(tenantId, caseId));
    }

    public List<OpsTimelineResponse> getTimeline(
            String tenantId, UUID caseId) {

        NdrCaseEntity ndr = findCase(tenantId, caseId);

        return timelineRepository
                .findAllByTenantIdAndShipmentIdOrderByOccurredAtAscIdAsc(
                        tenantId, ndr.getShipmentId())
                .stream()
                .map(event -> new OpsTimelineResponse(
                        event.getId(),
                        event.getEventType(),
                        event.getOccurredAt()
                ))
                .toList();
    }

    public OpsAnalyticsResponse getAnalytics(String tenantId) {

        return new OpsAnalyticsResponse(
                toCountMap(
                        ndrRepository.countGroupedByReason(tenantId)),

                toCountMap(
                        conversationRepository
                                .countGroupedByWorkflowStatus(tenantId)),

                toCountMap(
                        conversationRepository
                                .countGroupedByLanguage(tenantId)),

                toCountMap(
                        timelineRepository
                                .countGroupedByEventType(tenantId))
        );
    }

    private NdrCaseEntity findCase(
            String tenantId, UUID caseId) {

        return ndrRepository
                .findByTenantIdAndId(tenantId, caseId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "NDR case not found"));
    }

    private OpsCaseResponse toCaseResponse(
            String tenantId, NdrCaseEntity ndr) {

        ShipmentEntity shipment = shipmentRepository
                .findByTenantIdAndId(
                        tenantId, ndr.getShipmentId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Shipment not found"));

        ConversationEntity conversation = conversationRepository
                .findByTenantIdAndNdrCaseId(
                        tenantId, ndr.getId())
                .orElse(null);

        return new OpsCaseResponse(
                ndr.getId(),
                shipment.getId(),

                conversation == null
                        ? null : conversation.getId(),

                shipment.getAwb(),
                ndr.getBrand(),
                ndr.getReasonCode(),
                ndr.getAttemptNo(),
                ndr.getAttemptedAt(),
                shipment.getStatus(),
                shipment.getPaymentMode(),
                shipment.getCodAmount(),

                conversation == null
                        ? null : conversation.getState(),

                conversation == null
                        ? null : conversation.getWorkflowStatus(),

                conversation == null
                        ? null : conversation.getLanguage(),

                conversation != null
                        && conversation.isHumanTakeover(),

                Boolean.TRUE.equals(shipment.getOptedOut()),

                conversation == null
                        ? ndr.getLastSeenAt()
                        : conversation.getUpdatedAt()
        );
    }

    private Map<String, Long> toCountMap(List<Object[]> rows) {

        Map<String, Long> result = new LinkedHashMap<>();

        for (Object[] row : rows) {

            String key = row[0] == null
                    ? "UNKNOWN" : row[0].toString();

            long count = ((Number) row[1]).longValue();

            result.merge(key, count, Long::sum);
        }

        return result;
    }
}