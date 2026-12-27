package com.paymatch.ar.service.ai;

import com.paymatch.ar.dto.AiInsightResponse;
import com.paymatch.ar.dto.MatchCandidate;
import com.paymatch.ar.dto.RemarkParseResult;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.Payment;
import com.paymatch.ar.service.SettingsService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Offline rule-based implementation of {@link IAIService} guaranteeing reliable demos without external API keys.
 */
@Component("ruleBasedFallbackAdapter")
public class RuleBasedFallbackAdapter implements IAIService {

    private static final Pattern FULL_INV_PATTERN = Pattern.compile("[A-Z]{2,10}-\\d{4}-[A-Z0-9]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern TDS_PATTERN = Pattern.compile(
            "(\\d{1,2}(?:\\.\\d{1,2})?)\\s*%\\s*tds|tds\\s*(\\d{1,2}(?:\\.\\d{1,2})?)\\s*%|tds\\s*(\\d{1,2}(?:\\.\\d{1,2})?)(?!\\d)",
            Pattern.CASE_INSENSITIVE);

    private final SettingsService settingsService;

    public RuleBasedFallbackAdapter(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @Override
    public String providerName() {
        return "RULE_BASED_FALLBACK";
    }

    @Override
    public RemarkParseResult parseBankRemark(String remark, List<Client> clients) {
        String safeRemark = remark == null ? "" : remark.trim();
        List<String> invoices = extractInvoiceRefs(safeRemark);
        BigDecimal tdsPercent = extractTdsPercent(safeRemark);
        String clientHint = detectClientName(safeRemark, clients);

        String summary = String.format("Client: %s | Invoices: %s | TDS: %s%%",
                clientHint != null ? clientHint : "Unknown",
                invoices.isEmpty() ? "None detected" : String.join(", ", invoices),
                tdsPercent.toPlainString());

        return new RemarkParseResult(safeRemark, clientHint, invoices, tdsPercent, summary, providerName());
    }

    @Override
    public List<MatchCandidate> suggestMatches(Payment payment, List<Invoice> openInvoices, List<Client> clients) {
        String remark = payment.getBankRemark() == null ? "" : payment.getBankRemark().toLowerCase();
        Map<Long, String> clientNames = clients.stream()
                .collect(Collectors.toMap(Client::getClientId, Client::getName, (a, b) -> a));

        BigDecimal target = payment.getUnallocatedAmount();
        List<MatchCandidate> candidates = new ArrayList<>();

        for (Invoice inv : openInvoices) {
            if (inv.getHoldStatus() == HoldStatus.ON_HOLD) {
                continue;
            }
            int score = 15;
            List<String> reasons = new ArrayList<>();
            BigDecimal outstanding = inv.getOutstandingAmount();

            if (remark.contains(inv.getInvoiceNumber().toLowerCase())) {
                score += 60;
                reasons.add("Remark directly mentions " + inv.getInvoiceNumber());
            }
            if (payment.getClientId() != null && payment.getClientId().equals(inv.getClientId())) {
                score += 20;
                reasons.add("Matches payment client ID");
            } else {
                String clientName = clientNames.getOrDefault(inv.getClientId(), "").toLowerCase();
                String firstToken = clientName.split("\\s+")[0];
                if (!firstToken.isBlank() && remark.contains(firstToken)) {
                    score += 25;
                    reasons.add("Narration mentions client '" + clientName + "'");
                }
            }
            if (outstanding.compareTo(target) == 0) {
                score += 35;
                reasons.add("Exact amount match");
            } else if (outstanding.compareTo(BigDecimal.ZERO) > 0
                    && target.multiply(BigDecimal.valueOf(2)).compareTo(outstanding) == 0) {
                score += 25;
                reasons.add("Exact 50% installment match");
            } else if (target.compareTo(outstanding) < 0) {
                score += 10;
                reasons.add("Valid partial payment amount");
            }

            if (score > 20) {
                int confidence = Math.min(score, 98);
                String reasonText = reasons.isEmpty()
                        ? "Open invoice candidate for manual review"
                        : String.join("; ", reasons);
                candidates.add(new MatchCandidate(
                        inv.getInvoiceId(), inv.getInvoiceNumber(), inv.getClientId(),
                        outstanding, confidence, reasonText));
            }
        }

        return candidates.stream()
                .sorted(Comparator.comparingInt(MatchCandidate::confidencePercent).reversed())
                .limit(3)
                .toList();
    }

    @Override
    public AiInsightResponse answerInsight(String question, String arContextSummary) {
        String safeQuestion = question == null ? "" : question.trim();
        String answer = "Based on current PayMatch AR data: " + arContextSummary
                + " (Generated offline by rule-based advisor for: \"" + safeQuestion + "\")";
        return new AiInsightResponse(safeQuestion, answer, providerName());
    }

    @Override
    public String draftReminder(Client client, Invoice invoice, long overdueDays) {
        String tone = overdueDays > 30
                ? "URGENT ESCALATION"
                : overdueDays > 0 ? "Friendly Overdue Reminder" : "Upcoming Due Notice";
        String duePhrase = overdueDays > 0
                ? overdueDays + " day(s) overdue (due " + invoice.getDueDate() + ")"
                : "due on " + invoice.getDueDate();

        return String.format(
                "Hello %s,%n%n[%s] This is a reminder that invoice %s for %s%s is %s. "
                + "Please arrange payment at your earliest convenience and include the invoice number in the bank remark.%n%nThank you,%nPayMatch AR Finance Team",
                client.getName(), tone, invoice.getInvoiceNumber(),
                settingsService.getSettings().currencySymbol(),
                invoice.getOutstandingAmount().toPlainString(), duePhrase);
    }

    private List<String> extractInvoiceRefs(String remark) {
        List<String> refs = new ArrayList<>();
        Matcher fullMatcher = FULL_INV_PATTERN.matcher(remark);
        while (fullMatcher.find()) {
            String value = fullMatcher.group().toUpperCase();
            if (!refs.contains(value)) {
                refs.add(value);
            }
        }
        String prefix = settingsService.getInvoiceNumberPrefix();
        Pattern shortPattern = Pattern.compile(
                "\\b" + Pattern.quote(prefix) + "[-_\\s]?(\\d{3,6})(?![-_]\\d)\\b", Pattern.CASE_INSENSITIVE);
        Matcher shortMatcher = shortPattern.matcher(remark);
        while (shortMatcher.find()) {
            String value = prefix.toUpperCase() + "-" + shortMatcher.group(1);
            boolean alreadyCovered = refs.stream().anyMatch(existing -> existing.contains(value) || value.contains(existing));
            if (!alreadyCovered) {
                refs.add(value);
            }
        }
        return refs;
    }

    private BigDecimal extractTdsPercent(String remark) {
        Matcher matcher = TDS_PATTERN.matcher(remark);
        if (matcher.find()) {
            String num = matcher.group(1) != null ? matcher.group(1)
                    : matcher.group(2) != null ? matcher.group(2)
                    : matcher.group(3);
            if (num != null) {
                return new BigDecimal(num);
            }
        }
        return BigDecimal.ZERO;
    }

    private String detectClientName(String remark, List<Client> clients) {
        String lower = remark.toLowerCase();
        for (Client client : clients) {
            if (client.getName() == null) {
                continue;
            }
            String fullLower = client.getName().toLowerCase();
            String firstWord = fullLower.split("\\s+")[0];
            if (lower.contains(fullLower) || (firstWord.length() >= 3 && lower.contains(firstWord))) {
                return client.getName();
            }
        }
        return null;
    }
}
