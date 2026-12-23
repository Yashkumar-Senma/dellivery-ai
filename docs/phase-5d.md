# Phase 5D - Secure Payment Link Integration

## Objective

Allow customers to request conversion from cash on
delivery to prepaid and receive the official payment
link returned by the TMS sandbox.

## Implemented Features

- Explicit customer confirmation before payment-mode update.
- Tenant-scoped TMS API credentials.
- Persistent idempotency for payment-mode write-backs.
- Payment link extraction from the shipment response.
- HTTPS and trusted hostname validation.
- Shipment-specific payment URL validation.
- Rejection of unexpected ports, query strings,
  fragments and embedded credentials.
- Multilingual payment-link responses.
- Maximum three logical shipment retrieval attempts.
- 500 ms delay between retrieval attempts.
- Safe fallback when the payment link is unavailable.
- Diagnostic logging without payment URLs or credentials.
- No claim that payment has been completed.

## Live Verification

Date: 23 December 2026

- AWB: DLVSFFE9D967
- Payment mode: PREPAID_PENDING
- Official payment link matches TMS: true
- PAYMENT_LINK_SENT events: 1
- Customer confirmation: successful
- Payment link retrieval: successful on attempt 1

## Automated Verification

- Total tests: 122
- Failures: 0
- Errors: 0
- Skipped: 0
- Database migrations: 8
- Evaluation contract tests: 24
- Payment link validator tests: 13
- Build result: SUCCESS

Retry regression tests verify delayed availability,
temporary read failures and bounded retry exhaustion.

## Limitations

- Payment links belong to the TMS sandbox.
- Actual payment processing is outside the application.
- PREPAID_PENDING does not indicate successful payment.
- The underlying TMS client has its own retry policy.
  Actual HTTP attempts may exceed three.
- Retrieval retries may increase response latency and
  hold the conversation transaction open longer.
- PostgreSQL deployment verification remains pending.

## Status

Phase 5D implementation and verification completed.