
package com.dellivery.agent;

import java.util.regex.Pattern;

/**
 * Removes common sensitive customer information
 * before sending messages to the AI model.
 */
public final class PiiMasker {

    private PiiMasker() {
    }

    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"
    );

    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(?:\\+91[\\s-]?|0)?[6-9](?:[\\s-]?\\d){9}(?!\\d)"
    );

    private static final Pattern AADHAAR = Pattern.compile(
            "(?<!\\d)\\d{4}[ -]?\\d{4}[ -]?\\d{4}(?!\\d)"
    );

    private static final Pattern PINCODE = Pattern.compile(
            "(?<!\\d)\\d{6}(?!\\d)"
    );

    private static final Pattern URL = Pattern.compile(
            "(?i)https?://\\S+"
    );

    private static final Pattern ADDRESS = Pattern.compile(
            "(?iu)\\b(?:address|landmark|flat|house|apartment|street)"
            + "\\s*[:=]\\s*[^;\\r\\n]+"
    );

    public static String mask(String message) {

        if (message == null || message.isBlank()) {
            return "";
        }

        String masked = message;

        masked = EMAIL.matcher(masked)
                .replaceAll("[EMAIL]");

        masked = PHONE.matcher(masked)
                .replaceAll("[PHONE]");

        masked = AADHAAR.matcher(masked)
                .replaceAll("[IDENTITY_NUMBER]");

        masked = PINCODE.matcher(masked)
                .replaceAll("[PINCODE_OR_CODE]");

        masked = URL.matcher(masked)
                .replaceAll("[URL]");

        masked = ADDRESS.matcher(masked)
                .replaceAll("[ADDRESS]");

        return masked;
    }
}
