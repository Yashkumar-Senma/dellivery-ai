# Phase 6A - Operations Dashboard Backend

## Objective

Provide tenant-scoped operations APIs for monitoring NDR cases,
conversation workflows, shipment timelines and human takeovers.

## Implemented Features

- Dashboard summary and operational KPIs.
- Paginated NDR case listing.
- NDR reason-code filtering.
- Individual case details.
- Shipment event timeline.
- Multilingual conversation history.
- Human takeover activation and release.
- Analytics by reason, workflow, language and event type.
- Tenant-scoped bearer authorization.
- Best-effort PII masking in conversation responses.
- Shipment status initialization during open NDR ingestion.

## REST API Endpoints

All operations endpoints require an Authorization Bearer header
containing the registered sandbox tenant API key.

| Method | Endpoint |
|--------|----------|
| GET | /api/ops/summary |
| GET | /api/ops/cases |
| GET | /api/ops/cases/{caseId} |
| GET | /api/ops/cases/{caseId}/timeline |
| GET | /api/ops/analytics |
| GET | /api/ops/conversations/{conversationId} |
| POST | /api/ops/conversations/{conversationId}/takeover |
| POST | /api/ops/conversations/{conversationId}/release |

## Configuration

DELLIVERY_OPS_ENABLED=true

The frontend development proxy defaults to localhost:8081.
The target can be overridden using BACKEND_URL.

## Security

- Tenant identity is derived from the supplied bearer credential.
- Unknown and inactive tenants are rejected.
- Cross-tenant resource access is rejected.
- Raw customer and address objects are excluded from case DTOs.
- Stored TMS credentials are not exposed by operations APIs.
- Conversation responses apply best-effort PII masking.

## Verification

- Total automated tests: 138
- Operations integration tests: 16
- Failures: 0
- Errors: 0
- Skipped: 0
- Database migrations: 8
- Final Maven result: BUILD SUCCESS

All eight operations endpoints were verified against live
sandbox data before the shipment status initialization fix.

The final shipment status fix passed automated regression tests.
Tamil UTF-8 response encoding was also verified successfully.

## Known Limitations

- Local testing uses H2 rather than PostgreSQL.
- Local shipment status is not continuously synchronized with TMS.
- Completed workflows do not imply successful delivery.
- Sandbox credentials are used instead of dedicated operator RBAC.
- Regex-based PII masking is not exhaustive.
- Human takeover pauses automated replies but does not yet
  provide an external human messaging transport.
- Case listing currently uses per-case repository lookups.

## Next Phase

Phase 6B: React operations dashboard with live backend integration.