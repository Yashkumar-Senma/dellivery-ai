package com.dellivery.api;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dellivery.ai.BedrockAiService;
import com.dellivery.api.dev.AiDevController;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;

class AiDevControllerTest {

    private static final ValidatorFactory VALIDATOR_FACTORY = Validation.buildDefaultValidatorFactory();
    private BedrockAiService bedrockAiService;
    private MockMvc mockMvc;

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATOR_FACTORY.close();
    }

    @BeforeEach
    void setUp() {
        bedrockAiService = Mockito.mock(BedrockAiService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AiDevController(bedrockAiService))
            .setValidator(new SpringValidatorAdapter(VALIDATOR_FACTORY.getValidator()))
                .build();
    }

    @Test
    void testEndpointCallsBedrockServiceAndReturnsModelOutput() throws Exception {
        when(bedrockAiService.model()).thenReturn("global.anthropic.claude-haiku-4-5-20251001-v1:0");
        when(bedrockAiService.complete("Say connected.")).thenReturn("Connected.");

        mockMvc.perform(post("/api/dev/ai/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"Say connected.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.model").value("global.anthropic.claude-haiku-4-5-20251001-v1:0"))
                .andExpect(jsonPath("$.response").value("Connected."));

        verify(bedrockAiService).complete("Say connected.");
    }

    @Test
    void rejectsBlankPromptWithoutCallingBedrock() throws Exception {
        mockMvc.perform(post("/api/dev/ai/test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"  \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("A valid prompt is required"));
    }
}
