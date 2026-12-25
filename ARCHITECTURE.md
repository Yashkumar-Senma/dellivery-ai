# Dellivery AI - System Architecture

## 1. Architecture overview

Dellivery AI is a modular full-stack application for resolving
non-delivery reports (NDRs) through multilingual customer
conversations and validated TMS write-backs.

The system separates AI-based intent understanding from
deterministic business decisions and external mutations.

```mermaid
flowchart TD
    Customer[Customer Web Chat]
    Operator[Operations Console]
    Evaluator[Competition Evaluator]

    Customer --> Frontend
    Operator --> Frontend

    Frontend[React 19 / Vite / Vercel]
    Frontend --> API
    Evaluator --> API

    API[Spring Boot REST API / Render]

    API --> CustomerService[Customer Chat Service]
    API --> OpsService[Operations Services]
    API --> EvalService[Evaluation Service]

    CustomerService --> Agent
    EvalService --> Agent

    Agent[Conversation Agent Service]

    Agent --> Classifier[PII Masking and Intent Classifier]
    Classifier --> Bedrock[AWS Bedrock / Claude Haiku 4.5]

    Agent --> Rules[Deterministic Business Rules]
    Rules --> Idempotency[Persistent Idempotency Service]
    Idempotency --> TMSClient[TMS Client]
    TMSClient --> TMS[Dellivery TMS Sandbox]

    Agent --> DB[(Neon PostgreSQL)]
    OpsService --> DB
    CustomerService --> DB
    EvalService --> DB
    Idempotency --> DB
```

The frontend and backend are independently buildable modules
within one Git repository.

## 2. Technology decisions

| Component | Technology | Reason |
|---|---|---|
| Frontend | React 19 and Vite 7 | Responsive component-based interface |
| Backend | Java 21 and Spring Boot 3.5.16 | Typed services and transaction management |
| AI | Spring AI 1.1.0 | Model integration abstraction |
| Model | Claude Haiku 4.5 via Bedrock | Multilingual structured classification |
| Database | PostgreSQL | Durable relational state |
| Local database | H2 | Lightweight development and testing |
| ORM | Spring Data JPA | Repository and persistence abstraction |
| Migrations | Flyway | Version-controlled database schema |
| HTTP client | Spring RestClient | Typed TMS integration |
| Evaluation | Python | Repeatable sandbox verification |
| Deployment | Vercel, Render, Neon | Independent managed deployment |

The backend is a modular monolith rather than a collection of
microservices. This reduces deployment complexity for the
five-day MVP while retaining clear component boundaries.

## 3. Backend package structure

Base package: com.dellivery

| Package | Responsibility |
|---|---|
| agent | Conversation state, intent classification and business rules |
| ai | AWS Bedrock integration |
| api | REST controllers and response contracts |
| api.customer | Customer chat endpoints |
| api.ops | Operations endpoints and authorization |
| api.evaluation | Competition evaluation endpoints |
| api.dev | Local-only development diagnostics |
| customer | Customer session management |
| evaluation | Evaluation orchestration and credential protection |
| persistence | Entities, repositories, ingestion and idempotency |
| tms | External TMS communication |
| tms.dto | Typed external API contracts |
| config | Shared application configuration |

## 4. Important component responsibilities

### Conversation orchestration

ConversationAgentService is responsible for:

- Persisting customer and assistant messages.
- Maintaining conversation workflow state.
- Selecting the appropriate resolution workflow.
- Collecting missing information.
- Enforcing deterministic confirmation.
- Handling STOP and human takeover.
- Invoking authorized TMS operations.
- Recording confirmed outcomes.

### AI integration

BedrockConversationIntentClassifier extracts structured intent,
date and slot information from customer messages.

BedrockAiService invokes the Spring AI ChatModel.

ConversationLanguage maintains the selected customer language.

LocalizedReply generates deterministic customer-facing responses
in English, Hindi, Hinglish and Tamil.

PiiMasker reduces sensitive information sent to the classifier.

AddressDraft collects and validates address information locally.

PaymentLinkValidator restricts payment links to the expected
sandbox destination and shipment context.

### TMS integration

TmsClient exposes typed shipment, NDR, pincode and write operations.

TmsRateLimiter enforces the configured rolling per-key request limit.

TmsRetryPolicy handles retryable failures with bounded backoff.

NdrIngestionService persists incoming NDR data incrementally.

NdrPollingScheduler provides optional polling for a configured tenant.

PersistentIdempotencyService maintains durable action-key state.

PersistentTmsActionService wraps external business mutations.

### Operations

OpsTenantAuthorization resolves the registered tenant from
the supplied sandbox credential.

OpsDashboardService provides case, timeline and aggregate data.

OpsConversationService provides conversation access and
human takeover or release operations.

### Customer chat

CustomerChatService creates, validates, expires and revokes
customer sessions.

CustomerChatToken generates secure random tokens and their hashes.

Customer chat requests reuse the same conversation agent
rather than implementing a separate resolution engine.

### Evaluation

EvaluationConversationService registers the evaluator tenant,
ingests the requested NDR and initializes its conversation.

EvaluationCredentialService protects persisted evaluator
credentials using authenticated encryption.

ConversationEvaluationController exposes the required
competition API contracts.

## 5. Database architecture

PostgreSQL is the production database.

Flyway owns the schema and Hibernate validates the mapped entities.

The application contains nine business tables and the
Flyway schema history table.

```mermaid
erDiagram
    TENANT ||--o{ SHIPMENT : owns
    TENANT ||--o{ NDR_CASE : owns
    TENANT ||--o{ CONVERSATION : owns
    TENANT ||--o{ PERSISTENT_IDEMPOTENCY_KEY : scopes
    TENANT ||--o{ CUSTOMER_OPT_OUT : scopes

    SHIPMENT ||--o{ NDR_CASE : has
    SHIPMENT ||--o{ SHIPMENT_TIMELINE_EVENT : records

    NDR_CASE ||--o| CONVERSATION : initializes

    CONVERSATION ||--o{ CONVERSATION_MESSAGE : contains
    CONVERSATION ||--o{ CUSTOMER_CHAT_SESSION : authorizes
```

The diagram describes logical application relationships.
Physical constraints are defined by the Flyway SQL migrations.

| Table | Purpose |
|---|---|
| tenant | Tenant identity and registration |
| shipment | Tenant-scoped shipment state |
| ndr_case | Delivery failure and source event information |
| conversation | Workflow state and pending resolution details |
| conversation_message | Persisted customer and assistant messages |
| shipment_timeline_event | Local operational event history |
| persistent_idempotency_key | Durable external action-key state |
| customer_opt_out | Tenant-scoped customer suppression |
| customer_chat_session | Customer access tokens and session lifecycle |

Important persistence decisions:

- Tenant-scoped shipment and NDR identifiers prevent
  cross-tenant identifier collisions.
- Composite foreign keys protect tenant relationships.
- Message identifiers support replay protection.
- Idempotency records retain action and payload fingerprints.
- Evaluator credentials are encrypted before persistence.
- Customer access tokens are stored as hashes.
- Customer identity fingerprints support opt-out suppression.

Eleven Flyway migrations were successfully applied to
local PostgreSQL and production Neon PostgreSQL.

## 6. NDR ingestion

```mermaid
flowchart TD
    A[Evaluation request or configured poller]
    A --> B[Read paginated TMS NDR data]
    B --> C[Resolve tenant context]
    C --> D[Validate and deduplicate source event]
    D --> E[Persist shipment and NDR case]
    E --> F[Initialize conversation]
    F --> G[Record source timeline event]
    G --> H[Generate reason-specific opening when needed]
```

NDR ingestion is page-incremental rather than loading the
complete dataset into memory.

Tenant locking and database uniqueness constraints protect
against duplicate source ingestion.

The optional polling scheduler is disabled in production.
Evaluator requests provide the active tenant and shipment context.

## 7. Conversation processing

```mermaid
flowchart TD
    A[Receive customer message] --> B[Validate access and input]
    B --> C[Load tenant-scoped conversation]
    C --> D[Check message replay and workflow state]
    D --> E{STOP requested?}

    E -->|Yes| F[Persist suppression and process opt-out]
    E -->|No| G{Automation available?}

    G -->|No| H[Suppress automated resolution]
    G -->|Yes| I[Check pending workflow and confirmation]

    I --> J[Local parsing or masked AI classification]
    J --> K[Validate business rules]
    K --> L{Details complete?}

    L -->|No| M[Ask for missing information]
    L -->|Yes| N{Explicit confirmation received?}

    N -->|No| O[Request confirmation]
    N -->|Yes| P[Execute idempotent TMS action]

    P --> Q{Write outcome confirmed?}
    Q -->|Yes| R[Persist successful outcome]
    Q -->|No| S[Return safe failure response]

    F --> T[Persist appropriate response]
    M --> T
    O --> T
    R --> T
    S --> T
```

This is a conceptual processing diagram rather than a
literal representation of every internal enum or branch.

STOP, human assistance requests, local parsing and pending
confirmations are handled deterministically where applicable.

The model does not directly authorize external writes.

## 8. Business workflows

| Workflow | Required validation | External outcome |
|---|---|---|
| Reattempt | Valid date, supported slot, confirmation | Reattempt scheduled |
| Address correction | Complete address, serviceable pincode, confirmation | Address updated |
| Prepaid conversion | Explicit confirmation and valid payment context | Prepaid initiated |
| Refusal or not ordered | Explicit confirmation | RTO requested |
| STOP | Explicit opt-out instruction | Outreach suppressed |
| Abuse | Polite closure policy | No unauthorized mutation |
| Human takeover | Eligible conversation | AI automation paused |
| Reminder | Eligible silent conversation | One reminder recorded |

Reattempt dates are evaluated in IST using the supported
delivery window and excluding Sunday.

Address details are collected locally and pincode serviceability
is checked through the TMS.

Payment links are sandbox links and do not represent real
payment processing.

STOP is intentionally handled without requiring an additional
confirmation.

## 9. Reliable TMS write-back

```mermaid
sequenceDiagram
    participant C as Customer
    participant A as Conversation Agent
    participant I as Idempotency Service
    participant D as PostgreSQL
    participant T as TMS Sandbox

    C->>A: Request delivery change
    A->>C: Ask for confirmation
    C->>A: Confirm
    A->>A: Validate workflow and business rules
    A->>I: Reserve stable action key
    I->>D: Persist key and payload fingerprint

    alt Matching action already succeeded
        I-->>A: Suppress duplicate mutation
    else Action requires execution
        I->>T: Write with stable idempotency key
        T-->>I: Write outcome
        I->>D: Persist action state
        I-->>A: Return outcome
    end

    A->>D: Persist conversation and timeline
    A-->>C: Return outcome-based response
```

The TMS client uses:

- A rolling per-key rate limit of 30 attempts per minute.
- Bounded retry attempts.
- Exponential backoff and jitter.
- Retry-After handling for rate-limited requests.
- Configured connection and read timeouts.
- Stable idempotency keys across retries.

Persistent action records prevent completed matching
operations from being executed again.

A conflicting payload for an existing action key is rejected.

External HTTP calls and local database transactions are not
one distributed atomic transaction. Persistent keys reduce
duplicate-write risk, but complete reconciliation of every
possible crash window is not guaranteed.

## 10. Multilingual AI and safety

Supported languages:

- English
- Hindi
- Hinglish
- Tamil

The classifier extracts structured information rather than
being trusted to generate arbitrary business actions.

Customer text is treated as untrusted input.

Malformed or unsupported model output falls back to a safe
classification outcome.

Deterministic policies prevent the model from:

- Authorizing refunds or discounts.
- Inventing payment links.
- Bypassing confirmation requirements.
- Accepting invalid dates or pincodes.
- Performing unauthorized delivery mutations.

PII masking reduces exposure before AI classification.
It is heuristic and is not a complete data-loss-prevention system.

Raw operational data is still retained where required for
shipment processing and must remain access-controlled.

## 11. Authentication and tenant isolation

### Operations console

Operations requests use the registered TMS sandbox API key
as a bearer credential.

The backend resolves the tenant and restricts access to
that tenant's records.

This is tenant-level authentication, not individual operator
identity management or fine-grained RBAC.

### Customer chat

Customer sessions use randomly generated bearer tokens.

Only token hashes are stored in the database.

Sessions are scoped to a tenant and conversation, expire
after seven days and can be revoked.

Generating a replacement session revokes the previous session.

Customer message requests are rate-limited.

### Evaluation interface

The start endpoint receives the evaluator's sandbox credential
and AWB.

Subsequent messages use the returned conversation UUID.

Evaluator credentials are encrypted using AES-GCM.

Conversation UUIDs must be treated as sensitive access
capabilities and must not be published as shared credentials.

Evaluation endpoints are enabled explicitly through
EVAL_ENABLED.

### Development endpoints

Development diagnostic controllers are restricted to the
local profile and are not intended for production access.

## 12. REST API reference

### Public health

| Method | Endpoint |
|---|---|
| GET | /api/health |

### Competition evaluation

| Method | Endpoint |
|---|---|
| POST | /api/eval/conversations |
| POST | /api/eval/conversations/{conversationId}/messages |

Start request fields: awb, tms_api_key.

Start response fields: conversation_id, messages.

Message request field: text.

Message response field: messages.

### Operations

| Method | Endpoint |
|---|---|
| GET | /api/ops/summary |
| GET | /api/ops/cases |
| GET | /api/ops/cases/{caseId} |
| GET | /api/ops/cases/{caseId}/timeline |
| GET | /api/ops/analytics |
| GET | /api/ops/conversations/{conversationId} |
| POST | /api/ops/conversations/{conversationId}/takeover |
| POST | /api/ops/conversations/{conversationId}/release |
| POST | /api/ops/conversations/{conversationId}/customer-session |
| DELETE | /api/ops/conversations/{conversationId}/customer-session |

### Customer chat

| Method | Endpoint |
|---|---|
| GET | /api/customer/chat |
| POST | /api/customer/chat/messages |

Customer message requests contain a messageId and text.

The operations and customer interfaces use separate
authorization mechanisms.

## 13. Frontend architecture

React uses HashRouter for client-side navigation.

The operations interface includes:

- Login
- Overview
- NDR cases
- Conversations
- Escalations
- Analytics

The customer chat is a separate route and does not require
an operations-console login.

Authentication state is maintained in memory.

Refreshing the operations console may require signing in again.

Frontend components include:

- CaseDetailsPanel
- ChatMessage
- CustomerSessionPanel
- ShipmentTimeline
- StatCard
- StatusBadge
- TakeoverControls
- LoadingState
- ErrorBoundary

Lazy-loaded pages reduce the initial bundle requirements.

The application-level ErrorBoundary provides a recovery screen
for caught rendering and lazy-loading errors.

It does not catch every asynchronous or network failure.

The Settings route remains a placeholder.

## 14. Production deployment

```mermaid
flowchart LR
    GitHub[Public GitHub Repository]
    GitHub --> Vercel[Vercel Frontend]
    GitHub --> Render[Render Docker Backend]

    Browser[Customer or Operator Browser]
    Browser -->|HTTPS| Vercel
    Vercel -->|API Rewrite| Render

    Render -->|JDBC| Neon[(Neon PostgreSQL)]
    Render -->|AWS SDK| Bedrock[AWS Bedrock]
    Render -->|HTTPS REST| TMS[TMS Sandbox]
```

Frontend:

https://dellivery-ai.vercel.app

Backend:

https://dellivery-ai-backend.onrender.com

Repository:

https://github.com/Yashkumar-Senma/dellivery-ai

Vercel forwards relative /api requests to the Render backend.

Render runs the Dockerized Java application.

Neon provides persistent PostgreSQL storage.

The AWS SDK default credential provider chain supplies
authorized Bedrock credentials.

Production secrets remain in backend environment variables.

The frontend bundle does not require AWS or database credentials.

Local frontend port: 5173.

Default Vite development proxy target: localhost:8081.

## 15. Testing and verification

Recorded verification results:

| Verification | Result |
|---|---|
| Java automated tests | 188 passed |
| Python automated tests | 71 passed |
| Total automated tests | 259 passed |
| Custom live scenarios | 12 passed |
| Production smoke scenario | Passed |
| Production smoke assertions | 23 passed |
| PostgreSQL migrations | 11 successful |
| Frontend production build | Successful |
| Production reattempt workflow | Verified |
| Confirmation before mutation | Verified |
| Human takeover and release | Verified |
| Customer session revocation | Verified |
| Production health endpoints | UP |
| Frontend recovery screen | Locally verified |

Automated backend tests use mocks for external AI and TMS calls.

The live evaluation runner creates isolated sandbox test data
and verifies external outcomes.

The full official 300-conversation dataset has not been executed.

These results are recorded verification evidence rather than
a claim of complete production reliability.

## 16. Engineering trade-offs

| Decision | Benefit | Limitation |
|---|---|---|
| Modular monolith | Simpler deployment and transactions | Independent scaling is limited |
| AI intent classification | Flexible multilingual understanding | Classification remains probabilistic |
| Deterministic business rules | Controlled external mutations | More explicit workflow logic |
| PostgreSQL persistence | Durable conversation and action state | Requires stable secrets and database access |
| Persistent idempotency | Reduces duplicate external actions | Full crash reconciliation remains incomplete |
| In-process rate limiting | Simple single-instance coordination | Not a distributed quota manager |
| Browser-based customer chat | Demonstrates messaging workflows | Not production WhatsApp integration |
| Tenant API-key authentication | Compatible with sandbox access | No individual operator RBAC |
| Free-tier deployment | Low-cost competition demonstration | Cold starts and availability constraints |

## 17. Known limitations and future work

- Production WhatsApp integration is not implemented.
- Human takeover pauses AI but does not provide outbound
  operator messaging.
- The optional poller targets one configured tenant.
- Production polling is currently disabled.
- Reminders are recorded in the application conversation,
  not delivered through an external messaging provider.
- Language detection and PII masking remain heuristic.
- Distributed rate limiting and comprehensive reconciliation
  require additional engineering.
- Customer opt-out matching depends on usable customer
  identity information.
- Brand-specific policy configuration remains future work.
- Free hosting can introduce startup delays and outages.
- Actual delivery recovery and RTO savings require a real pilot.

The complete official evaluation dataset should be executed
before making broader quality claims.

## 18. Pilot measurement

A real pilot should distinguish:

1. Customer contacted.
2. Customer response received.
3. Resolution action confirmed.
4. TMS write-back succeeded.
5. Shipment actually delivered.
6. Return-to-origin avoided.

Successful write-backs are useful operational indicators but
are not equivalent to confirmed delivery recovery.

Cost-per-rescue reporting should use actual successful
deliveries when that outcome data is available.

See docs/discovery.md for the proposed pilot goals.

## 19. AI assistance

ChatGPT and GitHub Copilot supported implementation planning,
code assistance, debugging, testing and documentation.

The architecture and implementation were integrated and
verified through the solo development workflow.

See README.md for setup, evaluation and deployment instructions.
