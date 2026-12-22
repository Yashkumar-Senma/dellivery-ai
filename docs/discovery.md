# Dellivery NDR rescue — discovery note

## Users and current workflow
Dellivery handles deliveries for about 2,000 D2C brands. About 18% of COD shipments fail on the first attempt (non-delivery report/NDR). The 40-person NDR desk in Gurugram calls customers from spreadsheets and reaches approximately 35%, often after a return has already been initiated. Each RTO costs a brand ₹150–₹200 in two-way freight. Customers need convenient communication in their language; NDR desk agents need context and a takeover mechanism; couriers need accurate instructions from the TMS; operations leadership and brands need measurable results. The TMS team needs predictable traffic and no duplicate re-attempts.

## Four-week pilot goals and measurement
- Initiate customer contact within 30 minutes of the failed delivery (measure attempted_at → first outbound message; monitor late cases separately).
- Reduce pilot-brand NDR-to-RTO rate from 31% to below 24% (confirmed RTOs / eligible NDR shipments; compare like-for-like cohorts over a fixed follow-up window).
- Achieve re-attempt success above 70% (delivered shipments / matured re-attempted shipments).
- Median resolution time under two hours (first contact → confirmed terminal outcome; show unresolved cases separately).
- Monitor contacted, resolved, rescue-action rate, actual successful rescues, escalation and opt-out rates; count each shipment once per cohort. Track API errors, duplicates, reminder counts and serviceability failures. Report cost per actual rescue, and separately the cost per successful rescue action when delivery data is unavailable. Finance requires justification above ₹10 per rescue.

## Five-day MVP scope
Poll the paginated TMS NDR feed, optionally accept webhook notifications, deduplicate by tenant and NDR ID, and create one conversation per event. Use a web customer chat in English, Hindi, Hinglish and Tamil (default to the supplied preference or English; adapt to replies). Handle the five supplied NDR reasons: unreachable, address issue, requested future delivery, refusal and COD not ready. Collect and explicitly confirm the requested change before writing it: delivery day and slot; house/flat address, city, landmark and serviceable six-digit pincode; prepaid switch; or return when the customer confirms refusal/not ordered. Never guess missing details. If prepaid is requested, use TMS to initiate the change; TMS sends the payment link. Send one reminder after 30 minutes of initial silence and escalate after another 30 minutes without a reply (proposed timing, pending client review). Close abusive conversations politely without write-back. Explicit STOP triggers the opt-out operation, a single acknowledgement and suppression of further outreach.

Build a live ops queue with filters, conversations, takeover, shipment timeline and metrics. Include exact evaluator hooks, reliable per-key rate limiting, safe retries, persisted idempotency keys and reconciliation for uncertain write responses. Preserve outcome history and secure customer data. Validate against the 300 supplied conversations and an isolated sandbox tenant.

## Non-scope and trade-offs
No production WhatsApp, real customer messaging, refund/discount authorization, payment processing, logistics routing changes, autonomous calls, or actual brand onboarding. Web chat demonstrates channel behavior; actual delivery confirmation depends on TMS visibility. Start with polling and a bounded single-instance deployment; add webhook hints, multi-instance coordination and voice only after mandatory flows work. Do not claim an address change or prepaid switch guarantees delivery. Treat a rescue action as a proxy until delivery is confirmed.

## Risks and mitigations
| Risk | Mitigation |
|---|---|
| TMS 500s, dropped responses, 30/min/key quota | Shared per-key limiter, Retry-After, backoff/jitter, paginated polling; stable idempotency key persisted before writes, reconcile uncertain outcomes and escalate if needed. |
| Duplicate courier assignments | Serialize actions per shipment; reuse the exact key and payload on retries, never create another write for an uncertain result. |
| Incorrect date or address | Validate today to +3 days in IST, excluding Sunday, allowed slots, six-digit and serviceable pincode; confirm details; retain partial corrections. |
| Language ambiguity and hallucination | Structured intent extraction, deterministic policy checks and localized templates; clarify rather than infer uncertain changes. |
| PII exposure and unsolicited contact | Keep raw address extraction local; mask names, phone numbers, addresses and identifiers before LLM calls/logging; secure storage, access control; persistent STOP suppression across conversations; no refund/discount/free-delivery promises. |
| Missing notifications or nonresponse | Poll even with webhooks; exactly one reminder, then human handoff; record queue age and outreach state. |
| Pilot overclaims | Distinguish successful writes, actual deliveries and RTO avoidance; use consistent denominators and observe mature cohorts. |

Sources: Dellivery pilot pack v1.1 (client brief, kickoff transcript, NDR events, sample conversations); TMS sandbox documentation. Reminder timing and initial language fallback are design assumptions, not client-specified timings.
