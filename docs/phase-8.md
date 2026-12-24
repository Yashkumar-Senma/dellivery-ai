# Phase 8 - Secure Customer Chat

## Implemented features

- Responsive WhatsApp-style customer web interface.
- Separate customer and operations interfaces.
- Cryptographically generated customer session tokens.
- SHA-256 token hashes stored in the database.
- Seven-day customer session expiry.
- Session rotation and explicit revocation.
- Tenant-scoped conversation access.
- Customer message rate limiting.
- Duplicate message submission protection.
- Automatic transcript refresh.
- Human takeover status display.
- Validated sandbox payment links.
- Deterministic request-response message ordering.
- Operator-managed customer session generation.

## Customer API

GET /api/customer/chat
POST /api/customer/chat/messages

Authentication uses a customer session bearer token.

## Operator API

POST /api/ops/conversations/{conversationId}/customer-session
DELETE /api/ops/conversations/{conversationId}/customer-session

Authentication uses the registered sandbox tenant API key.

## Database migrations

- V9: Customer chat sessions.
- V10: Tenant-scoped conversation foreign key.
- V11: Customer message rate limiting.

## Verified results

- Backend regression: 188 tests passed.
- Frontend production build: successful.
- All 11 Flyway migrations applied successfully on H2.
- Customer token rotation and revocation verified live.
- Revoked token read and write requests rejected with 401.
- Browser-to-TMS delivery reattempt verified.
- Duplicate confirmation produced one TMS reattempt event.
- COD amount and payment mode preserved.
- Correct customer and assistant message ordering verified.

## Limitations

- This is a WhatsApp-style web interface, not an actual
  WhatsApp messaging integration.
- Human takeover pauses automated responses; operator
  outbound messaging is not implemented.
- Payment links belong to the sandbox environment.
- Distinct turns with identical timestamps use message
  IDs as ordering tie-breakers.
- Rate limiting is per customer session, not global.
- PostgreSQL and production deployment remain pending.
- The customer session URL must be treated as a secret.
- The before-confirmation browser check requires a fresh
  test because the earlier check ran after confirmation.