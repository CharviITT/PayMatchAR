package com.paymatch.ar.model;

/**
 * Reconciliation state of an incoming payment.
 */
public enum MatchStatus {
    UNMATCHED,
    MATCHED,
    PARTIALLY_ALLOCATED,
    OVERPAID_TO_CREDIT,
    SUSPENSE,
    REFUNDED
}
