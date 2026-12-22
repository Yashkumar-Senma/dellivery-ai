package com.dellivery.api.dev;

import com.dellivery.persistence.NdrIngestionService;
import com.dellivery.persistence.NdrIngestionSummary;
import com.dellivery.persistence.TenantNotFoundException;
import com.dellivery.persistence.TenantService;
import com.dellivery.persistence.TenantSummary;
import com.dellivery.persistence.TenantSummaryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Local-only operational routes for exercising real NDR ingestion and persisted summaries. */
@RestController
@RequestMapping("/api/dev/ndr")
@Profile("local")
public class NdrDevController {

    private static final String LOCAL_TENANT_ID = "local-dev";
    private static final String LOCAL_TENANT_NAME = "Local Development";

    private final NdrIngestionService ingestionService;
    private final TenantSummaryService summaryService;
    private final TenantService tenantService;
    private final String configuredTenantId;

    public NdrDevController(NdrIngestionService ingestionService, TenantSummaryService summaryService,
            TenantService tenantService,
            @Value("${dellivery.ingestion.polling.tenant-id:}") String configuredTenantId) {
        this.ingestionService = ingestionService;
        this.summaryService = summaryService;
        this.tenantService = tenantService;
        this.configuredTenantId = configuredTenantId;
    }

    @PostMapping("/sync")
    public NdrIngestionSummary sync(
            @RequestParam(name = "pageLimit", defaultValue = "50") int pageLimit) {
        String tenantId = resolveTenantId();
        return ingestionService.ingestOpenNdr(tenantId, pageLimit);
    }

    @GetMapping("/summary")
    public TenantSummary summary() {
        return summaryService.getSummary(resolveTenantId());
    }

    private String resolveTenantId() {
        if (configuredTenantId == null || configuredTenantId.isBlank()) {
            tenantService.register(LOCAL_TENANT_ID, LOCAL_TENANT_NAME);
            return LOCAL_TENANT_ID;
        }
        return configuredTenantId.trim();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<DevNdrErrorResponse> badRequest() {
        return ResponseEntity.badRequest().body(new DevNdrErrorResponse("Invalid NDR sync request"));
    }

    @ExceptionHandler(TenantNotFoundException.class)
    public ResponseEntity<DevNdrErrorResponse> tenantNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new DevNdrErrorResponse("NDR tenant was not found"));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<DevNdrErrorResponse> syncUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new DevNdrErrorResponse("NDR sync is unavailable"));
    }

    public record DevNdrErrorResponse(String error) { }
}
