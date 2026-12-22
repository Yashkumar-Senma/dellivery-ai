package com.dellivery.api;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dellivery.api.dev.TmsDevController;
import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.NdrPage;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TmsDevControllerTest {

    private TmsClient tmsClient;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        tmsClient = org.mockito.Mockito.mock(TmsClient.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TmsDevController(tmsClient)).build();
    }

    @Test
    void returnsOnlyConnectivityAndPaginationMetadata() throws Exception {
        when(tmsClient.getNdrPage("open", 1, 1, null))
                .thenReturn(new NdrPage(List.of(), 1, 1, 42L, 2));

        mockMvc.perform(get("/api/dev/tms/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connectivity").value("UP"))
                .andExpect(jsonPath("$.total").value(42))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.per_page").value(1))
                .andExpect(jsonPath("$.next_page").value(2))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.customer").doesNotExist());

        verify(tmsClient).getNdrPage("open", 1, 1, null);
    }

    @Test
    void doesNotExposeFailureDetails() throws Exception {
        when(tmsClient.getNdrPage("open", 1, 1, null))
                .thenThrow(new IllegalStateException("sensitive transport details"));

        mockMvc.perform(get("/api/dev/tms/status"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.connectivity").value("DOWN"))
                .andExpect(jsonPath("$.message").doesNotExist());
    }
}
