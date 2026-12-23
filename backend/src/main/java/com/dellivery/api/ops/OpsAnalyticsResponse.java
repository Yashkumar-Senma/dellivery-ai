package com.dellivery.api.ops;

import java.util.Map;

public record OpsAnalyticsResponse(
        Map<String, Long> reasonBreakdown,
        Map<String, Long> workflowBreakdown,
        Map<String, Long> languageBreakdown,
        Map<String, Long> eventBreakdown
) {
}