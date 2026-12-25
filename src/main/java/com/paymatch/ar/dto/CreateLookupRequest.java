package com.paymatch.ar.dto;

public record CreateLookupRequest(
        String lookupType,
        String lookupCode,
        String lookupLabel,
        Integer sortOrder
) {
}
