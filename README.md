# Dellivery AI - Intelligent NDR Resolution Agent

An AI-powered, multilingual delivery exception resolution platform
that helps customers resolve failed COD deliveries through conversational
assistance and reliable TMS write-backs.

## Live application

- Operations console: https://dellivery-ai.vercel.app
- Backend API: https://dellivery-ai-backend.onrender.com
- Health endpoint: https://dellivery-ai-backend.onrender.com/api/health
- Repository: https://github.com/Yashkumar-Senma/dellivery-ai

The backend uses Render's free hosting tier. The first request after
inactivity may require additional startup time.

## Business problem

Dellivery handles shipments for approximately 2,000 D2C brands.
Around 18% of COD shipments fail on the first delivery attempt.

Manual NDR resolution creates operational delays, unnecessary returns,
customer dissatisfaction and additional logistics costs.

Dellivery AI helps resolve these exceptions by collecting customer
instructions, validating them, requesting confirmation and updating
the transport management system.

## Key features

### Customer experience

- WhatsApp-style browser-based customer chat.
- English, Hindi, Hinglish and Tamil support.
- Reason-specific conversation opening.
- Delivery reattempt scheduling.
- Address correction and pincode validation.
- COD-to-prepaid conversion.
- Return-to-origin workflow.
- Explicit confirmation before business mutations.
- Customer opt-out and polite abuse handling.
- Configurable one-time reminder.

### Operations console

- Tenant-scoped operations dashboard.
- NDR case management and filtering.
- Shipment timeline.
- Multilingual conversation transcripts.
- Human takeover and AI automation release.
- Escalation management.
- Operational analytics.
- Secure customer chat link generation and revocation.

### Reliability and safety

- Persistent idempotency keys.
- Bounded TMS retries and rate limiting.
- Tenant-scoped database relationships.
- Encrypted evaluator credentials.
- Hashed customer session tokens.
- Customer session expiration and revocation.
- Customer message rate limiting.
- PII masking before AI classification.
- Deterministic business-rule enforcement.
- Frontend error boundary and recovery screen.

## Technology stack

| Layer | Technology |
|---|---|
| Frontend | React 19, Vite 7, JavaScript |
| Backend | Java 21, Spring Boot 3.5.16 |
| AI integration | Spring AI, AWS Bedrock Converse |
| AI model | Claude Haiku 4.5 |
| Persistence | Spring Data JPA, PostgreSQL |
| Local database | H2 |
| Database migrations | Flyway |
| Backend testing | JUnit, Mockito, Spring Boot Test |
| Evaluation | Python |
| Frontend hosting | Vercel |
| Backend hosting | Render, Docker |
| Production database | Neon PostgreSQL |
| Version control | Git, GitHub |

## System architecture

    Customer Chat / Operations Console
                   |
              React + Vite
                 Vercel
                   |
               HTTPS API
                   |
          Spring Boot on Render
                   |
          Conversation Agent Service
             /        |         \
        Bedrock    PostgreSQL    TMS Sandbox
        Spring AI     Neon       REST APIs

See ARCHITECTURE.md for detailed component responsibilities,
data relationships, security controls and engineering trade-offs.

## Repository structure

    dellivery-ai/
    |-- backend/
    |-- frontend/
    |-- evaluation/
    |-- docs/
    |-- README.md
    |-- ARCHITECTURE.md
    |-- .env.example
    |-- .gitignore
    `-- .gitleaksignore

## Implementation status

| Milestone | Implementation |
|---|---|
| M1 - Discovery | Business analysis, pilot goals, scope and risks |
| M2 - TMS integration | Pagination, rate limiting, retries and ingestion |
| M3 - Conversation agent | Multilingual NDR resolution workflows |
| M4 - Write-back | Confirmed actions, persistent idempotency and timeline |
| M5 - Operations console | Dashboard, cases, conversations and takeover |
| M6 - Safety | PII masking, opt-out, validation and tenant isolation |

The milestone table describes implemented functionality, not an
official competition score or certification.

## Local development

### Prerequisites

- Java 21
- Maven 3.9 recommended
- Node.js 20.19+ or 22.12+
- npm
- Python 3 for the evaluation runner
- Valid TMS sandbox credentials for live workflows
- Authorized AWS Bedrock credentials for AI inference
- PostgreSQL when using the postgres profile

### Backend with H2

From the repository root, in PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = "local"
$env:SERVER_PORT = "8081"

mvn -f backend/pom.xml spring-boot:run
```

The local profile uses an in-memory H2 database.

Backend health:

    http://localhost:8081/api/health

### Frontend

Open another terminal:

```powershell
Set-Location frontend
npm ci
npm run dev
```

Open:

    http://localhost:5173

The Vite development proxy forwards API requests to port 8081
by default. Set BACKEND_URL to override the target.

### PostgreSQL profile

Create a dedicated UTF-8 PostgreSQL database and application role.

Configure the following environment variables:

- DB_HOST
- DB_PORT
- DB_NAME
- DB_USERNAME
- DB_PASSWORD

Then start the backend:

```powershell
$env:SPRING_PROFILES_ACTIVE = "postgres"
$env:SERVER_PORT = "8081"

mvn -f backend/pom.xml spring-boot:run
```

Flyway applies database migrations. Hibernate validates the schema.

SPRING_DATASOURCE_URL can be used to override the database URL.

## Environment configuration

See .env.example for supported configuration variables.

Important variables:

| Variable | Purpose |
|---|---|
| SPRING_PROFILES_ACTIVE | Database/runtime profile |
| SERVER_PORT | Backend server port |
| TMS_BASE_URL | TMS sandbox URL |
| TMS_API_KEY | Default TMS credentials |
| AWS_REGION | Authorized Bedrock region |
| BEDROCK_MODEL_ID | Bedrock inference profile |
| EVAL_ENABLED | Enable competition evaluation routes |
| EVAL_ENCRYPTION_KEY | Stable evaluation encryption secret |
| DELLIVERY_CUSTOMER_IDENTITY_SECRET | Stable customer identity secret |
| DELLIVERY_OPS_ENABLED | Enable operations APIs |
| DELLIVERY_CUSTOMER_CHAT_ENABLED | Enable customer chat |
| DELLIVERY_REMINDER_ENABLED | Enable reminder scheduling |
| DELLIVERY_REMINDER_WAITING_PERIOD | Reminder waiting period |
| DELLIVERY_POLLING_ENABLED | Enable configured NDR polling |

Environment files are templates and are not automatically loaded
by Spring Boot.

Use authorized AWS credentials through the AWS SDK default credential
provider chain. Never commit actual credentials.

### Generate local application secrets

Generate separate random secrets for local development:

```powershell
function New-AppSecret {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()

    try {
        $rng.GetBytes($bytes)
        return [Convert]::ToBase64String($bytes)
    }
    finally {
        $rng.Dispose()
    }
}

$env:EVAL_ENCRYPTION_KEY = New-AppSecret
$env:DELLIVERY_CUSTOMER_IDENTITY_SECRET = New-AppSecret
$env:EVAL_ENABLED = "true"
```

For persistent databases, securely retain the same secrets across
restarts. Do not regenerate existing production secrets.

Configure all required environment variables before starting
the backend.

## Evaluation API

The competition evaluation endpoints preserve the required contracts.

### Start conversation

POST /api/eval/conversations

Request:

```json
{
  "awb": "<sandbox-awb>",
  "tms_api_key": "<your-sandbox-api-key>"
}
```

Response:

```json
{
  "conversation_id": "<conversation-uuid>",
  "messages": [
    {
      "text": "<reason-specific-opening-message>"
    }
  ]
}
```

### Send customer message

POST /api/eval/conversations/{conversation_id}/messages

Request:

```json
{
  "text": "Please deliver my parcel tomorrow morning."
}
```

Response:

```json
{
  "messages": [
    {
      "text": "<assistant-response>"
    }
  ]
}
```

Confirmed business actions wait for the TMS write-back outcome
before returning the corresponding response.

Treat conversation IDs as sensitive access capabilities.

## Evaluator access and demo instructions

1. Obtain a valid Dellivery TMS sandbox tenant API key.
2. Create or select an eligible open NDR shipment.
3. Start a conversation using the evaluation API.
4. Open the live operations console.
5. Sign in using the same registered sandbox tenant API key.
6. Select the conversation.
7. Generate a private customer chat link.
8. Open the customer chat and submit a delivery instruction.
9. Confirm the proposed action.
10. Inspect the conversation, shipment timeline and updated metrics.

The application does not publish shared production credentials.
Customer chat links must only be shared with the intended recipient.

## Example conversation

Customer:

    Please deliver my parcel tomorrow morning.

Agent:

    Requests confirmation of the calculated date and morning slot.

Customer:

    Yes.

Agent:

    Reports the outcome after the TMS write-back is confirmed.

The application validates delivery dates, supported slots and
workflow state before performing the mutation.

A successful reattempt request is not proof of actual delivery.

## Testing

### Backend automated tests

From the repository root:

```powershell
mvn -f backend/pom.xml clean test
```

### Frontend production build

```powershell
Set-Location frontend
npm run build
```

### Python evaluation tests

From the repository root:

```powershell
Set-Location evaluation
python -m unittest discover -s tests
```

### Evaluation runner

From the evaluation directory:

```powershell
$env:EVAL_BACKEND_URL = "https://dellivery-ai-backend.onrender.com"
$env:EVAL_TIMEOUT_SECONDS = "180"
$env:EVAL_REQUEST_INTERVAL = "3"

python runner.py --dataset datasets/smoke.json --limit 1
```

The default runner mode previews scenarios without live execution.

To execute one live sandbox scenario:

```powershell
python runner.py --dataset datasets/smoke.json --limit 1 --execute
```

Live execution creates sandbox test data and may consume Bedrock usage.

Additional address scenarios are available in datasets/address.json.

## Verified results

| Verification | Recorded result |
|---|---|
| Java automated tests | 188 passed |
| Python automated tests | 71 passed |
| Total automated tests | 259 passed |
| Custom live evaluation scenarios | 12 passed |
| Production evaluation smoke scenario | Passed |
| Production smoke assertions | 23 passed |
| PostgreSQL migrations | 11 successful |
| Frontend production build | Successful |
| Customer chat workflow | Verified |
| Human takeover and release | Verified |
| Customer token revocation | Verified |
| Production health endpoints | UP |
| Frontend error recovery | Locally verified |
| Git history secret scan | No leaks detected in latest recorded scan |

The automated test counts are from the recorded backend and Python
regression runs. The frontend build and browser recovery checks
were performed separately.

The complete official 300-conversation dataset has not been executed.

## Security

- Tenant-scoped data access.
- Server-side authorization for operations requests.
- AES-GCM encryption for persisted evaluator credentials.
- Hashed customer session tokens.
- Persistent customer opt-out suppression.
- PII masking and structured AI intent classification.
- Deterministic authorization of business actions.
- No AI-generated refund or discount authorization.
- Stable idempotency keys for TMS writes.
- Generic production error responses.
- Local-only development diagnostics.
- Git history secret scanning.

See docs/security-audit.md for reviewed scanner findings.

Automated masking and secret scanning reduce risk but do not
guarantee the absence of every possible sensitive data exposure.

## Deployment

The production application uses:

- Vercel for the React frontend.
- Render for the Dockerized Spring Boot backend.
- Neon for persistent PostgreSQL storage.
- AWS Bedrock for AI inference.
- Dellivery TMS sandbox for delivery operations.

The frontend uses relative API paths. Vercel rewrites these
requests to the deployed backend.

Production credentials are configured in the backend hosting
environment and are not included in the frontend bundle.

## Operational metrics

The operations console presents case counts, workflow outcomes,
escalations and related operational indicators.

Successful sandbox write-backs are not equivalent to actual
delivery recovery or verified financial savings.

A real pilot should measure:

- NDR-to-RTO rate.
- Actual reattempt delivery success.
- Median resolution time.
- Customer response rate.
- Escalation and opt-out rates.
- Cost per confirmed successful rescue.

## Known limitations

- Customer messaging uses a web chat, not the production WhatsApp API.
- Human takeover pauses automation; operator outbound messaging
  is not implemented.
- Background NDR polling is disabled in the deployed configuration.
- The optional poller targets one configured tenant.
- Reminder delivery is represented through the application conversation,
  not an external messaging channel.
- Language detection and PII masking are heuristic.
- Rate limiting is currently coordinated within one backend instance.
- The complete official evaluation dataset remains untested.
- Sandbox payment links are not real payment processing.
- Free-tier hosting may introduce cold starts and availability limits.
- Actual delivery recovery and financial savings require a real pilot.

## AI assistance disclosure

AI-assisted development tools, including ChatGPT and GitHub Copilot,
were used for implementation planning, code assistance, debugging,
test design and documentation.

Implementation decisions, integration, execution and verification
were performed as part of the solo development workflow.

## Future improvements

- Production WhatsApp integration.
- Human operator messaging.
- Brand-specific resolution policies.
- Distributed rate limiting and reconciliation.
- Expanded multilingual evaluation.
- Voice-based customer assistance.
- Actual delivery outcome tracking.
- Cost-per-rescue reporting.

## Author

Yashkumar Senma

Solo competition project - December 2026.

## Evaluator quick start

Judges and reviewers can create an isolated sandbox tenant,
initialize an NDR conversation and access the deployed
application without shared credentials.

See the [Evaluator Quick Start](docs/evaluator-quickstart.md).
