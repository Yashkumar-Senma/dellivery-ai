# Dellivery AI - Evaluator Quick Start

## 1. Live application

Frontend:
https://dellivery-ai.vercel.app

Backend:
https://dellivery-ai-backend.onrender.com

The backend may require additional startup time after inactivity.

## 2. Check backend availability

Run the following commands in PowerShell.

```powershell
$backend = "https://dellivery-ai-backend.onrender.com"
$tms = "https://d2fx6o52qv8n2b.cloudfront.net"

Invoke-RestMethod `
    -Uri "$backend/api/health" `
    -TimeoutSec 180
```

Expected application status: UP.

## 3. Create an isolated demonstration tenant

Create a fresh isolated sandbox tenant for this walkthrough.

```powershell
$tenant = Invoke-RestMethod `
    -Uri "$tms/v1/sandbox/tenants" `
    -Method Post `
    -ContentType "application/json" `
    -Body (@{
        name = "Dellivery Evaluator Demo"
    } | ConvertTo-Json) `
    -TimeoutSec 90

if (-not $tenant.api_key) {
    throw "Sandbox tenant creation failed."
}

$apiKey = $tenant.api_key
```

Keep the generated API key private.

## 4. Create a demonstration NDR

```powershell
$headers = @{
    Authorization = "Bearer $apiKey"
}

$ndr = Invoke-RestMethod `
    -Uri "$tms/v1/sandbox/ndr" `
    -Method Post `
    -Headers $headers `
    -ContentType "application/json" `
    -Body (@{
        reason_code = "CUSTOMER_NOT_REACHABLE"
        language = "en"
        customer_name = "Demo Customer"
    } | ConvertTo-Json) `
    -TimeoutSec 90

if (-not $ndr.awb) {
    throw "Sandbox NDR creation failed."
}
```

## 5. Initialize the conversation

```powershell
$conversation = Invoke-RestMethod `
    -Uri "$backend/api/eval/conversations" `
    -Method Post `
    -ContentType "application/json" `
    -Body (@{
        awb = $ndr.awb
        tms_api_key = $apiKey
    } | ConvertTo-Json) `
    -TimeoutSec 180

if (-not $conversation.conversation_id) {
    throw "Conversation initialization failed."
}

$conversation.messages |
    Select-Object text
```

This registers the tenant, ingests the NDR and creates
the reason-specific opening message.

## 6. Open the operations console

Copy the generated sandbox key locally:

```powershell
Set-Clipboard -Value $apiKey
```

Open https://dellivery-ai.vercel.app and sign in using
the generated TMS sandbox API key.

After signing in, clear the clipboard:

```powershell
Set-Clipboard -Value " "
```

Navigate to the Conversations section and select
the newly created conversation.

## 7. Test customer chat

Generate a customer session link from the conversation workspace.

Open the link in a separate browser tab.

Send:

    Please deliver my parcel on the next available delivery day in the evening.

Review the proposed delivery date and slot.

Confirm the proposed details when they are correct.

The assistant should request clarification if required.

Verify the resulting conversation state and shipment
timeline in the operations console.

## 8. Test the evaluation API directly

For API-only testing, repeat sections 4 and 5 to create a fresh NDR and conversation before running the following command.

```powershell
$response = Invoke-RestMethod `
    -Uri "$backend/api/eval/conversations/$($conversation.conversation_id)/messages" `
    -Method Post `
    -ContentType "application/json" `
    -Body (@{
        text = "Please reschedule my delivery to the next available day."
    } | ConvertTo-Json) `
    -TimeoutSec 180

$response.messages |
    Select-Object text
```

Follow the assistant's clarification and confirmation requests.

Do not automatically confirm incorrect or incomplete details.

## 9. Additional demonstrations

Use fresh sandbox conversations to demonstrate:

- Address correction and pincode validation.
- Prepaid conversion.
- Refusal and return-to-origin.
- Customer opt-out.
- Human takeover and automation release.
- Repeated confirmation protection.
- Multilingual conversation handling.

## 10. Cleanup and security

Revoke temporary customer session links after testing.

Do not publish sandbox keys, customer tokens or conversation
access identifiers.

The application uses sandbox shipments, not real customer orders.

If a sandbox mutation returns an ambiguous failure, inspect the
existing state before repeating the request.

## 11. Additional documentation

- ../README.md
- ../ARCHITECTURE.md
- ../evaluation/README.md
- deployment.md
- security-audit.md
