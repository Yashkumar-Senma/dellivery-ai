package com.dellivery.agent;

import com.dellivery.tms.dto.AddressUpdateRequest;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/** Local, deterministic address extraction. Never calls an LLM. */
record AddressDraft(String line1, String city, String pincode, String landmark) {
    private static final Pattern LABEL = Pattern.compile(
            "(?iu)(?:^|[,;\\n])\\s*(address|line1|house|city|pincode|pin|landmark|पता|शहर|पिनकोड|लैंडमार्क|முகவரி|நகரம்|பின்கோடு|அஞ்சல் குறியீடு|அடையாளம்)\\s*[:=]\\s*");
    private static final Pattern POSTAL = Pattern.compile("(?<![0-9])([0-9]{6})(?![0-9])");

    static AddressDraft empty() {
        return new AddressDraft(null, null, null, null);
    }

    boolean complete() {
        return line1 != null && city != null && pincode != null;
    }

    boolean validPincode() {
        return pincode != null && pincode.matches("[1-9][0-9]{5}");
    }

    AddressUpdateRequest request() {
        return new AddressUpdateRequest(line1, landmark, city, pincode);
    }

    AddressDraft withPincode(String value) {
        return new AddressDraft(line1, city, value, landmark);
    }

    AddressDraft merge(AddressDraft update) {
        return new AddressDraft(or(update.line1, line1), or(update.city, city),
                or(update.pincode, pincode), or(update.landmark, landmark));
    }

    static boolean startsAddressFlow(String text) {
        String lower = text.toLowerCase(Locale.ROOT).strip();
        return lower.matches("(?s).*(?:\\b(?:address|pincode|pin code|landmark|pata|mugavari)\\b|पता|पिनकोड|முகவரி|பின்கோடு|அஞ்சல் குறியீடு|லேண்ட்மார்க்|அடையாளம்|लैंडमार्क).*")
                || (POSTAL.matcher(text).find() && (text.contains(",") || lower.matches("(?s).*[\\p{L}].*")))
                || (lower.matches("(?s).*\\d.*") && lower.matches("(?s).*(road|street|lane|flat|house|block|colony).*"))
                || lower.startsWith("near ");
    }

    static boolean landmarkOnly(String text) {
        String lower = text.toLowerCase(Locale.ROOT).strip();
        return lower.startsWith("landmark") || lower.startsWith("near ")
                || lower.startsWith("लैंडमार्क") || lower.startsWith("அடையாளம்");
    }

    /** Accept labels or a comma-delimited postal address; use missing-field context for a single reply. */
    static AddressDraft parse(String text, AddressDraft existing) {
        String input = text.strip();
        var matcher = LABEL.matcher(input);
        if (matcher.find()) {
            AddressDraft result = empty();
            do {
                String label = matcher.group(1).toLowerCase(Locale.ROOT);
                int start = matcher.end();
                boolean more = matcher.find();
                String value = clean(input.substring(start, more ? matcher.start() : input.length()));
                if (value != null) {
                    result = switch (label) {
                        case "address", "line1", "house", "पता", "முகவரி" -> result.merge(new AddressDraft(value, null, null, null));
                        case "city", "शहर", "நகரம்" -> result.merge(new AddressDraft(null, value, null, null));
                        case "pin", "pincode", "पिनकोड", "பின்கோடு", "அஞ்சல் குறியீடு" -> result.merge(new AddressDraft(null, null, value, null));
                        case "landmark", "लैंडमार्क", "அடையாளம்" -> result.merge(new AddressDraft(null, null, null, value));
                        default -> result;
                    };
                }
                if (!more) break;
            } while (true);
            return result;
        }

        input = input.replaceFirst("(?iu)^(?:please\\s+)?(?:change|update|correct)\\s+(?:my\\s+)?address\\s+to\\s+", "")
                .replaceFirst("(?iu)^(?:my\\s+)?(?:new|correct)\\s+address\\s+(?:is\\s+)?", "")
                .replaceFirst("(?iu)^(?:my\\s+)?address\\s+is\\s+", "");
        if (input.toLowerCase(Locale.ROOT).startsWith("near ")) {
            return new AddressDraft(null, null, null, clean(input));
        }
        var pinMatcher = POSTAL.matcher(input);
        if (pinMatcher.find()) {
            String pin = pinMatcher.group(1);
            String before = input.substring(0, pinMatcher.start())
                    .replaceFirst("(?iu)\\b(?:pincode|pin code|pin)\\s*[:=]?\\s*$", "").strip();
            before = before.replaceFirst("[,;\\s]+$", "");
            String after = input.substring(pinMatcher.end()).replaceFirst("^[,;\\s]+", "");
            String[] parts = Arrays.stream(before.split(",")).map(String::strip)
                    .filter(value -> !value.isEmpty()).toArray(String[]::new);
            if (parts.length >= 2) {
                String street = String.join(", ", Arrays.copyOf(parts, parts.length - 1));
                String city = parts[parts.length - 1];
                return new AddressDraft(clean(street), clean(city), pin,
                        after.toLowerCase(Locale.ROOT).startsWith("near ") ? clean(after) : null);
            }
            if (before.isEmpty() || before.matches("(?iu)(?:pincode|pin code|pin)\\s*[:=]?")) {
                return new AddressDraft(null, null, pin, null);
            }
            if (existing.line1 != null && existing.city == null) {
                return new AddressDraft(null, clean(before), pin, null);
            }
            // Without a separator we cannot safely guess which words are the city.
            return new AddressDraft(null, null, pin, null);
        }
        String lower = input.toLowerCase(Locale.ROOT);
        if (lower.matches("(?s).*(?:refund|discount|password|otp|cancel|tomorrow|not ordered).*")) return empty();
        if (input.matches("[0-9]{1,12}")) return new AddressDraft(null, null, input, null);
        if (existing.line1 == null && input.length() >= 5
                && (input.matches("(?s).*\\d.*") || lower.matches("(?s).*(road|street|lane|flat|house|block|colony).*"))) {
            return new AddressDraft(clean(input), null, null, null);
        }
        if (existing.line1 != null && existing.city == null && input.matches("[\\p{L}\\p{M} .'-]{2,100}")) {
            return new AddressDraft(null, clean(input), null, null);
        }
        return empty();
    }

    private static String clean(String text) {
        String value = text.strip().replaceFirst("[,;]+$", "").strip();
        return value.isEmpty() || value.length() > 500 ? null : value;
    }

    private static String or(String candidate, String existing) {
        return candidate != null ? candidate : existing;
    }

    @Override public String toString() { return "AddressDraft[redacted]"; }
}
