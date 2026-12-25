package com.paymatch.ar.dto;

public record LookupValueResponse(
        Long lookupId,
        String lookupType,
        String lookupCode,
        String lookupLabel,
        int sortOrder,
        boolean active
) {
}
