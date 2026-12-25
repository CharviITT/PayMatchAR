package com.paymatch.ar.dto;

import java.util.List;
import java.util.Map;

public record MetaResponse(
        AppSettingsResponse settings,
        Map<String, List<LookupValueResponse>> lookups
) {
}
