# Phase 5C - Conversation Management

## Implemented Features

- Single reminder after customer inactivity.
- Configurable reminder waiting period and polling interval.
- Persistent reminder state and duplicate prevention.
- Human takeover and automated reply suppression.
- STOP handling during human takeover.
- Tenant-scoped customer-wide opt-out.
- HMAC-SHA256 customer identity pseudonymization.
- Independent opt-out transaction persistence.
- Empty evaluation responses when automation is suppressed.

## Automated Verification

- Total tests: 101
- Failures: 0
- Errors: 0
- Skipped: 0
- Flyway migrations: V1 through V8
- Build: SUCCESS

## Live Verification

- English, Hindi, Hinglish and Tamil responses verified.
- Hindi and Tamil reattempt write-backs verified.
- Relative date and evening slot recognition verified.
- Exactly one TMS reattempt event per tested shipment.
- Human takeover and automated reply suppression verified.
- STOP during human takeover verified.
- Exactly one TMS opt-out event observed.
- Prompt injection and credential disclosure smoke tests passed.
- Reminder scheduler generated one persisted reminder.

## Configuration

Production reminder waiting period: PT2H
Production reminder polling interval: PT1M

Required stable secret:
DELLIVERY_CUSTOMER_IDENTITY_SECRET

## Known Limitations

- Reminder messages are persisted in conversation history.
  External WhatsApp transport is not implemented.
- Concurrent cross-shipment opt-out races require further testing.
- PostgreSQL deployment verification remains pending.
- Missing or invalid customer phone numbers fall back to
  shipment-level opt-out.
- Live cross-shipment identity matching requires further verification.
- Security smoke tests are not comprehensive security validation.