package com.paymatch.ar.rule;

import com.paymatch.ar.exception.CreditLimitExceededException;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Ensures posting a new invoice does not exceed the client's configured credit limit.
 */
@Component
public class CreditLimitRule implements ValidationRule<CreditLimitRule.Context> {

    public record Context(String clientCode, BigDecimal currentExposure, BigDecimal newInvoiceAmount, BigDecimal creditLimit) {}

    @Override
    public String ruleName() {
        return "CREDIT_LIMIT_RULE";
    }

    @Override
    public void validate(Context ctx) {
        BigDecimal projected = ctx.currentExposure().add(ctx.newInvoiceAmount());
        if (projected.compareTo(ctx.creditLimit()) > 0) {
            throw new CreditLimitExceededException(
                    "Client credit limit exceeded for " + ctx.clientCode()
                    + " (projected: " + projected + ", limit: " + ctx.creditLimit() + ")");
        }
    }
}
