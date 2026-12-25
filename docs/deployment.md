# Dellivery AI - Production Deployment

## Deployment status

Production deployment was verified on December 25, 2026.

| Component | Platform |
|---|---|
| Frontend | Vercel |
| Backend | Render |
| Database | Neon PostgreSQL |
| AI inference | AWS Bedrock |
| External logistics API | Dellivery TMS Sandbox |
| Source repository | GitHub |

## Public URLs

- Application: https://dellivery-ai.vercel.app
- Backend: https://dellivery-ai-backend.onrender.com
- Repository: https://github.com/Yashkumar-Senma/dellivery-ai

## Frontend configuration

- Project directory: frontend
- Framework: React with Vite
- Build command: npm run build
- Output directory: dist
- Relative API requests are forwarded through Vercel rewrites.
- No AWS or database credentials are required in the frontend.

## Backend configuration

- Project directory: backend
- Runtime: Java 21
- Deployment method: Docker
- Database profile: postgres
- Health check: /api/health
- Evaluation endpoints enabled.
- Operations endpoints enabled.
- Customer chat enabled.
- Production background polling disabled.

Runtime configuration and credentials are supplied through
the hosting environment.

See the root .env.example for configuration variable names.

## Database configuration

Neon provides persistent PostgreSQL storage.

Flyway applies schema migrations during backend startup.
Hibernate validates the mapped schema.

Eleven database migrations were successfully applied.

Persistent encryption and customer identity secrets must remain
stable across backend restarts and redeployments.

## AI configuration

Spring AI uses AWS Bedrock Converse.

Configured inference profile:

    global.anthropic.claude-haiku-4-5-20251001-v1:0

AWS credentials and region configuration are provided securely
through the backend environment.

No AWS credentials are stored in the frontend or repository.

## Verified production checks

| Check | Recorded result |
|---|---|
| Backend health endpoint | UP |
| Frontend API proxy | UP |
| Database migrations | 11 successful |
| Private browser access | Passed |
| Unauthorized operations request | HTTP 401 |
| Unauthorized customer chat request | HTTP 401 |
| Production evaluation smoke scenario | Passed |
| Production smoke assertions | 23 passed |
| Customer chat reattempt | Passed |
| Confirmation before write-back | Passed |
| Human takeover and release | Passed |
| Customer session revocation | Passed |

Frontend error recovery was also verified using the local
production preview build.

## Evaluator access

Evaluators can use their authorized TMS sandbox API key and AWB
with the required evaluation endpoints.

Starting an evaluation conversation registers the associated tenant.

The same tenant credential can then be used to access the
operations console.

Customer chat links are generated from the conversation workspace.

No shared production credentials are published.

See evaluation/README.md for executable evaluation commands.

## Availability considerations

The backend uses free-tier Render hosting and may experience
cold starts after inactivity.

The first request may require additional startup time.

The deployment should remain accessible throughout the required
competition evaluation period, ending January 31, 2027.

Continued availability depends on hosting quotas, service policies,
database availability and valid AWS credentials.

Availability through that date has not yet been independently
guaranteed.

## Operational checklist

- Verify both production health endpoints.
- Confirm backend deployment status.
- Monitor database availability.
- Monitor AWS Bedrock authorization and usage limits.
- Monitor hosting quotas.
- Keep production secrets private and stable.
- Revoke temporary customer demonstration sessions.
- Avoid unnecessary deployments during evaluation.
- Review application logs without exposing sensitive data.

## Recovery procedure

If the application becomes unavailable:

1. Check the direct backend health endpoint.
2. Check Render deployment status and sanitized logs.
3. Verify database connectivity.
4. Verify required environment configuration.
5. Verify AWS Bedrock authorization if AI requests fail.
6. Check the Vercel deployment and API rewrite configuration.
7. Restore a previously verified deployment if necessary.

Do not delete the production database or regenerate persistent
encryption secrets as a routine recovery action.

## Limitations

This deployment is a competition MVP, not a production SLA.

Free-tier hosting, heuristic AI classification, single-instance
rate limiting and incomplete crash reconciliation remain
engineering limitations.

Successful sandbox write-backs do not establish actual
delivery recovery or financial savings.
