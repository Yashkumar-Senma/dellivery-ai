package com.dellivery.agent;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CustomerIdentityTest {

    private final byte[] secret = new byte[32];

    @Test
    void normalizesIndianPhoneNumbers() {
        assertThat(CustomerIdentity.normalizePhone("9876543210"))
                .contains("+919876543210");
    }

    @Test
    void normalizesCountryCode() {
        assertThat(CustomerIdentity.normalizePhone("+91 98765-43210"))
                .contains("+919876543210");
    }

    @Test
    void rejectsMaskedNumbers() {
        assertThat(CustomerIdentity.normalizePhone("98XXXX3210"))
                .isEmpty();
    }

    @Test
    void rejectsInvalidNumbers() {
        assertThat(CustomerIdentity.normalizePhone("12345"))
                .isEmpty();
    }

    @Test
    void rejectsMissingPhone() {
        assertThat(CustomerIdentity.normalizePhone(null))
                .isEmpty();
    }

    @Test
    void sameCustomerProducesSameKey() {
        assertThat(CustomerIdentity.customerKey(
                "tenant-a", "9876543210", secret))
                .isEqualTo(CustomerIdentity.customerKey(
                        "tenant-a", "+919876543210", secret));
    }

    @Test
    void differentTenantsProduceDifferentKeys() {
        assertThat(CustomerIdentity.customerKey(
                "tenant-a", "9876543210", secret))
                .isNotEqualTo(CustomerIdentity.customerKey(
                        "tenant-b", "9876543210", secret));
    }

    @Test
    void differentCustomersProduceDifferentKeys() {
        assertThat(CustomerIdentity.customerKey(
                "tenant-a", "9876543210", secret))
                .isNotEqualTo(CustomerIdentity.customerKey(
                        "tenant-a", "9876543211", secret));
    }

    @Test
    void generatedKeyContains64HexCharacters() {
        String key = CustomerIdentity.customerKey(
                "tenant-a", "9876543210", secret)
                .orElseThrow();

        assertThat(key).matches("[0-9a-f]{64}");
    }
}