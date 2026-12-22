package com.dellivery.tms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.dellivery.tms.dto.AttemptSlot;
import com.dellivery.tms.dto.NdrPage;
import com.dellivery.tms.dto.PincodeResponse;
import com.dellivery.tms.dto.ReattemptRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TmsClientTest {

    private static final String BASE_URL = "https://tms.example.test";
    private static final String DEFAULT_API_KEY = "default-test-key";

        private static final ValidatorFactory VALIDATOR_FACTORY = Validation.buildDefaultValidatorFactory();
        private static final Validator VALIDATOR = VALIDATOR_FACTORY.getValidator();

        @AfterAll
        static void closeValidatorFactory() {
                VALIDATOR_FACTORY.close();
        }

    private final AtomicLong nanoTime = new AtomicLong();
    private final List<Duration> sleeps = new ArrayList<>();
    private MockRestServiceServer mockServer;
    private TmsClient client;
    private TmsProperties properties;

    @BeforeEach
    void setUp() {
        properties = new TmsProperties();
        properties.setBaseUrl(BASE_URL);
        properties.setApiKey(DEFAULT_API_KEY);
        properties.setMaxRetries(2);
        properties.setInitialBackoff(Duration.ofMillis(100));
        properties.setMaxBackoff(Duration.ofSeconds(2));
        properties.setJitterFactor(0.2);
        createClient(new TmsRateLimiter(30, Duration.ofSeconds(60), nanoTime::get, this::advanceClock));
    }

    @Test
    void followsNextPageAndUsesExplicitRequestCredential() {
        String firstUri = BASE_URL + "/v1/ndr?status=open&page=1&per_page=2";
        String secondUri = BASE_URL + "/v1/ndr?status=open&page=2&per_page=2";
        mockServer.expect(requestTo(firstUri))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer evaluation-key"))
                .andRespond(withSuccess("""
                        {"data":[{"ndr_id":"ndr-a","awb":"awb-a","reason_code":"CUSTOMER_UNAVAILABLE",
                        "courier_remark":"attempted","attempt_no":1,"attempted_at":"2026-12-01T10:00:00Z",
                        "payment_mode":"cod","cod_amount":25.50}],"page":1,"per_page":2,"total":3,"next_page":2}
                        """, MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(secondUri))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer evaluation-key"))
                .andRespond(withSuccess("""
                        {"data":[],"page":2,"per_page":2,"total":3,"next_page":null}
                        """, MediaType.APPLICATION_JSON));

        List<NdrPage> pages = new ArrayList<>();
        client.forEachNdrPage("open", 2, null, "evaluation-key", pages::add);

        assertThat(pages).hasSize(2);
        assertThat(pages.get(0).total()).isEqualTo(3);
        assertThat(pages.get(0).data().getFirst().ndrId()).isEqualTo("ndr-a");
        assertThat(pages.get(0).data().getFirst().attemptNo()).isEqualTo(1);
        assertThat(pages.get(1).nextPage()).isNull();
        mockServer.verify();
    }

        @Test
        void supportsNdrLookupByAwb() {
                mockServer.expect(requestTo(BASE_URL + "/v1/ndr?status=open&page=1&per_page=50&awb=awb-lookup-9"))
                                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + DEFAULT_API_KEY))
                                .andRespond(withSuccess("{\"data\":[],\"page\":1,\"per_page\":50,\"total\":0,\"next_page\":null}",
                                                MediaType.APPLICATION_JSON));

                NdrPage page = client.getNdrPage("open", 1, 50, "awb-lookup-9");

                assertThat(page.total()).isZero();
                mockServer.verify();
        }

    @Test
    void rateLimitsEachOutboundPageRequestForTheSameApiKey() {
        createClient(new TmsRateLimiter(1, Duration.ofSeconds(60), nanoTime::get, this::advanceClock));
        mockServer.expect(requestTo(BASE_URL + "/v1/ndr?status=open&page=1&per_page=1"))
                .andRespond(withSuccess("{\"data\":[],\"page\":1,\"per_page\":1,\"total\":2,\"next_page\":2}", MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(BASE_URL + "/v1/ndr?status=open&page=2&per_page=1"))
                .andRespond(withSuccess("{\"data\":[],\"page\":2,\"per_page\":1,\"total\":2,\"next_page\":null}", MediaType.APPLICATION_JSON));

        client.forEachNdrPage("open", 1, null, ignored -> { });

        assertThat(nanoTime.get()).isGreaterThanOrEqualTo(Duration.ofSeconds(60).toNanos());
        assertThat(sleeps).anyMatch(duration -> duration.compareTo(Duration.ofSeconds(59)) >= 0);
        mockServer.verify();
    }

    @Test
    void honorsRetryAfterForTooManyRequests() {
        mockServer.expect(requestTo(BASE_URL + "/v1/pincodes/560001"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + DEFAULT_API_KEY))
                .andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, "5"));
        mockServer.expect(requestTo(BASE_URL + "/v1/pincodes/560001"))
                .andRespond(withSuccess("{\"pincode\":\"560001\",\"valid\":true,\"serviceable\":true}", MediaType.APPLICATION_JSON));

        PincodeResponse response = client.getPincode("560001");

        assertThat(response.valid()).isTrue();
        assertThat(response.serviceable()).isTrue();
        assertThat(sleeps).anyMatch(duration -> duration.compareTo(Duration.ofSeconds(5)) >= 0);
        mockServer.verify();
    }

    @Test
    void retriesServerErrorsWithBoundedBackoff() {
        String uri = BASE_URL + "/v1/pincodes/123456";
        mockServer.expect(requestTo(uri)).andRespond(withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR));
        mockServer.expect(requestTo(uri)).andRespond(withStatus(org.springframework.http.HttpStatus.BAD_GATEWAY));
        mockServer.expect(requestTo(uri)).andRespond(withSuccess(
                "{\"pincode\":\"123456\",\"valid\":false,\"serviceable\":false}", MediaType.APPLICATION_JSON));

        PincodeResponse response = client.getPincode("123456");

        assertThat(response.valid()).isFalse();
        assertThat(sleeps).hasSize(2).allMatch(delay -> delay.compareTo(Duration.ofSeconds(2)) <= 0);
        mockServer.verify();
    }

    @Test
    void doesNotRetryPermanentBadRequestAndDoesNotExposeResponseBody() {
        mockServer.expect(requestTo(BASE_URL + "/v1/pincodes/000000"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST)
                        .body("private response detail"));

        assertThatThrownBy(() -> client.getPincode("000000"))
                .isInstanceOf(TmsClientException.class)
                .hasMessage("TMS request failed with HTTP 400")
                .hasMessageNotContaining("private response detail");

        assertThat(sleeps).isEmpty();
        mockServer.verify();
    }

        @Test
        void doesNotRetryAuthenticationFailures() {
                mockServer.expect(requestTo(BASE_URL + "/v1/pincodes/560001"))
                                .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED)
                                                .body("secret-bearing auth diagnostic"));

                assertThatThrownBy(() -> client.getPincode("560001"))
                                .isInstanceOf(TmsClientException.class)
                                .hasMessage("TMS request failed with HTTP 401")
                                .hasMessageNotContaining("secret-bearing auth diagnostic");
                assertThat(sleeps).isEmpty();
                mockServer.verify();
        }

    @Test
    void mapsPincodeValidationAndServiceabilityResponse() {
        mockServer.expect(requestTo(BASE_URL + "/v1/pincodes/000000"))
                .andRespond(withSuccess("{\"pincode\":\"000000\",\"valid\":false,\"serviceable\":false}", MediaType.APPLICATION_JSON));

        PincodeResponse response = client.getPincode("000000");

        assertThat(response.pincode()).isEqualTo("000000");
        assertThat(response.valid()).isFalse();
        assertThat(response.serviceable()).isFalse();
        mockServer.verify();
    }

    @Test
    void reusesTheSameIdempotencyKeyAndPayloadAfterAmbiguousWriteFailure() {
        String uri = BASE_URL + "/v1/shipments/awb-77/reattempt";
        String json = "{\"date\":\"2026-12-24\",\"slot\":\"morning\",\"note\":\"evaluation retry\"}";
        mockServer.expect(requestTo(uri))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "stable-evaluation-key"))
                .andExpect(content().json(json))
                .andRespond(withException(new SocketTimeoutException("simulated response timeout")));
        mockServer.expect(requestTo(uri))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "stable-evaluation-key"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + DEFAULT_API_KEY))
                .andExpect(content().json(json))
                .andRespond(withNoContent());

        client.reattempt("awb-77", new ReattemptRequest(
                LocalDate.parse("2026-12-24"), AttemptSlot.MORNING, "evaluation retry"),
                "stable-evaluation-key");

        mockServer.verify();
    }

    @Test
    void refusesWritesWithoutCallerSuppliedIdempotencyKey() {
        assertThatThrownBy(() -> client.reattempt("awb-77",
                new ReattemptRequest(LocalDate.parse("2026-12-24"), AttemptSlot.MORNING, null), " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A caller-supplied idempotency key is required");
        mockServer.verify();
    }

        @Test
        void sendsEmptyJsonObjectForOptOutWrite() {
                mockServer.expect(requestTo(BASE_URL + "/v1/shipments/awb-88/opt-out"))
                                .andExpect(method(HttpMethod.POST))
                                .andExpect(header("Idempotency-Key", "opt-out-stable-key"))
                                .andExpect(content().json("{}"))
                                .andRespond(withNoContent());

                client.optOut("awb-88", "opt-out-stable-key");

                mockServer.verify();
        }

    private void createClient(TmsRateLimiter limiter) {
        RestClient.Builder builder = RestClient.builder();
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        builder.messageConverters(converters -> {
            converters.removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
                        converters.add(0, new MappingJackson2HttpMessageConverter(objectMapper));
        });
        mockServer = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.baseUrl(BASE_URL).build();
        TmsRetryPolicy retryPolicy = new TmsRetryPolicy(properties, limiter, this::advanceClock,
                () -> 0.5, Clock.fixed(Instant.parse("2026-12-22T00:00:00Z"), ZoneOffset.UTC));
        client = new TmsClient(restClient, properties, retryPolicy, VALIDATOR);
    }

    private void advanceClock(Duration duration) {
        sleeps.add(duration);
        nanoTime.addAndGet(duration.toNanos());
    }
}
