package com.paymatch.ar.rule;

import com.paymatch.ar.exception.DuplicateResourceException;
import org.springframework.stereotype.Component;

/**
 * Rejects duplicate payments matching an existing bank reference or recent time window.
 */
@Component
public class DuplicatePaymentRule implements ValidationRule<DuplicatePaymentRule.Context> {

    public record Context(String bankReference, Long clientId, boolean referenceExists, boolean recentDuplicateExists, int windowHours) {}

    @Override
    public String ruleName() {
        return "DUPLICATE_PAYMENT_RULE";
    }

    @Override
    public void validate(Context ctx) {
        if (ctx.referenceExists()) {
            throw new DuplicateResourceException("Duplicate bank reference: " + ctx.bankReference());
        }
        if (ctx.recentDuplicateExists()) {
            throw new DuplicateResourceException("Potential duplicate payment detected within "
                    + ctx.windowHours() + "h window for client " + ctx.clientId());
        }
    }
}
