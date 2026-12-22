package com.dellivery.api.dev;

import com.dellivery.ai.BedrockAiService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Local-only, explicitly invoked Bedrock connectivity check. A successful call consumes model usage. */
@RestController
@RequestMapping("/api/dev/ai")
@Profile("local")
public class AiDevController {

    private final BedrockAiService bedrockAiService;

    public AiDevController(BedrockAiService bedrockAiService) {
        this.bedrockAiService = bedrockAiService;
    }

    @PostMapping("/test")
    public AiTestResponse test(@Valid @RequestBody AiTestRequest request) {
        return new AiTestResponse("UP", bedrockAiService.model(),
                bedrockAiService.complete(request.prompt()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<AiErrorResponse> badRequest() {
        return ResponseEntity.badRequest().body(new AiErrorResponse("A valid prompt is required"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<AiErrorResponse> invalidRequest() {
        // Do not return or log rejected prompt contents; prompts may contain sensitive text.
        return ResponseEntity.badRequest().body(new AiErrorResponse("A valid prompt is required"));
    }

    @ExceptionHandler(RuntimeException.class)
public ResponseEntity<AiErrorResponse> unavailable(
        RuntimeException ex) {

    Throwable cause = ex;

    while (cause.getCause() != null
            && cause.getCause() != cause) {
        cause = cause.getCause();
    }

    System.err.println(
        "Bedrock error type: "
        + cause.getClass().getName()
    );

    StackTraceElement[] frames = cause.getStackTrace();

    for (int i = 0; i < Math.min(8, frames.length); i++) {
        System.err.println("  at " + frames[i]);
    }

    return ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(new AiErrorResponse(
                    "Bedrock AI is unavailable"));
}
    public record AiErrorResponse(String error) { }
}
