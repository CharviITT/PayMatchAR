package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateCreditNoteRequest;
import com.paymatch.ar.dto.CreditNoteResponse;
import java.util.List;

/**
 * Business contract for issuing and approving Credit Notes.
 */
public interface CreditNoteService {

    CreditNoteResponse requestCreditNote(CreateCreditNoteRequest request);

    CreditNoteResponse approveCreditNote(Long creditNoteId, Long adminUserId);

    CreditNoteResponse rejectCreditNote(Long creditNoteId, Long adminUserId);

    List<CreditNoteResponse> listCreditNotes();

    List<CreditNoteResponse> listPendingApprovals();
}
