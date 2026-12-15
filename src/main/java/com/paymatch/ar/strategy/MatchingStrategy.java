package com.paymatch.ar.strategy;

/**
 * Strategy contract for matching an incoming payment against open invoices.
 */
public interface MatchingStrategy {

    int priority();

    String name();

    boolean apply(MatchingContext context);
}
