package com.paymatch.ar.dto;

import java.math.BigDecimal;
import java.util.List;

public record RemarkParseResult(
        String rawRemark,
        String detectedClientHint,
        List<String> invoiceNumbers,
        BigDecimal detectedTdsPercent,
        String summary,
        String provider
) {
}
