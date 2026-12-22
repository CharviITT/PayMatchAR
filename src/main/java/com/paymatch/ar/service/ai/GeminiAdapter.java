package com.paymatch.ar.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paymatch.ar.dto.AiInsightResponse;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.Payment;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Google Gemini adapter for {@link IAIService} using JDK {@link HttpClient}.
 * Seamlessly delegates to {@link RuleBasedFallbackAdapter} when no API key is configured or on failure.
 */
@Component("geminiAdapter")
public class GeminiAdapter implements IAIService {

    private static final String GEMINI_URL_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";

    private final String apiKey;
    private final String model;
    private final RuleBasedFallbackAdapter fallback;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GeminiAdapter(
            @Value("${paymatch.ai.gemini.api-key:}") String apiKey,
            @Value("${paymatch.ai.gemini.model:gemini-2.0-flash}") String model,
            RuleBasedFallbackAdapter fallback,
            ObjectMapper objectMapper) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.fallback = fallback;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public String providerName() {
        return apiKey.isBlank() ? fallback.providerName() : "GEMINI";
    }

    @Override
    public RemarkParseResult parseBankRemark(String remark, List<Client> clients) {
        RemarkParseResult base = fallback.parseBankRemark(remark, clients);
        if (apiKey.isBlank()) {
            return base;
        }
        try {
            String prompt = "Summarize this bank remittance remark in one short sentence mentioning client, invoice numbers, and TDS if present: " + remark;
            String aiText = callGemini(prompt);
            return new RemarkParseResult(
                    base.rawRemark(), base.detectedClientHint(), base.invoiceNumbers(),
                    base.detectedTdsPercent(), aiText, "GEMINI");
        } catch (Exception ex) {
            return base;
        }
    }

    @Override
    public List<MatchCandidate> suggestMatches(Payment payment, List<Invoice> openInvoices, List<Client> clients) {
        List<MatchCandidate> ranked = new java.util.ArrayList<>(fallback.suggestMatches(payment, openInvoices, clients));
        if (apiKey.isBlank() || ranked.isEmpty()) {
            return ranked;
        }
        try {
            String prompt = "You are an AR match advisor. Payment remark: " + payment.getBankRemark()
                    + ". Amount: " + payment.getUnallocatedAmount()
                    + ". Top candidate: " + ranked.get(0).invoiceNumber()
                    + ". Reply with one short sentence explaining why this invoice is or is not a good match.";
            String reason = callGemini(prompt);
            MatchCandidate first = ranked.get(0);
            ranked.set(0, new MatchCandidate(
                    first.invoiceId(), first.invoiceNumber(), first.clientId(),
                    first.outstandingAmount(), first.confidencePercent(), reason));
            return ranked;
        } catch (Exception ex) {
            return ranked;
        }
    }

    @Override
    public AiInsightResponse answerInsight(String question, String arContextSummary) {
        if (apiKey.isBlank()) {
            return fallback.answerInsight(question, arContextSummary);
        }
        try {
            String prompt = "You are a concise finance AR assistant. Context: " + arContextSummary
                    + ". Answer this question in 2-3 sentences: " + question;
            return new AiInsightResponse(question, callGemini(prompt), "GEMINI");
        } catch (Exception ex) {
            return fallback.answerInsight(question, arContextSummary);
        }
    }

    @Override
    public String draftReminder(Client client, Invoice invoice, long overdueDays) {
        if (apiKey.isBlank()) {
            return fallback.draftReminder(client, invoice, overdueDays);
        }
        try {
            String prompt = String.format(
                    "Draft a polite 4-line payment reminder email for client %s, invoice %s, amount INR %s, overdue %d days.",
                    client.getName(), invoice.getInvoiceNumber(), invoice.getOutstandingAmount().toPlainString(), overdueDays);
            return callGemini(prompt);
        } catch (Exception ex) {
            return fallback.draftReminder(client, invoice, overdueDays);
        }
    }

    private String callGemini(String prompt) throws Exception {
        String url = String.format(GEMINI_URL_TEMPLATE, model, apiKey);
        String body = objectMapper.writeValueAsString(Map.of(
                "contents", List.of(Map.of(
                        "parts", List.of(Map.of("text", prompt))
                ))
        ));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Gemini API returned HTTP " + response.statusCode());
        }
        JsonNode root = objectMapper.readTree(response.body());
        return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText().trim();
    }
}
