package com.paymatch.ar.service.ai;

import com.paymatch.ar.dto.AiInsightResponse;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.Payment;
import java.util.List;

/**
 * Abstraction for AI-powered reconciliation parsing, match advice, insights, and dunning drafts.
 */
public interface IAIService {

    String providerName();

    RemarkParseResult parseBankRemark(String remark, List<Client> clients);

    List<MatchCandidate> suggestMatches(Payment payment, List<Invoice> openInvoices, List<Client> clients);

    AiInsightResponse answerInsight(String question, String arContextSummary);

    String draftReminder(Client client, Invoice invoice, long overdueDays);
}
