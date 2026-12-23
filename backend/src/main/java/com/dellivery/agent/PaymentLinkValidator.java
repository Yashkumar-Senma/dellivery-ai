package com.dellivery.agent;

import java.net.URI;
import java.util.Optional;

/**
 * Validates payment links supplied by the trusted TMS sandbox.
 * Never constructs a payment URL.
 */
public final class PaymentLinkValidator {

    private static final String TRUSTED_HOST =
            "pay.dellivery.example";

    private PaymentLinkValidator() {
    }

    public static Optional<String> validate(
            String paymentLink, String awb) {

        if (paymentLink == null || paymentLink.isBlank()
                || paymentLink.length() > 2048
                || awb == null
                || !awb.matches("[A-Za-z0-9_-]{1,128}")) {
            return Optional.empty();
        }

        try {
            URI uri = URI.create(paymentLink);

            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || !TRUSTED_HOST.equalsIgnoreCase(uri.getHost())
                    || uri.getRawUserInfo() != null
                    || uri.getRawFragment() != null
                    || uri.getRawQuery() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || !("/" + awb).equals(uri.getRawPath())) {

                return Optional.empty();
            }

            return Optional.of(uri.toASCIIString());

        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}