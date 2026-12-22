package com.dellivery.persistence;

import com.dellivery.tms.TmsClient;
import com.dellivery.tms.dto.AddressUpdateRequest;
import com.dellivery.tms.dto.PaymentModeRequest;
import com.dellivery.tms.dto.ReattemptRequest;
import com.dellivery.tms.dto.RtoRequest;
import org.springframework.stereotype.Service;

/** Tenant-scoped write facade that records stable request keys before calling the TMS. */
@Service
public class PersistentTmsActionService {

    private final PersistentIdempotencyService idempotencyService;
    private final TmsClient tmsClient;

    public PersistentTmsActionService(PersistentIdempotencyService idempotencyService, TmsClient tmsClient) {
        this.idempotencyService = idempotencyService;
        this.tmsClient = tmsClient;
    }

    public boolean reattempt(String tenantId, String awb, ReattemptRequest request, String idempotencyKey) {
        return reattempt(tenantId, awb, request, idempotencyKey, null);
    }

    public boolean reattempt(String tenantId, String awb, ReattemptRequest request,
            String idempotencyKey, String apiKey) {
        return idempotencyService.execute(tenantId, idempotencyKey, "REATTEMPT", request,
                () -> {
                    if (apiKey == null) {
                        tmsClient.reattempt(awb, request, idempotencyKey);
                    } else {
                        tmsClient.reattempt(awb, request, idempotencyKey, apiKey);
                    }
                });
    }

    public boolean updateAddress(String tenantId, String awb, AddressUpdateRequest request, String idempotencyKey) {
        return idempotencyService.execute(tenantId, idempotencyKey, "ADDRESS", request,
                () -> tmsClient.updateAddress(awb, request, idempotencyKey));
    }

    public boolean updatePaymentMode(String tenantId, String awb,
            PaymentModeRequest request, String idempotencyKey) {
        return idempotencyService.execute(tenantId, idempotencyKey, "PAYMENT_MODE", request,
                () -> tmsClient.updatePaymentMode(awb, request, idempotencyKey));
    }

    public boolean markRto(String tenantId, String awb, RtoRequest request, String idempotencyKey) {
        return idempotencyService.execute(tenantId, idempotencyKey, "RTO", request,
                () -> tmsClient.markRto(awb, request, idempotencyKey));
    }

    public boolean optOut(String tenantId, String awb, String idempotencyKey) {
        return idempotencyService.execute(tenantId, idempotencyKey, "OPT_OUT", java.util.Map.of(),
                () -> tmsClient.optOut(awb, idempotencyKey));
    }
}
