package com.dellivery.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Persists idempotency ownership and payload fingerprints before executing external writes. */
@Service
public class PersistentIdempotencyService {

    private final TenantRepository tenantRepository;
    private final PersistentIdempotencyKeyRepository keyRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transaction;

    public PersistentIdempotencyService(TenantRepository tenantRepository,
            PersistentIdempotencyKeyRepository keyRepository, ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.tenantRepository = tenantRepository;
        this.keyRepository = keyRepository;
        this.objectMapper = objectMapper;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Returns true when the action should execute; completed matching keys become no-op replays. */
    public boolean execute(String tenantId, String idempotencyKey, String actionType,
            Object payload, Runnable action) {
        Objects.requireNonNull(action, "action");
        validateKey(tenantId, idempotencyKey, actionType);
        String payloadHash = fingerprint(actionType, payload);
        Boolean shouldExecute = transaction.execute(status -> reserve(
                tenantId, idempotencyKey, actionType, payloadHash));
        if (!Boolean.TRUE.equals(shouldExecute)) {
            return false;
        }
        try {
            action.run();
            transaction.executeWithoutResult(status -> setState(
                    tenantId, idempotencyKey, PersistentIdempotencyKeyEntity.State.SUCCEEDED));
            return true;
        } catch (RuntimeException exception) {
            transaction.executeWithoutResult(status -> setState(
                    tenantId, idempotencyKey, PersistentIdempotencyKeyEntity.State.FAILED));
            throw exception;
        }
    }

    private boolean reserve(String tenantId, String idempotencyKey, String actionType, String payloadHash) {
        tenantRepository.findActiveForUpdate(tenantId).orElseThrow(TenantNotFoundException::new);
        var existing = keyRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
        if (existing.isPresent()) {
            PersistentIdempotencyKeyEntity row = existing.get();
            if (!row.getActionType().equals(actionType) || !row.getPayloadHash().equals(payloadHash)) {
                throw new PersistentIdempotencyException("Idempotency key was already used for a different action");
            }
            if (row.getState() == PersistentIdempotencyKeyEntity.State.SUCCEEDED) {
                return false;
            }
            row.setState(PersistentIdempotencyKeyEntity.State.PENDING, Instant.now());
            keyRepository.save(row);
            return true;
        }
        keyRepository.saveAndFlush(new PersistentIdempotencyKeyEntity(
                tenantId, idempotencyKey, actionType, payloadHash, Instant.now()));
        return true;
    }

    private void setState(String tenantId, String key, PersistentIdempotencyKeyEntity.State state) {
        PersistentIdempotencyKeyEntity row = keyRepository.findByTenantIdAndIdempotencyKey(tenantId, key)
                .orElseThrow(() -> new PersistentIdempotencyException("Idempotency record is unavailable"));
        row.setState(state, Instant.now());
        keyRepository.save(row);
    }

    private String fingerprint(String actionType, Object payload) {
        try {
            byte[] actionBytes = actionType.getBytes(StandardCharsets.UTF_8);
            byte[] payloadBytes = objectMapper.writeValueAsBytes(payload);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(actionBytes);
            digest.update((byte) 0);
            return HexFormat.of().formatHex(digest.digest(payloadBytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new PersistentIdempotencyException("Unable to fingerprint idempotent request payload");
        }
    }

    private void validateKey(String tenantId, String key, String actionType) {
        if (tenantId == null || tenantId.isBlank() || key == null || key.isBlank()
                || key.length() > 200 || actionType == null || actionType.isBlank() || actionType.length() > 48) {
            throw new IllegalArgumentException("Tenant, idempotency key, and action type are required");
        }
    }
}
