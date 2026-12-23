package com.dellivery.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PaymentLinkValidatorTest {

    private static final String AWB = "DLVS1112D202";

    private static final String VALID =
            "https://pay.dellivery.example/" + AWB;

    @Test
    void acceptsOfficialPaymentLink() {
        assertEquals(VALID,
                PaymentLinkValidator.validate(VALID, AWB)
                        .orElseThrow());
    }

    @Test
    void rejectsMissingLink() {
        assertTrue(PaymentLinkValidator.validate(null, AWB).isEmpty());
        assertTrue(PaymentLinkValidator.validate("", AWB).isEmpty());
    }

    @Test
    void rejectsHttp() {
        assertRejected("http://pay.dellivery.example/" + AWB);
    }

    @Test
    void rejectsUntrustedHost() {
        assertRejected("https://malicious.example/" + AWB);
    }

    @Test
    void rejectsHostSuffixAttack() {
        assertRejected(
                "https://pay.dellivery.example.evil.example/" + AWB);
    }

    @Test
    void rejectsUserInfoAttack() {
        assertRejected(
                "https://pay.dellivery.example@evil.example/" + AWB);
    }

    @Test
    void rejectsEmbeddedCredentials() {
        assertRejected(
                "https://user@pay.dellivery.example/" + AWB);
    }

    @Test
    void rejectsDifferentShipment() {
        assertRejected(
                "https://pay.dellivery.example/DLVS99999999");
    }

    @Test
    void rejectsUnexpectedPort() {
        assertRejected(
                "https://pay.dellivery.example:8080/" + AWB);
    }

    @Test
    void rejectsQueryAndFragment() {
        assertRejected(VALID + "?redirect=https://evil.example");
        assertRejected(VALID + "#fragment");
    }

    @Test
    void rejectsJavascriptAndMalformedLinks() {
        assertRejected("javascript:alert(1)");
        assertRejected("not a valid URL");
    }

    @Test
    void rejectsEncodedPathManipulation() {
        assertRejected(
                "https://pay.dellivery.example/%2e%2e/" + AWB);
    }

    @Test
    void rejectsInvalidShipmentIdentity() {
        assertTrue(
                PaymentLinkValidator.validate(VALID, null).isEmpty());

        assertTrue(
                PaymentLinkValidator.validate(VALID, "../other")
                        .isEmpty());
    }

    private void assertRejected(String link) {
        assertTrue(
                PaymentLinkValidator.validate(link, AWB).isEmpty());
    }
}