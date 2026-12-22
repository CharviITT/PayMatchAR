package com.paymatch.ar.exception;

public class PeriodLockedException extends RuntimeException {
    public PeriodLockedException(String message) {
        super(message);
    }
}
