package com.dellivery.api.dev;

import com.dellivery.persistence.NdrIngestionService;
import com.dellivery.persistence.NdrIngestionSummary;
import com.dellivery.persistence.TenantService;
import com.dellivery.persistence.TenantSummary;
import com.dellivery.persistence.TenantSummaryService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dev/tenants")
@Profile("local")
public class TenantDevController {

    private final TenantService tenantService;
    private final TenantSummaryService summaryService;
    private final NdrIngestionService ingestionService;

    public TenantDevController(TenantService tenantService, TenantSummaryService summaryService,
            NdrIngestionService ingestionService) {
        this.tenantService = tenantService;
        this.summaryService = summaryService;
        this.ingestionService = ingestionService;
    }

    @PostMapping
    public TenantRegistrationResponse register(@Valid @RequestBody TenantRegistrationRequest request) {
        var tenant = tenantService.register(request.tenantId(), request.displayName());
        return new TenantRegistrationResponse(tenant.getTenantId(), tenant.getDisplayName(), tenant.isActive());
    }

    @GetMapping("/{tenantId}/summary")
    public TenantSummary summary(@PathVariable String tenantId) {
        return summaryService.getSummary(tenantId);
    }

    @PostMapping("/{tenantId}/tms/ingest")
    public NdrIngestionSummary ingest(@PathVariable String tenantId) {
        return ingestionService.ingestOpenNdr(tenantId);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<DevErrorResponse> badRequest() {
        return ResponseEntity.badRequest().body(new DevErrorResponse("Invalid local development request"));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<DevErrorResponse> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new DevErrorResponse("Local development operation failed"));
    }

    public record DevErrorResponse(String error) { }
}
