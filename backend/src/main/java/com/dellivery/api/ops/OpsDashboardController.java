package com.dellivery.api.ops;

import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ops")
@ConditionalOnProperty(
        name = "dellivery.ops.enabled",
        havingValue = "true")
public class OpsDashboardController {

    private final OpsTenantAuthorization authorization;
    private final OpsDashboardService dashboardService;
    private final OpsConversationService conversationService;

    public OpsDashboardController(
            OpsTenantAuthorization authorization,
            OpsDashboardService dashboardService,
            OpsConversationService conversationService) {

        this.authorization = authorization;
        this.dashboardService = dashboardService;
        this.conversationService = conversationService;
    }

    @GetMapping("/summary")
    public OpsSummaryResponse summary(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer) {

        String tenantId = authorization.authorize(bearer);

        return dashboardService.getSummary(tenantId);
    }

    @GetMapping("/cases")
    public OpsCasePageResponse cases(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "20")
            int size,

            @RequestParam(required = false)
            String reasonCode) {

        String tenantId = authorization.authorize(bearer);

        return dashboardService.getCases(
                tenantId, page, size, reasonCode);
    }

    @GetMapping("/cases/{caseId}")
    public OpsCaseResponse caseDetails(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,

            @PathVariable UUID caseId) {

        String tenantId = authorization.authorize(bearer);

        return dashboardService.getCase(tenantId, caseId);
    }

    @GetMapping("/cases/{caseId}/timeline")
    public List<OpsTimelineResponse> timeline(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,

            @PathVariable UUID caseId) {

        String tenantId = authorization.authorize(bearer);

        return dashboardService.getTimeline(
                tenantId, caseId);
    }

    @GetMapping("/analytics")
    public OpsAnalyticsResponse analytics(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer) {

        String tenantId = authorization.authorize(bearer);

        return dashboardService.getAnalytics(tenantId);
    }

    @GetMapping("/conversations/{conversationId}")
    public OpsConversationResponse conversation(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,

            @PathVariable UUID conversationId) {

        String tenantId = authorization.authorize(bearer);

        return conversationService.getConversation(
                tenantId, conversationId);
    }

    @PostMapping("/conversations/{conversationId}/takeover")
    public OpsConversationResponse takeover(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,

            @PathVariable UUID conversationId) {

        String tenantId = authorization.authorize(bearer);

        return conversationService.activateTakeover(
                tenantId, conversationId);
    }

    @PostMapping("/conversations/{conversationId}/release")
    public OpsConversationResponse release(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,

            @PathVariable UUID conversationId) {

        String tenantId = authorization.authorize(bearer);

        return conversationService.releaseTakeover(
                tenantId, conversationId);
    }
}