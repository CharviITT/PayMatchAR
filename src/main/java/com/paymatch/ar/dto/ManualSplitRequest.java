package com.paymatch.ar.dto;

import java.util.List;

public record ManualSplitRequest(
        Long userId,
        List<SplitAllocationItem> allocations
) {
}
