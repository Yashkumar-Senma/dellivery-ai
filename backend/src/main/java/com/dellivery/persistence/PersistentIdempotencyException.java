package com.dellivery.persistence;

public class PersistentIdempotencyException extends RuntimeException {

    public PersistentIdempotencyException(String message) {
        super(message);
    }
}
