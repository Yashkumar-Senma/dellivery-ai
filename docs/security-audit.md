# Repository Security Audit

## Verification

- Sensitive tracked filename inspection completed.
- Initial Git history credential pattern scan completed.
- Gitleaks v8.30.1 used to scan repository history.
- Local Bedrock testing files excluded from Git.
- Previously exposed development customer session revoked.
- Revoked customer session rejected with HTTP 401.

## Reviewed false positive

Gitleaks detected a generic API key in:

evaluation/tests/test_response_safety.py

Commit: 7db236f
Line: 16

The finding is an intentionally synthetic credential used
to test response leakage detection.

A fingerprint-specific exception is recorded in
.gitleaksignore. No global detection rule is disabled.

## Security practices

- Never commit actual AWS credentials.
- Never commit TMS API keys or database passwords.
- Keep encryption secrets in backend environment variables.
- Never expose backend secrets through frontend variables.
- Scan Git history before public releases.
- Rotate or revoke any genuine exposed credential.

## Limitations

Automated secret scanning cannot guarantee the absence
of every possible credential or sensitive data exposure.
## Deployment configuration false positive

Gitleaks flagged lines 29-30 of .env.example
in commit a404d4a.

The flagged content was reviewed and confirmed
to contain no actual credentials.

A fingerprint-specific exception was added.
All global detection rules remain enabled.

## Production security verification

Verification date: December 25, 2026.

| Security control | Recorded verification |
|---|---|
| Unauthorized operations access | HTTP 401 |
| Unauthorized customer chat access | HTTP 401 |
| Customer session revocation | Verified |
| Revoked customer token rejection | HTTP 401 |
| Confirmation before TMS mutation | Verified |
| Human takeover | Verified |
| Persistent idempotency | Verified in recorded local tests |
| Evaluator credential encryption | Implemented |
| Customer token hashing | Implemented |
| Tenant-scoped authorization | Implemented |
| Production secret configuration | Backend environment |
| Git history secret scan | No leaks detected in recorded scan |

The latest recorded Git history scan covered 24 commits.

These results represent specific verification activities and
do not constitute a comprehensive penetration test.

## Production security limitations

- PII masking is heuristic and cannot guarantee complete redaction.
- Operations authentication is tenant-level rather than individual RBAC.
- Evaluation conversation identifiers are sensitive access capabilities.
- Customer session tokens must not be published or logged.
- Rate limiting is coordinated within one backend instance.
- Complete distributed transaction reconciliation is not implemented.
- Multilingual safety coverage is limited to tested scenarios.
- The complete official evaluation dataset has not been executed.

## Secret management requirements

- Keep AWS credentials in the backend environment.
- Never commit database passwords or TMS API keys.
- Keep evaluator encryption and customer identity secrets stable.
- Revoke temporary customer demonstration sessions.
- Review execution reports before publishing them.
- Do not expose raw production logs containing sensitive information.
- Repeat secret scanning before final submission.

No automated secret scanner guarantees detection of every
possible credential exposure.
