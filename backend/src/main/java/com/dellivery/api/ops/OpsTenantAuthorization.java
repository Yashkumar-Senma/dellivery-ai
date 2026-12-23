package com.dellivery.api.ops;

import com.dellivery.evaluation.EvaluationCredentialService;
import com.dellivery.persistence.TenantEntity;
import com.dellivery.persistence.TenantRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OpsTenantAuthorization {

    private final EvaluationCredentialService credentialService;
    private final TenantRepository tenantRepository;

    public OpsTenantAuthorization(
            EvaluationCredentialService credentialService,
            TenantRepository tenantRepository) {

        this.credentialService = credentialService;
        this.tenantRepository = tenantRepository;
    }

    public String authorize(String authorization) {

        if (authorization == null
                || !authorization.startsWith("Bearer ")) {
            throw unauthorized();
        }

        String apiKey = authorization.substring(7);

        if (apiKey.isBlank()
                || apiKey.length() > 4096
                || !apiKey.equals(apiKey.trim())) {
            throw unauthorized();
        }

        String tenantId;

        try {
            tenantId = credentialService.tenantIdFor(apiKey);
        } catch (IllegalArgumentException exception) {
            throw unauthorized();
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Authorization service unavailable");
        }

        TenantEntity tenant = tenantRepository
                .findById(tenantId)
                .filter(TenantEntity::isActive)
                .orElseThrow(this::unauthorized);

        return tenant.getTenantId();
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid operations credentials");
    }
}