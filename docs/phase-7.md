# Phase 7 - Automated Evaluation Framework

## Implemented features

- Python-based automated evaluation runner.
- Configurable backend and TMS endpoints.
- Dataset validation and scenario selection.
- Dry-run and live execution modes.
- Rate-aware HTTP requests and bounded GET retries.
- Independent sandbox tenant creation for each scenario.
- Before-and-after shipment state verification.
- Confirmation-before-write-back assertions.
- Duplicate mutation detection.
- Privacy-preserving address fingerprints.
- Credential leakage and response safety checks.
- Official payment link validation.
- Local JSON execution reports.
- Improved human takeover intent detection.

## Verified results

- Python automated tests: 71 passed.
- Custom live evaluation scenarios: 12 passed.
- Live scenarios cover reattempt, address correction,
  prepaid conversion, refusal, opt-out, human takeover,
  duplicate confirmation and prompt injection.

## Limitations

- The full official 300-conversation dataset has not
  been evaluated.
- Response safety checks are heuristic and do not
  guarantee detection of every multilingual violation.
- Sandbox results do not establish actual delivery
  recovery rates or financial savings.
- Live execution requires network access and creates
  sandbox test records.

## Execution

From the evaluation directory:

    python -m unittest discover -s tests -v
    python runner.py --dataset datasets/smoke.json
    python runner.py --dataset datasets/smoke.json --execute --limit 1

The default runner mode does not execute live mutations.
Generated reports and local environment files are excluded
from version control.