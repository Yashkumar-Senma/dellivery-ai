package com.dellivery.ai;

import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class BedrockAiService {

    private final ChatModel chatModel;
    private final BedrockAiProperties properties;

    public BedrockAiService(
            ChatModel chatModel,
            BedrockAiProperties properties) {

        this.chatModel = chatModel;
        this.properties = properties;
    }

    public String complete(String promptText) {

        if (!StringUtils.hasText(promptText)) {
            throw new IllegalArgumentException(
                    "Prompt is required"
            );
        }

        BedrockChatOptions options = BedrockChatOptions
                .builder()
                .model(properties.model())
                .temperature(0.1)
                .maxTokens(500)
                .build();

        Prompt prompt = new Prompt(promptText, options);

        var response = chatModel.call(prompt);

        if (response == null
                || response.getResult() == null
                || response.getResult().getOutput() == null
                || !StringUtils.hasText(
                    response.getResult().getOutput().getText())) {

            throw new BedrockAiUnavailableException(
                    "Bedrock returned an empty response"
            );
        }

        return response.getResult()
                .getOutput()
                .getText();
    }

    public String model() {
        return properties.model();
    }
}