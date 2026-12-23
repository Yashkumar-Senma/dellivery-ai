package com.dellivery.agent;

import com.dellivery.persistence.ConversationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "dellivery.reminder.enabled",
        havingValue = "true")
public class ConversationReminderScheduler {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(ConversationReminderScheduler.class);

    private final ConversationRepository repository;
    private final ConversationAgentService agentService;
    private final Clock clock;
    private final Duration waitingPeriod;

    public ConversationReminderScheduler(
            ConversationRepository repository,
            ConversationAgentService agentService,
            Clock clock,
            @Value("${dellivery.reminder.waiting-period:PT2H}")
            Duration waitingPeriod) {

        if (waitingPeriod.isNegative() || waitingPeriod.isZero()) {
            throw new IllegalArgumentException(
                    "Reminder waiting period must be positive");
        }

        this.repository = repository;
        this.agentService = agentService;
        this.clock = clock;
        this.waitingPeriod = waitingPeriod;
    }

    @Scheduled(
        fixedDelayString = "${dellivery.reminder.fixed-delay:PT1M}")
    public void processReminders() {

        Instant cutoff = clock.instant().minus(waitingPeriod);

        var candidates = repository.findReminderCandidates(
                cutoff, PageRequest.of(0, 100));

        for (var conversation : candidates) {
            try {
                agentService.sendReminder(
                        conversation.getTenantId(),
                        conversation.getId(),
                        cutoff);
            } catch (RuntimeException exception) {
                LOGGER.warn(
                    "Reminder processing failed; details suppressed");
            }
        }
    }
}