package com.dellivery.evaluation;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Derives evaluator tenant IDs and encrypts evaluator TMS credentials at rest. */
@Service
public class EvaluationCredentialService {

    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final String HMAC = "HmacSHA256";
    private static final byte[] TENANT_LABEL = "dellivery-eval-tenant-v1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] CREDENTIAL_LABEL = "dellivery-eval-credential-v1".getBytes(StandardCharsets.UTF_8);
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final String masterSecret;
    private final SecureRandom secureRandom = new SecureRandom();

    public EvaluationCredentialService(
            @Value("${dellivery.eval.encryption-key:}") String masterSecret) {
        this.masterSecret = masterSecret;
    }

    public String tenantIdFor(String apiKey) {
        requireApiKey(apiKey);
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(deriveKey(TENANT_LABEL), HMAC));
            String digest = HexFormat.of().formatHex(mac.doFinal(apiKey.getBytes(StandardCharsets.UTF_8)));
            return "eval-" + digest.substring(0, 48);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Evaluation credential service is unavailable");
        }
    }

    public String encrypt(String apiKey) {
        requireApiKey(apiKey);
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            secureRandom.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(deriveKey(CREDENTIAL_LABEL), "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            byte[] encrypted = cipher.doFinal(apiKey.getBytes(StandardCharsets.UTF_8));
            byte[] result = Arrays.copyOf(nonce, nonce.length + encrypted.length);
            System.arraycopy(encrypted, 0, result, nonce.length, encrypted.length);
            return java.util.Base64.getEncoder().encodeToString(result);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Evaluation credential service is unavailable");
        }
    }

    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) {
            throw new IllegalStateException("Evaluation credential is unavailable");
        }
        try {
            byte[] payload = java.util.Base64.getDecoder().decode(ciphertext);
            if (payload.length <= NONCE_BYTES) {
                throw new IllegalStateException("Evaluation credential is unavailable");
            }
            byte[] nonce = Arrays.copyOfRange(payload, 0, NONCE_BYTES);
            byte[] encrypted = Arrays.copyOfRange(payload, NONCE_BYTES, payload.length);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(deriveKey(CREDENTIAL_LABEL), "AES"),
                    new GCMParameterSpec(TAG_BITS, nonce));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Evaluation credential is unavailable");
        }
    }

    private byte[] deriveKey(byte[] label) {
        if (masterSecret == null || masterSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Evaluation encryption key must be configured with at least 32 bytes");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(masterSecret.getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            return digest.digest(label);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Evaluation credential service is unavailable");
        }
    }

    private void requireApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank() || apiKey.length() > 4096) {
            throw new IllegalArgumentException("A valid TMS API key is required");
        }
        Objects.requireNonNull(apiKey);
    }
}
