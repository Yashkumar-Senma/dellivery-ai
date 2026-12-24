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
