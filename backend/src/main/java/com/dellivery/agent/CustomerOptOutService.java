package com.dellivery.agent;

import com.dellivery.persistence.CustomerOptOutEntity;
import com.dellivery.persistence.CustomerOptOutRepository;
import com.dellivery.persistence.TenantRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerOptOutService {

    private final CustomerOptOutRepository repository;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final byte[] secret;

    public CustomerOptOutService(
            CustomerOptOutRepository repository,
            TenantRepository tenantRepository,
            ObjectMapper objectMapper,
            Clock clock,
            @Value("${dellivery.customer.identity-secret:}")
            String encodedSecret) {

        this.repository = repository;
        this.tenantRepository = tenantRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;

        if (encodedSecret == null || encodedSecret.isBlank()) {
            this.secret = null;
        } else {
            this.secret = Base64.getDecoder().decode(encodedSecret);

            if (this.secret.length < 32) {
                throw new IllegalArgumentException(
                    "Customer identity secret must be at least 32 bytes");
            }
        }
    }

    public boolean isEnabled() {
        return secret != null;
    }

    public Optional<String> resolveCustomerKey(
            String tenantId,
            String customerData) {

        if (customerData == null || customerData.isBlank()) {
            return Optional.empty();
        }

        String phone;

        try {
            phone = objectMapper.readTree(customerData)
                    .path("phone")
                    .asText("");
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return Optional.empty();
        }

        if (CustomerIdentity.normalizePhone(phone).isEmpty()) {
            return Optional.empty();
        }

        if (!isEnabled()) {
            throw new IllegalStateException(
                    "Customer identity secret is not configured");
        }

        return CustomerIdentity.customerKey(
                tenantId, phone, secret);
    }

    @Transactional(readOnly = true)
    public boolean isOptedOut(
            String tenantId,
            String customerData) {

        return resolveCustomerKey(tenantId, customerData)
                .map(key -> repository
                    .existsByTenantIdAndCustomerKey(tenantId, key))
                .orElse(false);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public boolean registerOptOut(
            String tenantId,
            String customerData,
            UUID conversationId) {

        Optional<String> customerKey =
                resolveCustomerKey(tenantId, customerData);

        if (customerKey.isEmpty()) {
            return false;
        }

        tenantRepository.findActiveForUpdate(tenantId)
                .orElseThrow(() -> new IllegalStateException(
                        "Active tenant not found"));

        String key = customerKey.get();

        if (!repository.existsByTenantIdAndCustomerKey(
                tenantId, key)) {

            repository.save(new CustomerOptOutEntity(
                    tenantId,
                    key,
                    clock.instant(),
                    conversationId));
        }

        return true;
    }
}