# Dellivery AI

Monorepo for **Dellivery AI — Intelligent NDR Resolution Agent**. It contains a Spring Boot API and a React/Vite web application, with the current backend foundation covering TMS connectivity, tenant-scoped NDR persistence, ingestion, and development-only operations.

## Repository layout

- `backend/` — Java 21, Spring Boot 3.5.16, Maven, Spring Data JPA, validation, Spring AI 1.1.0, and AWS Bedrock Converse.
- `frontend/` — React 19 and Vite 7 application; the Vite development server proxies `/api` requests to the backend.
- `docs/` — Architecture and project documentation.
- `evaluation/` — Reserved for future evaluation datasets and criteria.
- `.env.example` — PostgreSQL and TMS environment variable names. It contains no credentials.

## Run locally (no PostgreSQL required)

The backend defaults to the `local` profile, which uses an in-memory H2 database. Start the API from `backend/`:

```powershell
mvn spring-boot:run
```

In another terminal, start the frontend from `frontend/`:

```powershell
npm install
npm run dev
```

Open http://localhost:5173. The landing page calls `GET /api/health` through the Vite proxy and displays the actual API connection state. The API listens on port 8080; the Vite development server listens on port 5173.

## PostgreSQL profile

The separate `postgres` profile reads connection details from environment variables. Configure `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, and `DB_PASSWORD` in the process environment (see `.env.example` for the variable names), then run the backend with `SPRING_PROFILES_ACTIVE=postgres`. The `.env` file format is a template only; Spring Boot does not automatically load `.env` files. Never commit populated environment files or credentials. Flyway applies schema migrations for both H2 and PostgreSQL; Hibernate validates the migrated schema.

## Dellivery TMS integration

The backend uses Spring `RestClient` against `TMS_BASE_URL` (defaults to the verified sandbox base URL) and sends `Authorization: Bearer <key>` using `TMS_API_KEY`. Supply both through the process environment; `.env.example` is only a variable-name template and is not automatically loaded by Spring Boot. Explicit per-request API-key overloads are available on the TMS client for evaluation callers.

Implemented TMS reads include NDR page retrieval, page-by-page processing through `forEachNdrPage`, shipment lookup, and pincode lookup. Shipment reattempt, address update, prepaid conversion, RTO, and opt-out writes require the caller to provide a stable idempotency key. Each outbound attempt—including retries—is counted by a per-API-key rolling 30-request/60-second limiter. Throttling and transient failures receive bounded retry attempts; `Retry-After` is honored for HTTP 429. Connection and read timeouts are configured.

When running the default `local` profile, `GET /api/dev/tms/status` makes a single open-NDR request with `per_page=1`. It returns only connectivity and pagination metadata (never event data or credentials); it returns HTTP 503 when the TMS is unavailable. The endpoint is not registered outside the `local` profile. The TMS probe requires a valid API key, but application startup does not.

## Tenant-scoped persistence and ingestion

The Flyway schema creates tenant, shipment, NDR case, conversation, shipment timeline, and persistent idempotency-key tables. Database unique constraints are tenant-scoped (including NDR IDs and shipment AWBs), and composite foreign keys prevent child records from referencing another tenant's parent. Tenant-data repositories expose only tenant-scoped queries. NDR pages are processed in separate transactions and deduplicated by `(tenant_id, ndr_id)`; each case initializes one conversation, a shipment row, and a deduplicated NDR-attempt timeline event. Customer/address/item fields are stored as source JSON in the tenant-scoped NDR record; API responses and logs do not expose them.

Local-only development routes:

- `POST /api/dev/tenants` registers/reactivates a tenant using `tenantId` and `displayName`.
- `POST /api/dev/tenants/{tenantId}/tms/ingest` manually ingests the open NDR feed for that tenant.
- `GET /api/dev/tenants/{tenantId}/summary` returns counts only, without shipment identifiers or customer data.

Background polling is disabled by default. To enable it, set `DELLIVERY_POLLING_ENABLED=true`, provide `DELLIVERY_POLLING_TENANT_ID`, and optionally configure ISO-8601 `DELLIVERY_POLLING_DELAY` (default `PT5M`) and `DELLIVERY_POLLING_PAGE_SIZE` (default `50`). The verified TMS NDR contract has no tenant field, so the poller deliberately processes exactly one configured tenant; do not enable it until the feed's tenant ownership is confirmed. The development endpoints are available only in the `local` profile and are not an authentication mechanism.

Persistent TMS action keys are stored per tenant with action type, state, and a SHA-256 payload fingerprint (the raw action payload is not stored in this table). Repeating a successfully completed request with the same key and payload is a no-op; reusing that key for a different action or payload is rejected. External TMS calls continue to receive the same caller-owned key.

## Conversation agent and evaluation API

Conversation turns are persisted in tenant-scoped `conversation_message` rows. The evaluator API is enabled only when `EVAL_ENABLED=true` and uses this exact contract:

- `POST /api/eval/conversations` with `{"awb":"...","tms_api_key":"..."}`. It retrieves the real open NDR, derives the evaluator tenant server-side, and creates or reuses persisted shipment/NDR/conversation records. Response: `{"conversation_id":"...","messages":[{"text":"..."}]}`.
- `POST /api/eval/conversations/{conversationId}/messages` with `{"text":"..."}`. Tenant identity and TMS credentials are recovered from the persisted conversation. Response: `{"messages":[{"text":"..."}]}`.

Set `EVAL_ENCRYPTION_KEY` to a random secret of at least 32 bytes whenever enabling the evaluator API. The evaluator TMS key is stored encrypted with AES-GCM; its HMAC-derived tenant ID is stable for repeated starts using the same evaluator key. Never log request bodies or expose TMS keys. Access is protected only by the high-entropy conversation ID, so expose these routes only to the trusted competition environment.

The initial workflow supports only re-attempts: capture a valid date (today through 30 days ahead) and one of `morning`, `afternoon`, or `evening`; request explicit confirmation; then synchronously wait for the TMS reattempt write using a stable conversation-scoped idempotency key. Repeated confirmations cannot schedule another write. STOP closes the conversation and prevents model/write calls. Other action outcomes are not implemented in this phase.

## AWS Bedrock (local connectivity test)

Spring AI uses the Bedrock Converse starter with model profile `global.anthropic.claude-haiku-4-5-20251001-v1:0`; override it with `BEDROCK_MODEL_ID` if needed. The AWS region comes from `AWS_REGION` (default `us-east-1`). Authentication uses the AWS SDK default credential provider chain, such as a local AWS profile, environment credentials, or an attached IAM role. No access keys are read from application properties or stored in `.env.example`. The identity must be permitted to invoke the Bedrock model/inference profile, and the account/model access and profile-region availability must be enabled in AWS.

Local-only `POST /api/dev/ai/test` accepts a JSON body containing a `prompt` and returns the model response and selected model. It explicitly invokes Bedrock and therefore consumes model usage/credits; it is not called during automated tests. Automated AI tests mock the Spring AI service/model and make no AWS requests. Do not send customer PII or secrets to this diagnostic route.

## Checks

From `backend/`, run backend tests:

```powershell
mvn test
```

From `frontend/`, build the production bundle:

```powershell
npm run build
```

Prerequisites: JDK 21, Maven 3.6.3 or later, Node.js 20.19+ (or 22.12+), and npm. PostgreSQL is only needed when using the `postgres` profile.

## Current scope

This phase implements the initial reattempt conversation path, but not remaining NDR outcomes, persistent business-action reconciliation beyond the existing idempotency ledger, or an operational dashboard. Polling remains explicitly disabled unless configured.
