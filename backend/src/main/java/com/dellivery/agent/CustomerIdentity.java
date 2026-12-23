package com.dellivery.agent;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class CustomerIdentity {

    private CustomerIdentity() {
    }

    public static Optional<String> normalizePhone(String phone) {

        if (phone == null || phone.isBlank()) {
            return Optional.empty();
        }

        String normalized = phone.trim()
                .replaceAll("[\\s()\\-]", "");

        if (normalized.startsWith("+91")) {
            normalized = normalized.substring(3);
        } else if (normalized.matches("91[6-9][0-9]{9}")) {
            normalized = normalized.substring(2);
        } else if (normalized.matches("0[6-9][0-9]{9}")) {
            normalized = normalized.substring(1);
        }

        if (!normalized.matches("[6-9][0-9]{9}")) {
            return Optional.empty();
        }

        return Optional.of("+91" + normalized);
    }

    public static Optional<String> customerKey(
            String tenantId,
            String phone,
            byte[] secret) {

        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException(
                    "Tenant identifier is required");
        }

        if (secret == null || secret.length < 32) {
            throw new IllegalArgumentException(
                    "Customer identity secret must be at least 32 bytes");
        }

        return normalizePhone(phone).map(normalized -> {
            try {
                Mac mac = Mac.getInstance("HmacSHA256");

                mac.init(new SecretKeySpec(
                        secret, "HmacSHA256"));

                String input = tenantId.length()
                        + ":" + tenantId
                        + ":" + normalized;

                byte[] digest = mac.doFinal(
                        input.getBytes(StandardCharsets.UTF_8));

                return HexFormat.of().formatHex(digest);

            } catch (java.security.GeneralSecurityException e) {
                throw new IllegalStateException(
                        "Customer identity generation failed", e);
            }
        });
    }
}