# Competition evaluation API

The evaluation routes are enabled with `EVAL_ENABLED=true` and use the exact contracts:

- `POST /api/eval/conversations`
	- Request: `{"awb":"...","tms_api_key":"..."}`
	- Response: `{"conversation_id":"...","messages":[{"text":"..."}]}`
- `POST /api/eval/conversations/{conversationId}/messages`
	- Request: `{"text":"..."}`
	- Response: `{"messages":[{"text":"..."}]}`

Tenant ID and message ID are generated internally. The evaluator tenant is derived using a server secret; the TMS key is encrypted at rest. Configure `EVAL_ENCRYPTION_KEY` with at least 32 random bytes. The message route resolves the key from the persisted conversation and waits for a confirmed TMS reattempt write before returning. Repeated confirmations use persistent idempotency and cannot reschedule the write.

The conversation must be started by NDR ingestion through the start route. Only customer-confirmed reattempts are supported in this phase. Tests mock intent classification and TMS writes; automated tests do not invoke Bedrock or contact the TMS sandbox. Never store real customer transcripts or secrets in this directory.
