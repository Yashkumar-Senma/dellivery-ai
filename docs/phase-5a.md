# Phase 5A — Multilingual conversation replies

## Implementation
- V6 adds nullable `conversation.language`; a conversation initializes from the NDR customer language metadata, or English when missing/unrecognized.
- `ConversationLanguage` recognizes Hindi and Tamil scripts, selected Roman Hindi/Tamil words, and explicit language-switch requests. Short neutral responses like "yes" and a pincode retain the existing language.
- `LocalizedReply` supplies fixed English, Hindi, Hinglish and Tamil templates for greetings, collection, confirmation, outcomes, address validation, opt-out and closure. Slots are localized for display only; TMS still receives its original typed enum.
- `AddressDraft` recognizes Hindi and Tamil address labels as well as existing English labels. The raw address is parsed locally, not passed to Bedrock for translation.
- Explicit confirmation and opt-out recognition remain application-controlled. The evaluation URLs, payloads, tenant isolation, status transitions and idempotency keys remain unchanged.
- No new dependencies or extra LLM calls. Language detection is heuristic; mixed-language phrases and unsupported synonyms can require clarification.

## Verify on Windows
From the original project root (not the extracted update directory):
```powershell
mvn -f backend/pom.xml clean test
```
Start the backend with the normal local profile, AWS environment configuration, and `EVAL_ENABLED=true` plus the existing encryption key. Confirm Flyway migration V6 succeeds. The standalone JDK smoke checks executed during patch preparation passed (177 checks); Java syntax parsing passed. Full Maven tests and live integration verification are required on the developer machine.

Create separate sandbox shipments with language values `en`, `hi`, `hinglish`, `ta`, then use the exact evaluation start and message hooks. Confirm opening and follow-up language, no TMS write until confirmation, one write after repeated confirmation, serviceable pincode, and STOP suppressing reattempts.

## Remaining
Broad PII masking of all LLM-bound messages and diagnostic paths remains Phase 5B. Next: one reminder and escalation; customer web chat and ops console; PostgreSQL deployment, eval harness and final verification. Do not claim production-level language accuracy until measured against the pilot conversations.
