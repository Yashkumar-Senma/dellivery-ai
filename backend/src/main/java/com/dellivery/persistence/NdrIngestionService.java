package com.dellivery.persistence;

import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.NdrEventDto;
import com.dellivery.tms.dto.NdrPage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.LongAdder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Ingests pages in independent tenant-locked transactions so the feed is not buffered in memory. */
@Service
public class NdrIngestionService {

    private final TmsClient tmsClient;
    private final TenantRepository tenantRepository;
    private final ShipmentRepository shipmentRepository;
    private final NdrCaseRepository ndrCaseRepository;
    private final ConversationRepository conversationRepository;
    private final ShipmentTimelineRepository timelineRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate pageTransaction;
    private final int pageSize;

    public NdrIngestionService(TmsClient tmsClient, TenantRepository tenantRepository,
            ShipmentRepository shipmentRepository, NdrCaseRepository ndrCaseRepository,
            ConversationRepository conversationRepository, ShipmentTimelineRepository timelineRepository,
            ObjectMapper objectMapper, PlatformTransactionManager transactionManager,
            @Value("${dellivery.ingestion.polling.page-size:50}") int pageSize) {
        this.tmsClient = tmsClient;
        this.tenantRepository = tenantRepository;
        this.shipmentRepository = shipmentRepository;
        this.ndrCaseRepository = ndrCaseRepository;
        this.conversationRepository = conversationRepository;
        this.timelineRepository = timelineRepository;
        this.objectMapper = objectMapper;
        this.pageTransaction = new TransactionTemplate(transactionManager);
        this.pageTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.pageSize = pageSize;
    }

    public NdrIngestionSummary ingestOpenNdr(String tenantId) {
        return ingestOpenNdr(tenantId, pageSize);
    }

    public NdrIngestionSummary ingestOpenNdr(String tenantId, int requestedPageSize) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("Tenant identifier is required");
        }
        if (requestedPageSize < 1 || requestedPageSize > 500) {
            throw new IllegalArgumentException("Page limit must be between 1 and 500");
        }
        if (tenantRepository.findById(tenantId).filter(TenantEntity::isActive).isEmpty()) {
            throw new TenantNotFoundException();
        }
        LongAdder eventCount = new LongAdder();
        LongAdder newCases = new LongAdder();
        LongAdder updatedCases = new LongAdder();
        int[] pageCount = {0};

        tmsClient.forEachNdrPage("open", requestedPageSize, null, page -> {
            PageCounts counts = pageTransaction.execute(status -> persistPage(tenantId, page));
            if (counts == null) {
                throw new IllegalStateException("NDR page transaction returned no result");
            }
            pageCount[0]++;
            eventCount.add(counts.events());
            newCases.add(counts.created());
            updatedCases.add(counts.updated());
        });
        return new NdrIngestionSummary(tenantId, pageCount[0], eventCount.sum(), newCases.sum(), updatedCases.sum());
    }

    /** Fetches and persists only the requested AWB's open NDR using an explicit evaluator credential. */
    public UUID ingestOpenNdrForAwb(String tenantId, String awb, String apiKey) {
        if (tenantId == null || tenantId.isBlank() || awb == null || awb.isBlank()) {
            throw new IllegalArgumentException("Tenant identifier and AWB are required");
        }
        if (tenantRepository.findById(tenantId).filter(TenantEntity::isActive).isEmpty()) {
            throw new TenantNotFoundException();
        }
        NdrPage page = tmsClient.getNdrPage("open", 1, 50, awb, apiKey);
        var targetEvent = page == null || page.data() == null ? null : page.data().stream()
                .filter(event -> event != null && awb.equals(event.awb()))
                .findFirst()
                .orElse(null);
        if (targetEvent == null) {
            throw new NdrRecordNotFoundException();
        }
        NdrPage targetPage = new NdrPage(List.of(targetEvent), page.page(), page.perPage(), page.total(), null);
        PageCounts counts = pageTransaction.execute(status -> persistPage(tenantId, targetPage));
        if (counts == null) {
            throw new IllegalStateException("NDR page transaction returned no result");
        }
        NdrCaseEntity ndrCase = ndrCaseRepository.findByTenantIdAndNdrId(tenantId, targetEvent.ndrId())
                .orElseThrow(NdrRecordNotFoundException::new);
        return conversationRepository.findByTenantIdAndNdrCaseId(tenantId, ndrCase.getId())
                .orElseThrow(NdrRecordNotFoundException::new).getId();
    }

    private PageCounts persistPage(String tenantId, NdrPage page) {
        tenantRepository.findActiveForUpdate(tenantId)
                .orElseThrow(() -> new TenantNotFoundException());
        long created = 0;
        long updated = 0;
        var events = page.data() == null ? java.util.List.<NdrEventDto>of() : page.data();
        for (NdrEventDto event : events) {
            validateEvent(event);
            Instant now = Instant.now();
            ShipmentEntity shipment = shipmentRepository.findByTenantIdAndAwb(tenantId, event.awb())
                    .orElseGet(() -> new ShipmentEntity(tenantId, event.awb(), now));
            // Initialize status from the open NDR feed.
            // Preserve previously recorded shipment outcomes.
            if (shipment.getStatus() == null || shipment.getStatus().isBlank()) {
                shipment.setStatus("NDR");
            }

            if (event.brand() != null) shipment.setBrand(event.brand());
            if (event.paymentMode() != null) shipment.setPaymentMode(event.paymentMode());
            if (event.codAmount() != null) shipment.setCodAmount(event.codAmount());
            shipment.setLastSeenAt(now);
            shipment = shipmentRepository.save(shipment);
                var shipmentId = shipment.getId();

            var existing = ndrCaseRepository.findByTenantIdAndNdrId(tenantId, event.ndrId());
            NdrCaseEntity ndrCase = existing.orElseGet(
                    () -> new NdrCaseEntity(tenantId, event.ndrId(), shipmentId, now));
            if (existing.isEmpty()) created++; else updated++;
            ndrCase.setBrand(event.brand());
            ndrCase.setReasonCode(event.reasonCode());
            ndrCase.setCourierRemark(event.courierRemark());
            ndrCase.setAttemptNo(event.attemptNo());
            ndrCase.setAttemptedAt(event.attemptedAt() == null ? null : event.attemptedAt().toInstant());
            ndrCase.setPaymentMode(event.paymentMode());
            ndrCase.setCodAmount(event.codAmount());
            ndrCase.setCustomerData(toJson(event.customer()));
            ndrCase.setAddressData(toJson(event.address()));
            ndrCase.setItemsData(toJson(event.items()));
            ndrCase.setLastSeenAt(now);
            ndrCase = ndrCaseRepository.save(ndrCase);

            if (!conversationRepository.existsByTenantIdAndNdrCaseId(tenantId, ndrCase.getId())) {
                conversationRepository.save(new ConversationEntity(tenantId, ndrCase.getId(), now));
            }
            String eventKey = "ndr:" + event.ndrId();
            if (!timelineRepository.existsByTenantIdAndShipmentIdAndEventKey(
                    tenantId, shipment.getId(), eventKey)) {
                String description = event.reasonCode() == null ? "NDR attempt" : event.reasonCode();
                timelineRepository.save(new ShipmentTimelineEventEntity(tenantId, shipment.getId(), eventKey,
                        "NDR_ATTEMPT", description, ndrCase.getAttemptedAt(), event.ndrId(), now));
            }
        }
        return new PageCounts(events.size(), created, updated);
    }

    private void validateEvent(NdrEventDto event) {
        if (event == null || event.ndrId() == null || event.ndrId().isBlank()
                || event.awb() == null || event.awb().isBlank()) {
            throw new IllegalArgumentException("TMS returned an NDR event without required identifiers");
        }
    }

    private String toJson(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize TMS event fields");
        }
    }

    private record PageCounts(long events, long created, long updated) { }
}
