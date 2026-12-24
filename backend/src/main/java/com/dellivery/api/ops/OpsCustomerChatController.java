package com.dellivery.api.ops;

import com.dellivery.customer.CustomerChatService;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/ops/conversations")
@ConditionalOnExpression(
        "${dellivery.ops.enabled:false} && ${dellivery.customer.chat.enabled:false}")
public class OpsCustomerChatController {

    private final OpsTenantAuthorization authorization;
    private final CustomerChatService chatService;

    public OpsCustomerChatController(
            OpsTenantAuthorization authorization,
            CustomerChatService chatService) {

        this.authorization = authorization;
        this.chatService = chatService;
    }

    @PostMapping("/{conversationId}/customer-session")
    public ResponseEntity<CustomerChatService.SessionResponse> create(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,
            @PathVariable UUID conversationId) {

        String tenantId = authorization.authorize(bearer);

        if (bearer == null
                || !bearer.startsWith("Bearer ")) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED);
        }

        String apiKey = bearer.substring(7).trim();

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(chatService.createSession(
                        tenantId,
                        conversationId,
                        apiKey));
    }

    @DeleteMapping("/{conversationId}/customer-session")
    public ResponseEntity<Void> revoke(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String bearer,
            @PathVariable UUID conversationId) {

        String tenantId = authorization.authorize(bearer);

        chatService.revokeSessions(
                tenantId, conversationId);

        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }
}