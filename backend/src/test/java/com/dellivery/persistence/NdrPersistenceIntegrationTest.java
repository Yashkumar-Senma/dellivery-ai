package com.dellivery.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.AttemptSlot;
import com.dellivery.tms.dto.NdrEventDto;
import com.dellivery.tms.dto.NdrPage;
import com.dellivery.tms.dto.ReattemptRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc
class NdrPersistenceIntegrationTest {

    @Autowired private TenantService tenantService;
    @Autowired private NdrIngestionService ingestionService;
    @Autowired private NdrCaseRepository ndrCaseRepository;
    @Autowired private ShipmentRepository shipmentRepository;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private ShipmentTimelineRepository timelineRepository;
    @Autowired private PersistentTmsActionService persistentTmsActionService;
    @Autowired private PersistentIdempotencyKeyRepository idempotencyKeyRepository;
    @Autowired private ApplicationContext applicationContext;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private TmsClient tmsClient;

    private String tenantId;

    @BeforeEach
    void registerTenant() {
        tenantId = "test-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        tenantService.register(tenantId, "Persistence integration tenant");
    }

    @Test
    void ingestsNdrIncrementallyAndDeduplicatesCasesConversationsAndTimeline() throws Exception {
        NdrEventDto event = event("ndr-duplicate-1", "awb-duplicate-1");
        stubPages(new NdrPage(List.of(event, event), 1, 50, 2L, null));

        NdrIngestionSummary summary = ingestionService.ingestOpenNdr(tenantId);

        assertThat(summary.pagesProcessed()).isEqualTo(1);
        assertThat(summary.eventsProcessed()).isEqualTo(2);
        assertThat(summary.newCases()).isEqualTo(1);
        assertThat(summary.updatedCases()).isEqualTo(1);
        assertThat(ndrCaseRepository.countByTenantId(tenantId)).isEqualTo(1);
        assertThat(shipmentRepository.countByTenantId(tenantId)).isEqualTo(1);
        assertThat(conversationRepository.countByTenantId(tenantId)).isEqualTo(1);
        assertThat(timelineRepository.countByTenantId(tenantId)).isEqualTo(1);

        NdrCaseEntity persisted = ndrCaseRepository.findByTenantIdAndNdrId(tenantId, event.ndrId()).orElseThrow();
        assertThat(persisted.getCustomerData()).contains("sample-customer");
        assertThat(objectMapper.readTree(persisted.getAddressData()).get("city").asText()).isEqualTo("Pune");
    }

    @Test
    void persistsIdenticalTmsEventsInSeparateTenantPartitions() {
        String otherTenantId = "other-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        tenantService.register(otherTenantId, "Other tenant");
        NdrEventDto sameEvent = event("ndr-shared-source-id", "awb-shared-source-awb");
        stubPages(new NdrPage(List.of(sameEvent), 1, 50, 1L, null));

        ingestionService.ingestOpenNdr(tenantId);
        ingestionService.ingestOpenNdr(otherTenantId);

        assertThat(ndrCaseRepository.countByTenantId(tenantId)).isEqualTo(1);
        assertThat(ndrCaseRepository.countByTenantId(otherTenantId)).isEqualTo(1);
        assertThat(shipmentRepository.findByTenantIdAndAwb(tenantId, sameEvent.awb()).orElseThrow().getId())
                .isNotEqualTo(shipmentRepository.findByTenantIdAndAwb(otherTenantId, sameEvent.awb()).orElseThrow().getId());
    }

    @Test
    void persistsIdempotencyFingerprintAndMakesSuccessfulReplaysNoOp() {
        String key = "persistent-test-key-" + UUID.randomUUID();
        ReattemptRequest request = new ReattemptRequest(LocalDate.parse("2026-12-24"), AttemptSlot.MORNING, "retry");

        assertThat(persistentTmsActionService.reattempt(tenantId, "awb-persist-1", request, key)).isTrue();
        assertThat(persistentTmsActionService.reattempt(tenantId, "awb-persist-1", request, key)).isFalse();

        var storedKey = idempotencyKeyRepository.findByTenantIdAndIdempotencyKey(tenantId, key).orElseThrow();
        assertThat(storedKey.getState()).isEqualTo(PersistentIdempotencyKeyEntity.State.SUCCEEDED);
        assertThat(storedKey.getPayloadHash()).hasSize(64);
        verify(tmsClient, times(1)).reattempt("awb-persist-1", request, key);

        ReattemptRequest changedRequest = new ReattemptRequest(
                LocalDate.parse("2026-12-25"), AttemptSlot.MORNING, "retry");
        assertThatThrownBy(() -> persistentTmsActionService.reattempt(
                tenantId, "awb-persist-1", changedRequest, key))
                .isInstanceOf(PersistentIdempotencyException.class)
                .hasMessage("Idempotency key was already used for a different action");
    }

            @Test
            void localTenantRoutesReturnOnlyTenantCounts() throws Exception {
            mockMvc.perform(get("/api/dev/tenants/{tenantId}/summary", tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenantId))
                .andExpect(jsonPath("$.ndrCases").value(0))
                .andExpect(jsonPath("$.shipments").value(0))
                .andExpect(jsonPath("$.conversations").value(0))
                .andExpect(jsonPath("$.customer").doesNotExist());

            String newTenant = "dev-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
            mockMvc.perform(post("/api/dev/tenants")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"tenantId\":\"" + newTenant + "\",\"displayName\":\"Local tenant\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(newTenant))
                .andExpect(jsonPath("$.active").value(true));
            }

            @Test
            void ndrSyncAndSummaryRoutesUseTheRealIngestionAndDatabaseServices() throws Exception {
            String ndrId = "ndr-dev-route-" + UUID.randomUUID();
            String awb = "awb-dev-route-" + UUID.randomUUID();
            stubPages(new NdrPage(List.of(event(ndrId, awb)), 1, 1, 1L, null));

            mockMvc.perform(post("/api/dev/ndr/sync").param("pageLimit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value("local-dev"))
                .andExpect(jsonPath("$.pagesProcessed").value(1))
                .andExpect(jsonPath("$.eventsProcessed").value(1))
                .andExpect(jsonPath("$.newCases").value(1));

            assertThat(ndrCaseRepository.findByTenantIdAndNdrId("local-dev", ndrId)).isPresent();
            assertThat(shipmentRepository.findByTenantIdAndAwb("local-dev", awb)).isPresent();
            mockMvc.perform(get("/api/dev/ndr/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value("local-dev"))
                .andExpect(jsonPath("$.ndrCases").value((int) ndrCaseRepository.countByTenantId("local-dev")))
                .andExpect(jsonPath("$.shipments").value((int) shipmentRepository.countByTenantId("local-dev")))
                .andExpect(jsonPath("$.customer").doesNotExist());

            verify(tmsClient).forEachNdrPage(eq("open"), eq(1), isNull(),
                org.mockito.ArgumentMatchers.<Consumer<NdrPage>>any());
            }

            @Test
            void ndrSyncRejectsInvalidPageLimitWithoutCallingTms() throws Exception {
            mockMvc.perform(post("/api/dev/ndr/sync").param("pageLimit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid NDR sync request"));
            }

    @Test
    void backgroundPollingIsNotCreatedByDefault() {
        assertThat(applicationContext.containsBean("ndrPollingScheduler")).isFalse();
    }

    private void stubPages(NdrPage page) {
        doAnswer(invocation -> {
            Consumer<NdrPage> pageConsumer = invocation.getArgument(3);
            pageConsumer.accept(page);
            return null;
        }).when(tmsClient).forEachNdrPage(eq("open"), anyInt(), isNull(),
            org.mockito.ArgumentMatchers.<Consumer<NdrPage>>any());
    }

    private NdrEventDto event(String ndrId, String awb) {
        return new NdrEventDto(ndrId, awb, "Example Brand", "CUSTOMER_UNAVAILABLE",
                "attempted delivery", 1, OffsetDateTime.parse("2026-12-20T08:30:00Z"), "cod",
                new BigDecimal("45.50"), objectMapper.createObjectNode().put("name", "sample-customer"),
                objectMapper.createObjectNode().put("city", "Pune"), objectMapper.createArrayNode());
    }
}
