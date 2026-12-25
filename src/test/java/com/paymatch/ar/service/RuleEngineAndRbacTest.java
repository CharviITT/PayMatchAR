package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paymatch.ar.config.RoleAuthorizationInterceptor;
import com.paymatch.ar.exception.CreditLimitExceededException;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.PeriodLockedException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.PeriodStatus;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.rule.CreditLimitRule;
import com.paymatch.ar.rule.DuplicatePaymentRule;
import com.paymatch.ar.rule.HoldExclusionRule;
import com.paymatch.ar.rule.PeriodLockRule;
import com.paymatch.ar.rule.ToleranceRule;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RuleEngineAndRbacTest {

    @Test
    void periodLockRuleBlocksClosedPeriod() {
        PeriodLockRule rule = new PeriodLockRule();
        AccountingPeriod closed = new AccountingPeriod(1L, "2026-11", null, null, PeriodStatus.CLOSED, 1L, null);
        assertThrows(PeriodLockedException.class, () -> rule.validate(closed));
    }

    @Test
    void creditLimitRuleBlocksExcessExposure() {
        CreditLimitRule rule = new CreditLimitRule();
        var ctx = new CreditLimitRule.Context("ACME", new BigDecimal("9000.00"), new BigDecimal("2000.00"), new BigDecimal("10000.00"));
        assertThrows(CreditLimitExceededException.class, () -> rule.validate(ctx));
    }

    @Test
    void duplicatePaymentRuleBlocksExistingReference() {
        DuplicatePaymentRule rule = new DuplicatePaymentRule();
        var ctx = new DuplicatePaymentRule.Context("NEFT-1", 101L, true, false, 24);
        assertThrows(DuplicateResourceException.class, () -> rule.validate(ctx));
    }

    @Test
    void toleranceAndHoldRulesBehaveCorrectly() {
        ToleranceRule tolerance = new ToleranceRule(TestSettings.defaults());
        assertTrue(tolerance.isWithinTolerance(new BigDecimal("5000.00"), new BigDecimal("4994.00")));
        assertFalse(tolerance.isWithinTolerance(new BigDecimal("5000.00"), new BigDecimal("4950.00")));

        HoldExclusionRule holdRule = new HoldExclusionRule();
        Invoice held = new Invoice();
        held.setHoldStatus(HoldStatus.ON_HOLD);
        assertFalse(holdRule.isEligibleForAutoMatch(held));
    }

    @Test
    void rbacInterceptorBlocksUnauthenticatedAndAuditorWrites() throws Exception {
        SessionRegistry registry = new SessionRegistry();
        String auditorToken = registry.createSession(3L, "Vikram", "auditor@paymatch.local", Role.AUDITOR);
        String adminToken = registry.createSession(1L, "Aarav", "admin@paymatch.local", Role.FINANCE_ADMIN);
        RoleAuthorizationInterceptor interceptor = new RoleAuthorizationInterceptor(registry);

        MockHttpServletRequest noAuthReq = new MockHttpServletRequest("GET", "/api/invoices");
        MockHttpServletResponse noAuthRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(noAuthReq, noAuthRes, new Object()));
        assertEquals(401, noAuthRes.getStatus());

        MockHttpServletRequest auditorPost = new MockHttpServletRequest("POST", "/api/invoices");
        auditorPost.addHeader(RoleAuthorizationInterceptor.AUTH_HEADER, auditorToken);
        MockHttpServletResponse auditorRes = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(auditorPost, auditorRes, new Object()));
        assertEquals(403, auditorRes.getStatus());

        MockHttpServletRequest adminClose = new MockHttpServletRequest("PATCH", "/api/periods/1/close");
        adminClose.addHeader(RoleAuthorizationInterceptor.AUTH_HEADER, adminToken);
        MockHttpServletResponse adminRes = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(adminClose, adminRes, new Object()));
    }
}
