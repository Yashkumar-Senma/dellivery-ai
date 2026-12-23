package com.dellivery.agent;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class PiiMaskerTest {

    @Test
    void masksPhoneNumber() {
        assertThat(PiiMasker.mask("Call me at +91 9876543210 tomorrow"))
                .contains("[PHONE]", "tomorrow")
                .doesNotContain("9876543210");
    }

    @Test
    void masksEmailAddress() {
        assertThat(PiiMasker.mask("Email customer@example.com"))
                .contains("[EMAIL]")
                .doesNotContain("customer@example.com");
    }

    @Test
    void masksIdentityNumber() {
        assertThat(PiiMasker.mask("ID: 1234 5678 9012"))
                .contains("[IDENTITY_NUMBER]")
                .doesNotContain("1234 5678 9012");
    }

    @Test
    void masksPincode() {
        assertThat(PiiMasker.mask("Pincode 400013"))
                .contains("[PINCODE_OR_CODE]")
                .doesNotContain("400013");
    }

    @Test
    void masksStructuredAddress() {
        assertThat(PiiMasker.mask(
                "Address: Flat 302, Sunrise Apartments"))
                .contains("[ADDRESS]")
                .doesNotContain("Flat 302");
    }

    @Test
    void masksUrl() {
        assertThat(PiiMasker.mask(
                "Visit https://example.com/payment"))
                .contains("[URL]")
                .doesNotContain("https://example.com");
    }

    @Test
    void preservesDeliveryIntent() {
        String message = "Please deliver tomorrow evening";

        assertThat(PiiMasker.mask(message))
                .isEqualTo(message);
    }

    @Test
    void preservesDeliveryDate() {
        String message = "Deliver on 2026-12-24";

        assertThat(PiiMasker.mask(message))
                .isEqualTo(message);
    }

    @Test
    void handlesNullAndEmptyMessages() {
        assertThat(PiiMasker.mask(null)).isEmpty();
        assertThat(PiiMasker.mask("")).isEmpty();
    }
}