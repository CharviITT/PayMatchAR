package com.paymatch.ar.dto;

import java.util.List;

public record CsvImportSummary(
        int totalRows,
        int autoMatched,
        int partialOrCredit,
        int routedToSuspense,
        int rejectedDuplicateOrInvalid,
        List<String> errors
) {
    public int importedCount() {
        return autoMatched + partialOrCredit + routedToSuspense;
    }

    public int rejectedCount() {
        return rejectedDuplicateOrInvalid;
    }
}
