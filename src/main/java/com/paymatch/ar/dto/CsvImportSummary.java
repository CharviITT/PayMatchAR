package com.paymatch.ar.dto;

import java.util.List;

public record CsvImportSummary(
        int totalRows,
        int importedCount,
        int rejectedCount,
        List<String> errors
) {
}
