# Phase 4B: Address correction and pincode verification

Apply on top of the verified Phase 4A (41 passing Maven tests).

## Supported input
- Address: 12 Example Road; City: Pune; Pincode: 411001; Landmark: near Example Park
- My new address is 12 Example Road, Pune 411001, near Example Park
- Separate replies giving street, city, pincode and optional landmark.
- Landmark-only input such as "near Example Park" uses the existing TMS address when those fields are available and asks for confirmation.

Address-related text is routed before the model call. A pending address persists across turns. V5 adds nullable draft fields and the new workflow states, preserving earlier Flyway migrations. Validate six digits with nonzero first digit locally, then verify valid/serviceable through TMS using the evaluator credential. Verify again when the customer explicitly confirms. The application writes a single confirmed address per conversation using a persistent idempotency key and sanitized timeline event. After success another delivery date can be requested. No automatic reattempt is promised by the address update.

STOP detection is restricted to command-like phrases in English so "near the bus stop" does not trigger opt-out. Exact STOP is still handled immediately. Existing Hindi/Tamil opt-out checks are unchanged.

## Validation
Run mvn -f backend/pom.xml clean test. Added five eval-contract tests: confirmed update once, unserviceable pincode correction, invalid format and rejection, multi-turn collection, landmark-only correction. Target: 46 tests passing. The entire Maven suite has not been run in the review environment. A standalone parser smoke test with a minimal AddressUpdateRequest stand-in passed five assertions; Java syntax was checked separately.

## Limits
Parsing is intentionally deterministic, not a general multilingual address recognizer. Ambiguous or unrecognized formats need labeled fields or clarification. Customer address text bypasses Bedrock in the recognized address workflow, but the application's general PII masking is still incomplete and raw chat/address data is stored in the database; use synthetic data only. No location inference or geocoding. Pincode serviceability does not prove that city and street are correct. Repeated address corrections after the first successful write require ops support; no new key is generated for changed payloads. TMS behavior must still be verified live using a sandbox tenant. Address-specific abuse detection, local-language response templates, automatic opt-out reconciliation, reminders, authenticated ops/customer interfaces and production deployment remain outstanding.
