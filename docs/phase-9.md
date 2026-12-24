# Phase 9 - PostgreSQL Integration

## Database configuration

- PostgreSQL server: 17.10.
- PostgreSQL client: 18.3.
- Database: dellivery.
- Dedicated application role: dellivery_app.
- Database encoding: UTF8.
- Spring Boot profile: postgres.
- Credentials supplied through environment variables.
- Hibernate schema management: validate.
- Flyway manages database migrations.

## Verified results

- PostgreSQL application authentication successful.
- Backend health endpoint returned UP.
- All 11 Flyway migrations applied successfully.
- Ten database tables created, including Flyway history.
- Hindi and Tamil Unicode character-count checks passed.
- Hindi customer conversation completed successfully.
- Confirmation-before-write-back checks passed.
- TMS delivery reattempt successfully scheduled.
- COD amount and payment mode preserved.
- Five conversation messages persisted.
- Encrypted credential field present.
- Customer session token hash stored.
- Persistent idempotency record marked SUCCEEDED.
- Eight persistence comparison checks passed.
- Five duplicate confirmation replay checks passed.
- Exactly one TMS reattempt event recorded.

## Environment variables

DB_HOST
DB_PORT
DB_NAME
DB_USERNAME
DB_PASSWORD
EVAL_ENCRYPTION_KEY
DELLIVERY_CUSTOMER_IDENTITY_SECRET

Encryption and customer identity secrets must remain
stable across application restarts.

## Start backend

From the backend directory:

    mvn spring-boot:run "-Dspring-boot.run.profiles=postgres"

## Limitations

- PostgreSQL verification was performed locally.
- Cloud database deployment remains pending.
- Persistence comparisons do not cover every possible
  database failure or concurrent request scenario.
- Restart logs should be retained separately as evidence.
- PowerShell response decoding may display garbled Unicode
  despite correct browser and database encoding.
- Previous H2 development data was not migrated.
- Sandbox results do not establish actual delivery recovery
  rates or financial savings.