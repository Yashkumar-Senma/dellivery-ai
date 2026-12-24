package com.dellivery.customer;

import org.junit.jupiter.api.Test;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class CustomerChatTokenTest {

    @Test
    void generatesUrlSafeToken() {
        String token = CustomerChatToken.generate();

        assertEquals(43, token.length());
        assertTrue(token.matches("[A-Za-z0-9_-]{43}"));
    }

    @Test
    void generatesUniqueTokens() {
        var tokens = new HashSet<String>();

        for (int i = 0; i < 1000; i++) {
            assertTrue(tokens.add(
                    CustomerChatToken.generate()));
        }
    }

    @Test
    void hashIsDeterministic() {
        String token = CustomerChatToken.generate();

        assertEquals(
                CustomerChatToken.hash(token),
                CustomerChatToken.hash(token));
    }

    @Test
    void hashDoesNotExposeOriginalToken() {
        String token = CustomerChatToken.generate();
        String hash = CustomerChatToken.hash(token);

        assertNotEquals(token, hash);
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[a-f0-9]{64}"));
    }

    @Test
    void differentTokensHaveDifferentHashes() {
        assertNotEquals(
                CustomerChatToken.hash(
                        CustomerChatToken.generate()),
                CustomerChatToken.hash(
                        CustomerChatToken.generate()));
    }

    @Test
    void rejectsInvalidTokens() {
        assertThrows(
                IllegalArgumentException.class,
                () -> CustomerChatToken.hash(null));

        assertThrows(
                IllegalArgumentException.class,
                () -> CustomerChatToken.hash(""));

        assertThrows(
                IllegalArgumentException.class,
                () -> CustomerChatToken.hash("invalid"));

        assertThrows(
                IllegalArgumentException.class,
                () -> CustomerChatToken.hash("!".repeat(43)));
    }
}