package com.dellivery.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.prompt.Prompt;

class BedrockAiServiceTest {

    private ChatModel chatModel;
    private BedrockAiService service;

    @BeforeEach
    void setUp() {
        chatModel = mock(ChatModel.class);
        service = new BedrockAiService(chatModel,
                new BedrockAiProperties("global.anthropic.claude-haiku-4-5-20251001-v1:0"));
    }

    @Test
    void delegatesPromptToConfiguredChatModelAndReturnsGeneratedText() {
        ChatResponse response = mock(ChatResponse.class);
        Generation generation = mock(Generation.class);
        AssistantMessage message = mock(AssistantMessage.class);
        when(chatModel.call(any(Prompt.class))).thenReturn(response);
        when(response.getResult()).thenReturn(generation);
        when(generation.getOutput()).thenReturn(message);
        when(message.getText()).thenReturn("Bedrock connection works.");

        assertThat(service.complete("Reply with a short connectivity confirmation."))
                .isEqualTo("Bedrock connection works.");
        assertThat(service.model()).isEqualTo("global.anthropic.claude-haiku-4-5-20251001-v1:0");
        verify(chatModel).call(any(Prompt.class));
    }

    @Test
    void rejectsBlankPromptsWithoutCallingTheModel() {
        assertThatThrownBy(() -> service.complete("  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Prompt is required");
    }

    @Test
    void reportsEmptyModelResponseWithoutExposingProviderDetails() {
        ChatResponse response = mock(ChatResponse.class);
        Generation generation = mock(Generation.class);
        AssistantMessage message = mock(AssistantMessage.class);
        when(chatModel.call(any(Prompt.class))).thenReturn(response);
        when(response.getResult()).thenReturn(generation);
        when(generation.getOutput()).thenReturn(message);
        when(message.getText()).thenReturn(" ");

        assertThatThrownBy(() -> service.complete("test"))
                .isInstanceOf(BedrockAiUnavailableException.class)
                .hasMessage("Bedrock returned an empty response");
    }
}
