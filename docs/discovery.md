# Dellivery NDR Rescue - Discovery Note

## 1. Business problem and users

Dellivery serves approximately 2,000 D2C brands. Around 18%
of COD shipments fail on the first delivery attempt.

The 40-person NDR desk in Gurugram manually contacts customers
using spreadsheets, reaching approximately 35%. Each RTO
costs brands INR 150-200 in two-way freight.

Customers need convenient multilingual communication.
NDR agents need conversation context and human takeover.
Couriers need accurate TMS instructions, while operations
leaders and brands need measurable outcomes.

## 2. Proposed four-week pilot goals

| Metric | Proposed target |
|---|---|
| First customer contact | Within 30 minutes |
| NDR-to-RTO rate | Reduce from 31% to below 24% |
| Reattempt delivery success | Above 70% |
| Median resolution time | Below two hours |
| Cost per actual rescue | Justify costs above INR 10 |

Track response rates, successful resolutions, escalations,
opt-outs, API failures and duplicate actions.

Compare equivalent shipment cohorts using consistent
denominators and fixed follow-up windows.

These are proposed pilot targets, not achieved results.

## 3. MVP scope

- Paginated TMS ingestion and tenant-scoped deduplication.
- Customer web chat in English, Hindi, Hinglish and Tamil.
- Reason-specific opening messages.
- Reattempt scheduling with validated dates and slots.
- Address correction with serviceable pincode validation.
- Prepaid conversion using TMS-generated payment links.
- Confirmed refusal and return-to-origin workflows.
- Explicit confirmation before delivery mutations.
- One reminder, polite abuse handling and STOP suppression.
- Operations dashboard, case filters, timeline and takeover.
- Exact evaluator API contracts.
- Persistent idempotency, bounded retries and rate limiting.

The AI interprets customer intent. Deterministic business
rules authorize external actions.

## 4. Risks and mitigations

| Risk | Mitigation |
|---|---|
| TMS failures and 30/min/key quota | Rate limiting, bounded retries and backoff |
| Duplicate writes | Persistent action keys and payload validation |
| Incorrect delivery instructions | Explicit confirmation and deterministic validation |
| Invalid address | Local address collection and pincode serviceability |
| AI hallucination | Structured classification and localized responses |
| PII exposure | Heuristic masking, encryption and access controls |
| Unsolicited outreach | Persistent customer opt-out suppression |
| Misleading pilot metrics | Separate successful writes from actual deliveries |

## 5. Final implementation alignment

As of December 25, 2026:

The customer web chat, operations console, resolution workflows,
persistent idempotency, human takeover and evaluator hooks
are implemented and deployed.

The configurable reminder defaults to two hours rather than
the originally proposed 30-minute interval.

Production polling is disabled. Automatic escalation after
a second silence interval, webhook ingestion and complete
uncertain-write reconciliation remain incomplete.

Recorded verification includes 259 automated tests and
12 successful custom live scenarios.

The complete official 300-conversation dataset has not
been executed.

## 6. Non-scope and future work

Production WhatsApp integration, actual payment processing,
refunds, discounts, autonomous calls, logistics routing
changes and real brand onboarding are outside the MVP.

Future work includes brand-specific policies, distributed
rate limiting, voice support and actual delivery tracking.

Successful TMS write-backs do not prove actual delivery
recovery or financial savings.

## Sources

Dellivery pilot pack v1.1: client brief, kickoff transcript,
NDR events and sample conversations; TMS sandbox documentation.

Reminder timing and initial language fallback are design
assumptions rather than client-specified requirements.

See README.md and ARCHITECTURE.md for implementation details.
