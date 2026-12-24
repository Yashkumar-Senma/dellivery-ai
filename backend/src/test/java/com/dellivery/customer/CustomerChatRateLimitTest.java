package com.dellivery.customer;

import com.dellivery.persistence.CustomerChatSessionEntity;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CustomerChatRateLimitTest {

    private final Instant now =
            Instant.parse("2026-12-23T06:00:00Z");

    private CustomerChatSessionEntity newSession() {
        return new CustomerChatSessionEntity(
                "test-tenant",
                UUID.randomUUID(),
                "a".repeat(64),
                now,
                now.plusSeconds(3600));
    }

    @Test
    void allowsFirstTenMessages() {

        var session = newSession();

        for (int i = 0; i < 10; i++) {
            assertTrue(
                    session.tryConsumeMessage(now, 10));
        }
    }

    @Test
    void rejectsEleventhMessage() {

        var session = newSession();

        for (int i = 0; i < 10; i++) {
            session.tryConsumeMessage(now, 10);
        }

        assertFalse(
                session.tryConsumeMessage(now, 10));
    }

    @Test
    void rejectsBeforeWindowExpires() {

        var session = newSession();

        assertTrue(session.tryConsumeMessage(now, 1));

        assertFalse(
                session.tryConsumeMessage(
                        now.plusSeconds(59), 1));
    }

    @Test
    void resetsAfterSixtySeconds() {

        var session = newSession();

        assertTrue(session.tryConsumeMessage(now, 1));

        assertTrue(
                session.tryConsumeMessage(
                        now.plusSeconds(60), 1));
    }

    @Test
    void sessionsHaveIndependentLimits() {

        var first = newSession();
        var second = newSession();

        assertTrue(first.tryConsumeMessage(now, 1));
        assertFalse(first.tryConsumeMessage(now, 1));

        assertTrue(second.tryConsumeMessage(now, 1));
    }

    @Test
    void rejectsInvalidLimit() {

        var session = newSession();

        assertThrows(
                IllegalArgumentException.class,
                () -> session.tryConsumeMessage(now, 0));
    }
}