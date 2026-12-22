package com.dellivery.persistence;

public class NdrRecordNotFoundException extends RuntimeException {

    public NdrRecordNotFoundException() {
        super("Open NDR record was not found for the requested shipment");
    }
}
