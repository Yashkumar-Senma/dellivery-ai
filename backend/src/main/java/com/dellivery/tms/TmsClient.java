package com.dellivery.tms;

import com.dellivery.tms.dto.AddressUpdateRequest;
import com.dellivery.tms.dto.NdrPage;
import com.dellivery.tms.dto.OptOutRequest;
import com.dellivery.tms.dto.PaymentModeRequest;
import com.dellivery.tms.dto.PincodeResponse;
import com.dellivery.tms.dto.ReattemptRequest;
import com.dellivery.tms.dto.RtoRequest;
import com.dellivery.tms.dto.ShipmentDto;
import jakarta.validation.Validator;
import java.util.Objects;
import java.util.function.Consumer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;

/** Typed HTTP adapter for the Dellivery TMS API. This class deliberately does not log requests or responses. */
public class TmsClient {

    private static final String AUTHORIZATION = HttpHeaders.AUTHORIZATION;
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final RestClient restClient;
    private final TmsProperties properties;
    private final TmsRetryPolicy retryPolicy;
    private final Validator validator;

    public TmsClient(RestClient restClient, TmsProperties properties,
            TmsRetryPolicy retryPolicy, Validator validator) {
        this.restClient = restClient;
        this.properties = properties;
        this.retryPolicy = retryPolicy;
        this.validator = validator;
    }

    public NdrPage getNdrPage(String status, int page, int perPage, String awb) {
        return getNdrPage(status, page, perPage, awb, null);
    }

    public NdrPage getNdrPage(String status, int page, int perPage, String awb, String apiKey) {
        if (page < 1 || perPage < 1) {
            throw new IllegalArgumentException("NDR page and page size must be positive");
        }
        String credential = resolveApiKey(apiKey);
        return retryPolicy.execute(credential, () -> withStatusHandling(restClient.get()
                .uri(uriBuilder -> {
                    var uri = uriBuilder.path("/v1/ndr")
                            .queryParam("status", status)
                            .queryParam("page", page)
                            .queryParam("per_page", perPage);
                    if (awb != null && !awb.isBlank()) {
                        uri.queryParam("awb", awb);
                    }
                    return uri.build();
                })
                .header(AUTHORIZATION, "Bearer " + credential)
                .retrieve()).body(NdrPage.class));
    }

    /** Fetches and hands off pages one at a time; it does not accumulate NDR records in memory. */
    public void forEachNdrPage(String status, int perPage, String awb, Consumer<NdrPage> pageConsumer) {
        forEachNdrPage(status, perPage, awb, null, pageConsumer);
    }

    public void forEachNdrPage(String status, int perPage, String awb, String apiKey,
            Consumer<NdrPage> pageConsumer) {
        Objects.requireNonNull(pageConsumer, "pageConsumer");
        if (perPage < 1) {
            throw new IllegalArgumentException("NDR page size must be positive");
        }
        int pageNumber = 1;
        while (true) {
            NdrPage page = getNdrPage(status, pageNumber, perPage, awb, apiKey);
            pageConsumer.accept(page);
            Integer nextPage = page.nextPage();
            if (nextPage == null) {
                return;
            }
            if (nextPage <= pageNumber) {
                throw new TmsClientException("TMS returned invalid pagination metadata");
            }
            pageNumber = nextPage;
        }
    }

    public ShipmentDto getShipment(String awb) {
        return getShipment(awb, null);
    }

    public ShipmentDto getShipment(String awb, String apiKey) {
        requirePathValue(awb, "AWB");
        String credential = resolveApiKey(apiKey);
        return retryPolicy.execute(credential, () -> withStatusHandling(restClient.get()
                .uri("/v1/shipments/{awb}", awb)
                .header(AUTHORIZATION, "Bearer " + credential)
                .retrieve()).body(ShipmentDto.class));
    }

    public PincodeResponse getPincode(String pincode) {
        return getPincode(pincode, null);
    }

    public PincodeResponse getPincode(String pincode, String apiKey) {
        requirePathValue(pincode, "pincode");
        String credential = resolveApiKey(apiKey);
        return retryPolicy.execute(credential, () -> withStatusHandling(restClient.get()
                .uri("/v1/pincodes/{pincode}", pincode)
                .header(AUTHORIZATION, "Bearer " + credential)
                .retrieve()).body(PincodeResponse.class));
    }

    public void reattempt(String awb, ReattemptRequest request, String idempotencyKey) {
        reattempt(awb, request, idempotencyKey, null);
    }

    public void reattempt(String awb, ReattemptRequest request, String idempotencyKey, String apiKey) {
        writeShipmentAction(awb, "/reattempt", request, idempotencyKey, apiKey);
    }

    public void updateAddress(String awb, AddressUpdateRequest request, String idempotencyKey) {
        updateAddress(awb, request, idempotencyKey, null);
    }

    public void updateAddress(String awb, AddressUpdateRequest request,
            String idempotencyKey, String apiKey) {
        writeShipmentAction(awb, "/address", request, idempotencyKey, apiKey);
    }

    public void updatePaymentMode(String awb, PaymentModeRequest request, String idempotencyKey) {
        updatePaymentMode(awb, request, idempotencyKey, null);
    }

    public void updatePaymentMode(String awb, PaymentModeRequest request,
            String idempotencyKey, String apiKey) {
        writeShipmentAction(awb, "/payment-mode", request, idempotencyKey, apiKey);
    }

    public void markRto(String awb, RtoRequest request, String idempotencyKey) {
        markRto(awb, request, idempotencyKey, null);
    }

    public void markRto(String awb, RtoRequest request, String idempotencyKey, String apiKey) {
        writeShipmentAction(awb, "/rto", request, idempotencyKey, apiKey);
    }

    public void optOut(String awb, String idempotencyKey) {
        optOut(awb, idempotencyKey, null);
    }

    public void optOut(String awb, String idempotencyKey, String apiKey) {
        writeShipmentAction(awb, "/opt-out", new OptOutRequest(), idempotencyKey, apiKey);
    }

    private void writeShipmentAction(String awb, String action, Object payload,
            String idempotencyKey, String apiKey) {
        requirePathValue(awb, "AWB");
        requireIdempotencyKey(idempotencyKey);
        validatePayload(payload);
        String credential = resolveApiKey(apiKey);
        String path = "/v1/shipments/{awb}" + action;
        retryPolicy.execute(credential, () -> {
            withStatusHandling(restClient.post()
                    .uri(path, awb)
                    .header(AUTHORIZATION, "Bearer " + credential)
                    .header(IDEMPOTENCY_KEY, idempotencyKey)
                    .body(payload)
                    .retrieve()).toBodilessEntity();
            return null;
        });
    }

    private RestClient.ResponseSpec withStatusHandling(RestClient.ResponseSpec responseSpec) {
        return responseSpec.onStatus(HttpStatusCode::isError, (request, response) -> {
            String retryAfter = response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
            throw new TmsHttpStatusException(response.getStatusCode().value(), retryAfter);
        });
    }

    private String resolveApiKey(String explicitApiKey) {
        String apiKey = explicitApiKey == null ? properties.getApiKey() : explicitApiKey;
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("TMS API key is not configured");
        }
        return apiKey;
    }

    private void validatePayload(Object payload) {
        if (payload == null || !validator.validate(payload).isEmpty()) {
            throw new IllegalArgumentException("Invalid TMS request payload");
        }
    }

    private void requireIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("A caller-supplied idempotency key is required");
        }
    }

    private void requirePathValue(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
    }
}
