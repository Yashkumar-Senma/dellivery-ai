package com.dellivery.api.ops;

public record OpsSummaryResponse(
        long totalNdrCases,
        long totalShipments,
        long totalConversations,
        long openConversations,
        long closedConversations,
        long completedWorkflows,
        long humanTakeovers,
        long optedOutShipments,
        long remindersSent,
        long timelineEvents
) {
}