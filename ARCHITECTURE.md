# Architecture

## Foundation overview

```text
React + Vite (5173)
      │  /api/* via Vite development proxy
      ▼
Spring Boot REST API (8080)
      │
      ├── Flyway migrations → tenant-scoped relational schema
      ├── local profile     → in-memory H2
      └── postgres profile  → PostgreSQL via environment variables
```

The frontend and backend are independently buildable projects in one Git repository. The web application calls the API using a relative `/api` path. Vite forwards that path to `http://localhost:8080` during development, avoiding browser CORS configuration for local development.

## Backend

- Base package: `com.dellivery`
- Runtime: Java 21 and Spring Boot 3.5.16
- Build: Maven
- `GET /api/health` returns JSON with `status: UP` and `application: Dellivery AI`.
- Spring Data JPA, Spring Validation, H2, and PostgreSQL drivers are available for the foundation.
- The default Spring profile is `local`; it uses in-memory H2 and enables the H2 console only for local development.
- The explicit `postgres` profile consumes `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, and `DB_PASSWORD`. No database credentials are committed.
- Flyway owns the schema for both profiles; Hibernate validates it rather than auto-mutating tables.
- TMS integration uses Spring `RestClient` with `TMS_BASE_URL` and `TMS_API_KEY` from environment-backed configuration. Credentials can also be supplied explicitly per client request.
- `TmsRateLimiter` enforces a rolling limit of 30 outbound attempts per 60 seconds for each API key; retries pass through the same limiter.
- `TmsRetryPolicy` retries HTTP 429, 5xx, and transient transport failures with bounded exponential backoff and jitter; 429 honors `Retry-After`. HTTP 4xx errors are not retried. Connect and read timeouts are configured.
- TMS pagination is exposed one page at a time through `TmsClient.forEachNdrPage`; it does not buffer a complete NDR listing.
- The local-only `GET /api/dev/tms/status` probe fetches one open NDR item and returns only connectivity plus total/page/per-page/next-page metadata.
- `TenantEntity`, `ShipmentEntity`, `NdrCaseEntity`, `ConversationEntity`, `ShipmentTimelineEventEntity`, and `PersistentIdempotencyKeyEntity` model ingestion and action-key state.
- NDR ingestion is page-incremental, with a separate transaction and a database lock on the tenant row per page. Unique `(tenant_id, ndr_id)` and `(tenant_id, awb)` keys deduplicate source events/shipments; composite tenant foreign keys keep conversation/timeline/case references within one tenant.
- `NdrIngestionService` initializes a shipment record, a conversation for each NDR case, and one timeline event per source NDR; nested customer/address/items source fields are retained in the NDR row as JSON text.
- Tenant-data repositories deliberately expose only tenant-filtered queries. The local-only tenant registration, count-summary, and manual-ingestion routes are intended for development and are not an authentication layer.
- `PersistentIdempotencyService` stores tenant-scoped key ownership, action, state, and a SHA-256 fingerprint, never the raw write payload. `PersistentTmsActionService` wraps each TMS write and suppresses completed matching replays.
- `NdrPollingScheduler` only exists when `DELLIVERY_POLLING_ENABLED=true`; its fixed delay, page size, and single target tenant are configurable. Polling remains off by default because the verified NDR contract does not identify tenant ownership.
- `ConversationAgentService` persists user/assistant turns, enforces the date → slot → confirmation state machine, handles STOP and confirmations before model classification, performs customer-confirmed reattempt, RTO, prepaid and address-update actions, and records their outcomes. Address parsing is local and pincode serviceability is verified using the TMS.
- `ConversationMessageEntity` stores messages under a composite tenant/conversation relation and unique client message IDs for replay. `ConversationEntity` now stores workflow state and pending date/slot.
- `BedrockConversationIntentClassifier` requests multilingual intent/date/slot JSON from Bedrock. Customer text is JSON-escaped in its prompt and invalid model output fails closed to `OTHER`; write safety does not depend on the classifier's confirmation output.
- The exact evaluation routes are `POST /api/eval/conversations` with `awb` and `tms_api_key`, and `POST /api/eval/conversations/{id}/messages` with `text`. Routes are default-disabled and enabled via `EVAL_ENABLED=true`; the evaluation encryption secret protects stored TMS credentials. They are a test interface, not general customer or ops authentication.
- Spring AI 1.1.0 is pinned through its BOM for dependency compatibility; the agent separates model-based classification and deterministic write authorization.
- Spring AI Bedrock Converse is configured for the global Claude Haiku 4.5 inference profile (`global.anthropic.claude-haiku-4-5-20251001-v1:0`) and the `AWS_REGION` environment value (default `us-east-1`). The AWS SDK default credential provider chain supplies credentials; no static key configuration is set.
- `BedrockAiService` calls the Spring AI `ChatModel` and avoids logging prompt/response values. The local-only `POST /api/dev/ai/test` performs one real invocation and is explicitly chargeable; automated tests replace the service/model with mocks and do not call AWS.

### TMS class responsibilities

- `TmsProperties` binds base URL, API key, timeout, retry, and rate-limit settings.
- `TmsClientConfiguration` creates the timeout-configured `RestClient`, limiter, retry policy, and client beans.
- `TmsClient` exposes typed read/write operations, explicit-credential overloads, incremental pagination, request validation, and stable idempotency-key handling.
- `TmsRateLimiter` applies a synchronized sliding window per API key before every attempt.
- `TmsRetryPolicy` classifies retryable statuses and transport failures, parses `Retry-After`, and applies bounded exponential backoff with jitter.
- `TmsClientException` reports sanitized client failures. `TmsHttpStatusException` carries only status and retry metadata internally; response bodies are not read or logged.
- `NdrPage` and `NdrEventDto` map paginated NDR data; `ShipmentDto` and `PincodeResponse` map lookup responses.
- `ReattemptRequest`, `AddressUpdateRequest`, `PaymentModeRequest`, `RtoRequest`, `OptOutRequest`, `AttemptSlot`, and `PaymentMode` model typed write contracts. Write keys are caller-owned and reused unchanged during retry.
- `TmsDevController` and `TmsStatusResponse` implement the local-profile diagnostic endpoint with an intentionally PII-free response.
- `NdrIngestionService` consumes pages incrementally and persists each page atomically, creating/deduplicating tenant records.
- `TenantService` registers/reactivates a tenant; `TenantSummaryService` provides tenant-filtered aggregate counts.
- `PersistentIdempotencyService` fingerprints and persists stable key usage; `PersistentTmsActionService` applies it to TMS write operations.
- `NdrPollingScheduler` is an opt-in fixed-delay poller for one configured tenant and never logs exception details.
- `ConversationAgentService` is the persisted conversation state machine and requires deterministic confirmation for mutations other than opt-out.
- `ConversationLanguage` selects and persists the customer reply language (English, Hindi, Hinglish, Tamil); it keeps the previous language for ambiguous short messages. `LocalizedReply` formats deterministic prompts and confirmed values without a translation-model call.
- `ConversationIntentClassifier` abstracts multilingual classification; `BedrockConversationIntentClassifier` uses `BedrockAiService` and fails closed on malformed output.
- `ConversationEvaluationController` provides the env-gated exact evaluator start/message contract.
- `BedrockAiProperties` binds the selected Bedrock model profile; `BedrockAiService` wraps Spring AI's configured Bedrock Converse `ChatModel`.
- `AiDevController` is local-profile-only and exposes the explicit connectivity invocation; request validation limits prompt length and its error responses do not leak AWS exception details.

## Frontend

- React 19 with JavaScript and Vite 7.
- Development server: port 5173.
- A small responsive landing page periodically requests `/api/health` and reflects the response as connected or unavailable.

## Testing

- Backend: JUnit 5 and Spring Boot Test exercise the health endpoint, Flyway/H2 schema validation, tenant partitioning, NDR deduplication, conversation history/state, reattempt confirmation, STOP, cross-tenant evaluation isolation, persistent idempotency replay protection, TMS pagination/retries, and development responses. TMS and Bedrock automated tests use mocks; no model-credit-consuming AWS calls run in automated tests.
- Frontend: Vite production build validates compilation and bundling.

## Explicitly out of scope

Reattempt, RTO, prepaid and address correction are implemented in the backend, but actual success must be verified with live sandbox tests. Phase 5A adds localized response templates and multilingual address labels; language detection is heuristic and falls back to the saved preference or English. Reminders, broad PII masking and the operational dashboard remain incomplete. Polling is disabled by default and currently targets one configured tenant because the verified TMS feed does not carry a tenant identifier. The TMS rate limiter remains in-process; multi-instance deployments need shared rate-limit coordination to enforce one fleet-wide quota. Development endpoints must remain disabled in production. Enable only the required test hooks for the evaluation deployment; normal user-facing interfaces require authentication and appropriate authorization.
