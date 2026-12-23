package com.dellivery.agent;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Supported reply languages. Keep the current preference for short/ambiguous messages. */
enum ConversationLanguage {
    ENGLISH("en"), HINDI("hi"), HINGLISH("hinglish"), TAMIL("ta");

    private final String code;
    ConversationLanguage(String code) { this.code = code; }
    String code() { return code; }

    static ConversationLanguage fromHint(String value) {
        if (value == null) return ENGLISH;
        String hint = value.strip().toLowerCase(Locale.ROOT).replace('_', '-');
        return switch (hint) {
            case "hi", "hi-in", "hin", "hindi", "हिंदी", "हिन्दी" -> HINDI;
            case "hinglish", "hi-en", "hi-latn", "hi-latn-in", "hi-roman", "hindi-english" -> HINGLISH;
            case "ta", "ta-in", "tam", "tamil", "தமிழ்" -> TAMIL;
            default -> ENGLISH;
        };
    }

    private static final Pattern TAMIL_SCRIPT = Pattern.compile("[\\p{IsTamil}]");
    private static final Pattern HINDI_SCRIPT = Pattern.compile("[\\p{IsDevanagari}]");
    private static final Pattern ROMAN_HINDI = Pattern.compile(
            "\\b(?:aap|mujhe|mera|meri|mere|chahiye|nahi|nahin|haan|namaste|karo|karna|"
            + "dijiye|bhejo|bhejna|subah|dopahar|shaam|parso|aaj|kal|sahi|theek|galat|kripya|"
            + "pata|ghar|kar\\s+do)\\b");
    private static final Pattern ROMAN_TAMIL = Pattern.compile(
            "\\b(?:enakku|ennaku|naalai|naalaiku|nalai|venum|vendam|vendaam|mugavari|"
            + "aama|aamam|illai|seri|kaalai|maalai|mathiyam|anuppunga|kudunga)\\b");
    private static final Pattern CLEAR_ENGLISH = Pattern.compile(
            "\\b(?:i want|i need|i would|i did|please deliver|please return|my address is|"
            + "can you|could you|do not send|don't send|speak english|in english|"
            + "tomorrow morning|tomorrow afternoon|tomorrow evening|return the parcel)\\b");

    static ConversationLanguage detect(String message, ConversationLanguage current) {
        if (message == null || message.isBlank()) return current;
        String text = normalize(message);
        if (text.matches("(?:please )?(?:speak|reply|talk|respond) (?:in )?english")
                || text.equals("english please")) return ENGLISH;
        if (text.matches("(?:please )?(?:speak|reply|talk|respond) (?:in )?hindi")
                || text.equals("hindi please")) return HINDI;
        if (text.matches("(?:please )?(?:speak|reply|talk|respond) (?:in )?tamil")
                || text.equals("tamil please")) return TAMIL;
        if (text.equals("hinglish") || text.equals("hinglish please")) return HINGLISH;
        if (TAMIL_SCRIPT.matcher(text).find()) return TAMIL;
        if (HINDI_SCRIPT.matcher(text).find()) return HINDI;
        if (ROMAN_TAMIL.matcher(text).find()) return TAMIL;
        if (ROMAN_HINDI.matcher(text).find()) return HINGLISH;
        if (CLEAR_ENGLISH.matcher(text).find()) return ENGLISH;
        return current;
    }

    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT).strip()
                .replaceAll("[,!.?।]+", " ").replaceAll("\\s+", " ").strip();
    }

    static boolean isOptOut(String message) {
        String text = normalize(message);
        return text.matches("(?:please )?(?:stop|unsubscribe|opt out|opt-out|quit|end conversation)"
                + "(?: messages| messaging me| contacting me| sending messages| all messages| please)?")
                || text.matches("(?:please )?(?:do not|don't) (?:send (?:me )?messages|contact me|message me)(?: anymore)?")
                || text.matches("(?:please )?(?:message|messages|msg|msgs|contact|messaging) (?:mat bhejo|mat karo|band karo|band kar do|band kijiye)")
                || text.matches("(?:(?:कृपया|अब|मुझे) )*(?:(?:मैसेज|मेसेज|संदेश|डिलीवरी मैसेज) )?(?:मत भेजो|मत भेजें|बंद करो|बंद करें|रोकें)")
                || text.matches("(?:(?:தயவுசெய்து|இனி|எனக்கு) )*(?:(?:மெசேஜ்|செய்தி|செய்திகள்) )?(?:அனுப்பாதே|அனுப்பாதீர்கள்|நிறுத்து|நிறுத்துங்கள்)")
                || text.matches("(?:message|msg|messages) (?:anuppadhe|anuppathinga|anuppa vendam|vendam)");
    }

    String slot(String slot) {
        if (slot == null) return "";
        return switch (slot) {
            case "morning" -> switch (this) {
                case HINDI -> "सुबह"; case HINGLISH -> "subah"; case TAMIL -> "காலை"; default -> slot;
            };
            case "afternoon" -> switch (this) {
                case HINDI -> "दोपहर"; case HINGLISH -> "dopahar"; case TAMIL -> "மதியம்"; default -> slot;
            };
            case "evening" -> switch (this) {
                case HINDI -> "शाम"; case HINGLISH -> "shaam"; case TAMIL -> "மாலை"; default -> slot;
            };
            default -> slot;
        };
    }
}
