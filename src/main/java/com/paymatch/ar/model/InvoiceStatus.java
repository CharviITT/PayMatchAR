package com.paymatch.ar.model;

/**
 * Lifecycle state machine for an invoice.
 */
public enum InvoiceStatus {
    DRAFT,
    POSTED,
    PARTIAL,
    PAID,
    OVERDUE,
    CANCELLED
}
