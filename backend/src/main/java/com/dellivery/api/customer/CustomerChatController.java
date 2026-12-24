package com.dellivery.api.customer;

import com.dellivery.customer.CustomerChatService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/customer/chat")
@ConditionalOnProperty(
        name = "dellivery.customer.chat.enabled",
        havingValue = "true")
public class CustomerChatController {

    private final CustomerChatService chatService;

    public CustomerChatController(
            CustomerChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping
    public ResponseEntity<CustomerChatService.ChatResponse> chat(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String authorization) {

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(chatService.getChat(
                        extractToken(authorization)));
    }

    @PostMapping("/messages")
    public ResponseEntity<CustomerChatService.ChatResponse> message(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false)
            String authorization,
            @RequestBody MessageRequest request) {

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST);
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(chatService.sendMessage(
                        extractToken(authorization),
                        request.messageId(),
                        request.text()));
    }

    private String extractToken(String authorization) {

        if (authorization == null
                || !authorization.startsWith("Bearer ")) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED);
        }

        return authorization.substring(7).trim();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> statusError(
            ResponseStatusException exception) {

        String message = switch (
                exception.getStatusCode().value()) {

            case 400 -> "Invalid customer request";
            case 401 -> "Invalid or expired customer session";
            case 403 -> "Access denied";
            case 404 -> "Conversation not found";
            case 409 -> "Conversation is unavailable";
            case 429 -> "Too many requests";
            default -> "Customer chat is unavailable";
        };

        return ResponseEntity
                .status(exception.getStatusCode())
                .cacheControl(CacheControl.noStore())
                .body(new ErrorResponse(message));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> unavailable() {

        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .cacheControl(CacheControl.noStore())
                .body(new ErrorResponse(
                        "Customer chat is temporarily unavailable"));
    }

    public record MessageRequest(
            String messageId,
            String text) {}

    public record ErrorResponse(String error) {}
}