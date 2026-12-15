package com.paymatch.ar.repository;

import com.paymatch.ar.model.MatchStatus;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.model.PaymentMode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Payment} records.
 */
public interface PaymentRepository {

    Payment save(Payment payment);

    Optional<Payment> findById(Long paymentId);

    Optional<Payment> findByBankReference(String bankReference);

    boolean existsRecentDuplicate(Long clientId, BigDecimal amount, PaymentMode mode, int windowHours);

    List<Payment> findAll();

    List<Payment> findByMatchStatus(MatchStatus status);

    void updateAllocation(Long paymentId, BigDecimal allocatedAmount, BigDecimal unallocatedAmount, MatchStatus status);
}
