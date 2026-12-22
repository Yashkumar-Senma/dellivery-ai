package com.dellivery.persistence;

public class TenantNotFoundException extends RuntimeException {

    public TenantNotFoundException() {
        super("Tenant does not exist or is inactive");
    }
}
