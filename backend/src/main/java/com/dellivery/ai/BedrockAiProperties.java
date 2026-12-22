package com.dellivery.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "dellivery.ai.bedrock")
public record BedrockAiProperties(String model) {

    public BedrockAiProperties {
        if (model == null || model.isBlank()) {
            model = "global.anthropic.claude-haiku-4-5-20251001-v1:0";
        }
    }
}
