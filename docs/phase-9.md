# Phase 9 - PostgreSQL Integration

## Configuration

- PostgreSQL server: 17.10.
- PostgreSQL client: 18.3.
- Database: dellivery.
- Application role: dellivery_app.
- Database encoding: UTF8.
- Spring Boot profile: postgres.
- Hibernate schema management: validate.
- Flyway-managed database migrations.
- Credentials supplied through environment variables.

## Verified results

- Backend health endpoint returned UP.
- All 11 Flyway migrations applied successfully.
- Ten database tables created.
- Hindi and Tamil Unicode checks passed.
- Complete Hindi customer conversation verified.
- Six confirmation safety checks passed.
- TMS delivery reattempt successfully scheduled.
- COD amount and payment mode preserved.
- Five conversation messages persisted.
- Encrypted credential field present.
- Customer session token hash stored.
- Persistent idempotency record marked SUCCEEDED.
- Eight persistence comparison checks passed.
- Five duplicate confirmation replay checks passed.
- Exactly one TMS reattempt event recorded.

## Required database environment variables

DB_HOST
DB_PORT
DB_NAME
DB_USERNAME
DB_PASSWORD

## Required stable application secrets

EVAL_ENCRYPTION_KEY
DELLIVERY_CUSTOMER_IDENTITY_SECRET

Never commit actual credentials or encryption secrets.

## Local startup

From the backend directory:

    mvn spring-boot:run "-Dspring-boot.run.profiles=postgres"

## Deployment plan

- GitHub public source repository.
- Vercel React frontend.
- Render Spring Boot backend.
- Managed PostgreSQL database.
- Existing AWS Bedrock integration.
- Existing TMS sandbox integration.

AWS EC2 and RDS access is unavailable.

## Limitations

- Cloud deployment remains pending.
- Previous H2 development data was not migrated.
- Restart logs should be retained as additional evidence.
- Persistence checks do not cover every failure scenario.
- PowerShell may incorrectly decode UTF-8 responses.
- Sandbox tests do not establish real delivery recovery
  rates or financial savings.