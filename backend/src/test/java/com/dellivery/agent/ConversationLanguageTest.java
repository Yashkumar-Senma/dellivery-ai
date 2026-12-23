package com.dellivery.agent;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ConversationLanguageTest {
    @Test
    void preferenceAliasesAndAmbiguousShortReplies() {
        assertThat(ConversationLanguage.fromHint("HI-IN")).isEqualTo(ConversationLanguage.HINDI);
        assertThat(ConversationLanguage.fromHint("hi-Latn")).isEqualTo(ConversationLanguage.HINGLISH);
        assertThat(ConversationLanguage.fromHint("ta")).isEqualTo(ConversationLanguage.TAMIL);
        assertThat(ConversationLanguage.fromHint(null)).isEqualTo(ConversationLanguage.ENGLISH);
        assertThat(ConversationLanguage.detect("yes", ConversationLanguage.TAMIL)).isEqualTo(ConversationLanguage.TAMIL);
        assertThat(ConversationLanguage.detect("411001", ConversationLanguage.HINDI)).isEqualTo(ConversationLanguage.HINDI);
        assertThat(ConversationLanguage.detect("kal shaam please", ConversationLanguage.ENGLISH)).isEqualTo(ConversationLanguage.HINGLISH);
        assertThat(ConversationLanguage.detect("நாளை மாலை", ConversationLanguage.ENGLISH)).isEqualTo(ConversationLanguage.TAMIL);
        assertThat(ConversationLanguage.detect("please reply in english", ConversationLanguage.HINDI)).isEqualTo(ConversationLanguage.ENGLISH);
    }

    @Test
    void optOutCommandsAreNotMatchedInsideAddresses() {
        assertThat(ConversationLanguage.isOptOut("STOP")).isTrue();
        assertThat(ConversationLanguage.isOptOut("Please stop messaging me")).isTrue();
        assertThat(ConversationLanguage.isOptOut("message mat bhejo")).isTrue();
        assertThat(ConversationLanguage.isOptOut("कृपया संदेश मत भेजें")).isTrue();
        assertThat(ConversationLanguage.isOptOut("இனி மெசேஜ் அனுப்பாதீர்கள்")).isTrue();
        assertThat(ConversationLanguage.isOptOut("near Central Bus Stop")).isFalse();
        assertThat(ConversationLanguage.isOptOut("Address: 12 Stop Road")).isFalse();
    }

    @Test
    void templatesPreserveCustomerValuesAndEveryLanguageHasText() {
        for (ConversationLanguage language : ConversationLanguage.values()) {
            assertThat(LocalizedReply.CONFIRM_REATTEMPT.render(language, "2026-12-23", language.slot("evening")))
                    .contains("2026-12-23");
            assertThat(LocalizedReply.CONFIRM_ADDRESS.render(language, "12 Sample Road, Pune 411001"))
                    .contains("12 Sample Road, Pune 411001");
            assertThat(LocalizedReply.OPEN_DEFAULT.render(language)).isNotBlank();
        }
    }

    @Test
    void localAddressLabelsRetainOriginalValues() {
        AddressDraft hindi = AddressDraft.parse("पता: 12 Sample Road; शहर: Pune; पिनकोड: 411001; लैंडमार्क: Park", AddressDraft.empty());
        assertThat(hindi.complete()).isTrue();
        assertThat(hindi.line1()).isEqualTo("12 Sample Road");
        assertThat(hindi.landmark()).isEqualTo("Park");
        AddressDraft tamil = AddressDraft.parse("முகவரி: 12 Sample Road; நகரம்: Pune; பின்கோடு: 411001; அடையாளம்: Park", AddressDraft.empty());
        assertThat(tamil.complete()).isTrue();
        assertThat(tamil.pincode()).isEqualTo("411001");
    }
}
