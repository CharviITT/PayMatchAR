package com.paymatch.ar.dto;

public record AiInsightResponse(
        String question,
        String answer,
        String provider
) {
}
