package com.paymatch.ar.controller;

import com.paymatch.ar.dto.AiInsightResponse;
import com.paymatch.ar.dto.AiQueryRequest;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import com.paymatch.ar.service.ReconciliationInsightService;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for the AI Reconciliation Assistant.
 */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final ReconciliationInsightService insightService;

    public AiController(ReconciliationInsightService insightService) {
        this.insightService = insightService;
    }

    @PostMapping("/parse-remark")
    public ResponseEntity<RemarkParseResult> parseRemark(@RequestBody Map<String, String> payload) {
        String remark = payload.getOrDefault("remark", "");
        return ResponseEntity.ok(insightService.parseRemark(remark));
    }

    @GetMapping("/suspense/{paymentId}/candidates")
    public ResponseEntity<List<MatchCandidate>> adviseMatches(@PathVariable Long paymentId) {
        return ResponseEntity.ok(insightService.adviseSuspenseMatch(paymentId));
    }

    @PostMapping("/insights")
    public ResponseEntity<AiInsightResponse> askInsight(@RequestBody AiQueryRequest request) {
        return ResponseEntity.ok(insightService.askInsight(request.question()));
    }
}
