package com.dellivery.persistence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "dellivery.ingestion.polling.enabled", havingValue = "true")
public class NdrPollingScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NdrPollingScheduler.class);
    private final NdrIngestionService ingestionService;
    private final String tenantId;

    public NdrPollingScheduler(NdrIngestionService ingestionService,
            @Value("${dellivery.ingestion.polling.tenant-id:}") String tenantId) {
        this.ingestionService = ingestionService;
        this.tenantId = tenantId;
    }

    @Scheduled(fixedDelayString = "${dellivery.ingestion.polling.fixed-delay:PT5M}")
    public void pollConfiguredTenant() {
        if (tenantId == null || tenantId.isBlank()) {
            LOGGER.warn("Scheduled NDR ingestion is enabled but no tenant is configured");
            return;
        }
        try {
            ingestionService.ingestOpenNdr(tenantId);
        } catch (RuntimeException exception) {
            // Avoid logging exception details: integrations may include customer-controlled data.
            LOGGER.warn("Scheduled NDR ingestion failed; diagnostic details are suppressed");
        }
    }
}
