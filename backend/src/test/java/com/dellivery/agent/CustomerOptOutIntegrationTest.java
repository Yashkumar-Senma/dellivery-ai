package com.dellivery.agent;

import com.dellivery.persistence.CustomerOptOutRepository;
import com.dellivery.persistence.TenantService;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
    "dellivery.customer.identity-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
    "dellivery.reminder.enabled=false"
})
@ActiveProfiles("local")
class CustomerOptOutIntegrationTest {

    @Autowired
    private CustomerOptOutService service;

    @Autowired
    private CustomerOptOutRepository repository;

    @Autowired
    private TenantService tenantService;

    private String tenantId;

    private static final String CUSTOMER =
            "{\"phone\":\"9876543210\"}";

    @BeforeEach
    void setUp() {
        tenantId = "optout-" + UUID.randomUUID();

        tenantService.register(
                tenantId, "Opt-out Test Tenant");
    }

    @Test
    void customerIsInitiallyNotOptedOut() {
        assertThat(service.isOptedOut(
                tenantId, CUSTOMER)).isFalse();
    }

    @Test
    void persistsCustomerOptOut() {

        boolean registered = service.registerOptOut(
                tenantId,
                CUSTOMER,
                UUID.randomUUID());

        assertThat(registered).isTrue();

        assertThat(service.isOptedOut(
                tenantId, CUSTOMER)).isTrue();
    }

    @Test
    void repeatedOptOutCreatesOnlyOneRecord() {

        service.registerOptOut(
                tenantId, CUSTOMER, UUID.randomUUID());

        service.registerOptOut(
                tenantId, CUSTOMER, UUID.randomUUID());

        assertThat(repository.countByTenantId(tenantId))
                .isEqualTo(1);
    }

    @Test
    void normalizedPhoneMatchesExistingOptOut() {

        service.registerOptOut(
                tenantId, CUSTOMER, UUID.randomUUID());

        assertThat(service.isOptedOut(
                tenantId,
                "{\"phone\":\"+91 98765-43210\"}"))
                .isTrue();
    }

    @Test
    void anotherCustomerIsNotAffected() {

        service.registerOptOut(
                tenantId, CUSTOMER, UUID.randomUUID());

        assertThat(service.isOptedOut(
                tenantId,
                "{\"phone\":\"9876543211\"}"))
                .isFalse();
    }

    @Test
    void anotherTenantIsNotAffected() {

        String anotherTenant = "optout-" + UUID.randomUUID();

        tenantService.register(
                anotherTenant, "Another Test Tenant");

        service.registerOptOut(
                tenantId, CUSTOMER, UUID.randomUUID());

        assertThat(service.isOptedOut(
                anotherTenant, CUSTOMER))
                .isFalse();
    }

    @Test
    void missingPhoneDoesNotCreateCustomerRecord() {

        boolean registered = service.registerOptOut(
                tenantId,
                "{\"name\":\"Test Customer\"}",
                UUID.randomUUID());

        assertThat(registered).isFalse();

        assertThat(repository.countByTenantId(tenantId))
                .isZero();
    }

    @Test
    void maskedPhoneDoesNotCreateCustomerRecord() {

        boolean registered = service.registerOptOut(
                tenantId,
                "{\"phone\":\"98XXXX3210\"}",
                UUID.randomUUID());

        assertThat(registered).isFalse();

        assertThat(repository.countByTenantId(tenantId))
                .isZero();
    }

    @Test
    void malformedCustomerDataIsHandledSafely() {

        assertThat(service.isOptedOut(
                tenantId, "invalid-json"))
                .isFalse();
    }
}