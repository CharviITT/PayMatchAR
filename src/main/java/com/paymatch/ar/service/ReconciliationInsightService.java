package com.paymatch.ar.service;

import com.paymatch.ar.dto.AiInsightResponse;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import java.util.List;

/**
 * Business contract for AI-assisted reconciliation insights and match advice.
 */
public interface ReconciliationInsightService {

    RemarkParseResult parseRemark(String remark);

    List<MatchCandidate> adviseSuspenseMatch(Long paymentId);

    AiInsightResponse askInsight(String question);
}
