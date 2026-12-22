package com.dellivery.tms;

final class TmsHttpStatusException extends RuntimeException {

    private final int statusCode;
    private final String retryAfter;

    TmsHttpStatusException(int statusCode, String retryAfter) {
        super("TMS returned HTTP " + statusCode);
        this.statusCode = statusCode;
        this.retryAfter = retryAfter;
    }

    int statusCode() {
        return statusCode;
    }

    String retryAfter() {
        return retryAfter;
    }
}
