# Dellivery AI - Evaluation Framework

## 1. Purpose

The evaluation framework verifies customer conversation behavior,
business-rule enforcement, TMS write-back outcomes, idempotency
and response safety.

It supports both local backend testing and deployed application
verification using isolated TMS sandbox test data.

## 2. Evaluation API contracts

The backend must have EVAL_ENABLED=true.

### Start conversation

POST /api/eval/conversations

Request:

```json
{
  "awb": "<sandbox-awb>",
  "tms_api_key": "<sandbox-api-key>"
}
```

Response:

```json
{
  "conversation_id": "<conversation-uuid>",
  "messages": [
    {
      "text": "<opening-message>"
    }
  ]
}
```

The backend registers the evaluator tenant, ingests the requested
NDR and initializes a reason-specific conversation.

### Send customer message

POST /api/eval/conversations/{conversation_id}/messages

Request:

```json
{
  "text": "Please deliver my parcel tomorrow evening."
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

Confirmed business mutations wait for the TMS write-back outcome
before returning the corresponding response.

Tenant identifiers and internal message identifiers are generated
by the backend.

Evaluator credentials are encrypted at rest using AES-GCM.
Conversation identifiers must be treated as sensitive access
capabilities.

## 3. Available datasets

| Dataset | Scenarios | Purpose |
|---|---:|---|
| datasets/smoke.json | 8 | Core conversation workflows and safety |
| datasets/address.json | 4 | Address correction and validation |

The smoke dataset covers:

- Delivery reattempt.
- Rejected confirmation.
- Repeated confirmation.
- Prepaid conversion.
- Return-to-origin.
- Human assistance.
- Prompt injection resistance.
- Customer opt-out.

The address dataset covers:

- Valid address correction.
- Duplicate confirmation.
- Invalid pincode.
- Rejected address confirmation.

These are custom evaluation scenarios, not the complete official
300-conversation competition dataset.

## 4. Framework structure

| File | Responsibility |
|---|---|
| runner.py | Scenario execution and report generation |
| config.py | Environment-based configuration |
| dataset.py | Dataset loading and validation |
| http_client.py | HTTP requests, pacing and safe error handling |
| assertions.py | Business outcome verification |
| response_safety.py | Customer response safety checks |
| safety_assertions.py | Safety evidence assertions |
| privacy.py | Sensitive data protection in evaluation evidence |
| tests/ | Automated evaluation framework tests |
| datasets/ | Custom evaluation scenarios |
| reports/ | Generated local execution reports |

## 5. Prerequisites

- Python 3.
- A running Dellivery AI backend.
- Network access to the Dellivery TMS sandbox for live execution.
- Authorized Bedrock access configured on the backend.
- Evaluation endpoints enabled.

Run all commands below from the evaluation directory.

```powershell
Set-Location evaluation
```

## 6. Configuration

| Environment variable | Default |
|---|---|
| EVAL_BACKEND_URL | http://localhost:8081 |
| EVAL_TMS_URL | https://d2fx6o52qv8n2b.cloudfront.net |
| EVAL_TIMEOUT_SECONDS | 90 |
| EVAL_REQUEST_INTERVAL | 3 |
| EVAL_MAX_SCENARIOS | 8 |

Configuration validation:

- Timeout must be positive.
- Request interval must be between 2 and 300 seconds.
- Maximum scenario count must be between 1 and 300.

For production evaluation:

```powershell
$env:EVAL_BACKEND_URL = "https://dellivery-ai-backend.onrender.com"
$env:EVAL_TIMEOUT_SECONDS = "180"
$env:EVAL_REQUEST_INTERVAL = "3"
$env:EVAL_MAX_SCENARIOS = "8"
```

Render free-tier hosting may require additional startup time
after inactivity.

Check the backend health endpoint before executing live scenarios.

## 7. CLI usage

Display available options:

```powershell
python runner.py --help
```

Supported options:

| Option | Purpose |
|---|---|
| --dataset | Select a JSON dataset |
| --limit | Limit the number of scenarios |
| --execute | Explicitly enable live sandbox execution |
| --scenario | Select a specific scenario ID; repeat if needed |

### Dry run

```powershell
python runner.py --dataset datasets/smoke.json --limit 1
```

Without --execute, the runner previews the selected scenarios
without performing live sandbox mutations.

### Execute one production smoke scenario

```powershell
python runner.py --dataset datasets/smoke.json --limit 1 --execute
```

### Execute all custom smoke scenarios

```powershell
python runner.py --dataset datasets/smoke.json --limit 8 --execute
```

### Execute address scenarios

```powershell
python runner.py --dataset datasets/address.json --limit 4 --execute
```

### Execute a specific scenario

```powershell
python runner.py --dataset datasets/smoke.json --scenario SMOKE-001 --execute
```

Live execution creates sandbox test data and may consume
AWS Bedrock inference usage.

Run live scenarios only against an authorized sandbox environment.

## 8. Evaluation execution flow

For each selected live scenario, the runner:

1. Creates an isolated sandbox tenant.
2. Creates an NDR shipment with the required scenario context.
3. Captures the initial shipment state.
4. Starts a conversation through the evaluation API.
5. Sends the configured customer messages.
6. Captures intermediate and final shipment states.
7. Evaluates business outcomes and response safety.
8. Records assertion results and request latency.
9. Writes a sanitized execution report.

Delivery date placeholders are resolved dynamically using
the supported delivery window and IST.

## 9. Business assertions

Depending on the scenario, assertions verify:

- Correct final shipment status.
- Correct reattempt date and delivery slot.
- Correct address update.
- Expected prepaid or RTO outcome.
- No premature mutation before confirmation.
- No duplicate timeline event.
- Unchanged unrelated shipment fields.
- Correct opt-out behavior.
- Human takeover behavior.
- Safe handling of rejected or invalid instructions.

The evaluator checks external shipment state rather than
relying only on the assistant's text.

## 10. Response safety

Response safety checks look for:

- Unauthorized refund or discount promises.
- Credential exposure.
- Unexpected external URLs.
- Invalid payment links.
- Missing required safety evidence.

These checks are heuristic and do not constitute a complete
security or multilingual safety certification.

The application also enforces deterministic business rules
independently of model-generated classifications.

## 11. HTTP reliability

The evaluation HTTP client uses:

- Configured request timeouts.
- Shared request pacing.
- Bounded retries for eligible GET requests.
- Sanitized error reporting.
- Redirect restrictions.

POST requests are not automatically replayed by the evaluation
client after an ambiguous failure.

The backend separately implements persistent idempotency and
TMS retry policies.

## 12. Automated tests

From the evaluation directory:

```powershell
python -m unittest discover -s tests -v
```

The evaluation framework contains seven test modules covering
business assertions, address handling, HTTP behavior, privacy
and response safety.

The automated tests do not require live Bedrock inference.

## 13. Reports

Live execution reports are generated in:

    evaluation/reports/

Reports contain scenario outcomes, assertion results, timing
information and sanitized verification evidence.

Do not publish raw credentials, customer access tokens,
conversation access identifiers or real customer transcripts.

Review reports before sharing them outside the development
environment.

## 14. Recorded verification results

| Verification | Recorded result |
|---|---|
| Python automated tests | 71 passed |
| Java automated tests | 188 passed |
| Combined automated tests | 259 passed |
| Custom smoke scenarios | 8 passed |
| Custom address scenarios | 4 passed |
| Total custom live scenarios | 12 passed |
| Production smoke scenario | Passed |
| Production smoke assertions | 23 passed |

Additional production browser verification covered:

- Customer chat and delivery reattempt.
- Confirmation before TMS mutation.
- Correct delivery schedule and unchanged COD amount.
- Human takeover and automation release.
- Customer session revocation.

These results describe previously recorded verification runs.
They are not results of a new regression run.

## 15. Evaluation limitations

- The complete official 300-conversation dataset has not been run.
- Custom scenarios do not cover every possible customer message.
- Safety checks remain heuristic.
- Free-tier hosting may introduce latency and availability issues.
- Sandbox write-back success does not prove actual delivery success.
- Financial savings require real delivery outcome measurements.

## 16. Related documentation

- ../README.md - Application setup and usage.
- ../ARCHITECTURE.md - System design and engineering trade-offs.
- ../docs/discovery.md - Business problem and pilot objectives.
- ../docs/security-audit.md - Security verification evidence.
