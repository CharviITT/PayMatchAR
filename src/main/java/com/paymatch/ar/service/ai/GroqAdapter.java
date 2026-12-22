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
 * Groq adapter for {@link IAIService} using JDK {@link HttpClient} (OpenAI-compatible endpoint).
 * Seamlessly delegates to {@link RuleBasedFallbackAdapter} when no API key is configured or on failure.
 */
@Component("groqAdapter")
public class GroqAdapter implements IAIService {

    private static final String GROQ_URL = "https://api.groq.com/openai/v1/chat/completions";

    private final String apiKey;
    private final String model;
    private final RuleBasedFallbackAdapter fallback;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GroqAdapter(
            @Value("${paymatch.ai.groq.api-key:}") String apiKey,
            @Value("${paymatch.ai.groq.model:llama-3.3-70b-versatile}") String model,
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
        return apiKey.isBlank() ? fallback.providerName() : "GROQ";
    }

    @Override
    public RemarkParseResult parseBankRemark(String remark, List<Client> clients) {
        RemarkParseResult base = fallback.parseBankRemark(remark, clients);
        if (apiKey.isBlank()) {
            return base;
        }
        try {
            String prompt = "Summarize this bank remittance remark in one short sentence mentioning client, invoice numbers, and TDS if present: " + remark;
            return new RemarkParseResult(
                    base.rawRemark(), base.detectedClientHint(), base.invoiceNumbers(),
                    base.detectedTdsPercent(), callGroq(prompt), "GROQ");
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
            String reason = callGroq(prompt);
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
            return new AiInsightResponse(question, callGroq(prompt), "GROQ");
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
            return callGroq(prompt);
        } catch (Exception ex) {
            return fallback.draftReminder(client, invoice, overdueDays);
        }
    }

    private String callGroq(String prompt) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "model", model,
                "messages", List.of(Map.of("role", "user", "content", prompt))
        ));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(GROQ_URL))
                .timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Groq API returned HTTP " + response.statusCode());
        }
        JsonNode root = objectMapper.readTree(response.body());
        return root.path("choices").path(0).path("message").path("content").asText().trim();
    }
}
