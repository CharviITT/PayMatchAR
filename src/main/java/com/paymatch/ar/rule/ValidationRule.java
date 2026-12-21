package com.paymatch.ar.rule;

/**
 * Contract for deterministic domain validation rules.
 *
 * @param <T> target context type evaluated by the rule
 */
public interface ValidationRule<T> {

    String ruleName();

    void validate(T target);
}
