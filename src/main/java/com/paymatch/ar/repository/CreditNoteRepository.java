package com.paymatch.ar.repository;

import com.paymatch.ar.model.CreditNote;
import com.paymatch.ar.model.CreditNoteStatus;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link CreditNote} records.
 */
public interface CreditNoteRepository {

    CreditNote save(CreditNote creditNote);

    Optional<CreditNote> findById(Long creditNoteId);

    List<CreditNote> findAll();

    List<CreditNote> findByStatus(CreditNoteStatus status);

    void updateStatus(Long creditNoteId, CreditNoteStatus status, Long approvedBy);
}
