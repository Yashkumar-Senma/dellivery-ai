package com.dellivery.api.evaluation;

import com.dellivery.agent.ConversationNotFoundException;
import com.dellivery.evaluation.EvaluationConversationService;
import com.dellivery.persistence.NdrRecordNotFoundException;
import com.dellivery.persistence.PersistentIdempotencyException;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval/conversations")
@ConditionalOnProperty(name = "dellivery.eval.enabled", havingValue = "true")
public class ConversationEvaluationController {

    private static final Set<String> START_FIELDS = Set.of("awb", "tms_api_key");
    private static final Set<String> MESSAGE_FIELDS = Set.of("text");

    private final EvaluationConversationService evaluationService;

    public ConversationEvaluationController(EvaluationConversationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping
    public StartResponse start(@RequestBody JsonNode request) {
        requireExactFields(request, START_FIELDS);
        var started = evaluationService.start(
                requiredText(request, "awb"), requiredText(request, "tms_api_key"));
        return new StartResponse(started.conversationId().toString(),
                (started.openingMessage() == null
                        || started.openingMessage().isBlank())
                        ? List.of()
                        : List.of(new MessageText(started.openingMessage())));
    }

    @PostMapping("/{conversationId}/messages")
    public MessagesResponse sendMessage(@PathVariable UUID conversationId, @RequestBody JsonNode request) {
        requireExactFields(request, MESSAGE_FIELDS);
        String reply = evaluationService.sendMessage(conversationId, requiredText(request, "text"));
        return new MessagesResponse(
                reply == null || reply.isBlank()
                        ? List.of()
                        : List.of(new MessageText(reply)));
    }

    private void requireExactFields(JsonNode request, Set<String> expectedFields) {
        if (request == null || !request.isObject() || request.size() != expectedFields.size()) {
            throw new IllegalArgumentException("Invalid evaluation request");
        }
        var names = request.fieldNames();
        while (names.hasNext()) {
            if (!expectedFields.contains(names.next())) {
                throw new IllegalArgumentException("Invalid evaluation request");
            }
        }
    }

    private String requiredText(JsonNode request, String field) {
        JsonNode value = request.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Invalid evaluation request");
        }
        return value.asText();
    }

    @ExceptionHandler(ConversationNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse("Conversation not found"));
    }

    @ExceptionHandler(NdrRecordNotFoundException.class)
    public ResponseEntity<ErrorResponse> ndrNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse("Open NDR not found"));
    }

    @ExceptionHandler(PersistentIdempotencyException.class)
    public ResponseEntity<ErrorResponse> idempotencyConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("Message or action idempotency conflict"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> badRequest() {
        return ResponseEntity.badRequest().body(new ErrorResponse("Invalid evaluation request"));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> unavailable() {
        // Never propagate TMS, encryption, or model exception text into evaluator responses.
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErrorResponse("Evaluation conversation is temporarily unavailable"));
    }

    public record StartResponse(
            @JsonProperty("conversation_id") String conversationId,
            List<MessageText> messages) { }

    public record MessagesResponse(List<MessageText> messages) { }

    public record MessageText(String text) { }

    public record ErrorResponse(String error) { }
}
