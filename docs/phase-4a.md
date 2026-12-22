# Phase 4A: confirmed RTO, prepaid and opt-out

Base: source archive from local commit 334ed2e. Apply only the files in the update archive. No API shape changes.

## Flow
- RTO/refusal: ask for explicit confirmation; only an exact affirmative response can execute the persisted RTO write. Rejecting the confirmation cancels the proposal.
- Prepaid: request an explicit confirmation before changing payment mode. After a successful request, keep the conversation open for reattempt collection; do not claim money was received.
- Abuse: a classified abusive message closes the current chat without a TMS outcome write.
- STOP: request a tenant-scoped TMS opt-out with a stable shipment key. Suppress local chat even if retries run out. STOP_PENDING means local closure succeeded but TMS sync is not verified; a repeated STOP retries the same key. Automatic reconciliation and customer-wide suppression across different shipments remain TODO.
- All new mutation paths reuse the evaluator API key and the existing durable idempotency service. No credentials are added to files.

V4 extends the database check constraint for new workflow statuses without editing previous Flyway migrations. Two existing tests use the India time zone and avoid Sundays. Five new tests exercise the real evaluation HTTP contract with mocked TMS and classification.

## Validation on Windows
From the project root:
    mvn -f backend/pom.xml clean test

Expected if tests pass: 41 tests, 0 failures. This is a target, not a verified result; Maven was not available in the source-review environment. Test live flows only with synthetic sandbox records.

## Remaining
The address opening is intentionally a support message until safe address collection and pincode validation are implemented. Language-specific response templates, robust PII redaction before AI prompts, reminders, ops takeover/metrics, payment restrictions per brand, and end-to-end deployment remain incomplete. The original classifier still receives raw user text for non-fast-path requests: do not test with real customer PII. TMS API semantics were taken from the existing typed client and must be confirmed with live sandbox tests. Existing idempotency retry behavior does not provide cross-conversation shipment-wide locking for all possible actions. The discovery note is a working draft that includes earlier documented kickoff findings and should be checked against the original brief before submitting.
