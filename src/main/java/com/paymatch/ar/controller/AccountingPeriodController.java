package com.paymatch.ar.controller;

import com.paymatch.ar.dto.CreatePeriodRequest;
import com.paymatch.ar.dto.PeriodResponse;
import com.paymatch.ar.service.AccountingPeriodService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for managing accounting periods and period locks.
 */
@RestController
@RequestMapping("/api/periods")
public class AccountingPeriodController {

    private final AccountingPeriodService periodService;

    public AccountingPeriodController(AccountingPeriodService periodService) {
        this.periodService = periodService;
    }

    @PostMapping
    public ResponseEntity<PeriodResponse> createPeriod(@RequestBody CreatePeriodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(periodService.createPeriod(request));
    }

    @GetMapping
    public ResponseEntity<List<PeriodResponse>> listPeriods() {
        return ResponseEntity.ok(periodService.listPeriods());
    }

    @PatchMapping("/{periodId}/close")
    public ResponseEntity<PeriodResponse> closePeriod(
            @PathVariable Long periodId,
            HttpServletRequest request) {
        return ResponseEntity.ok(periodService.closePeriod(periodId, CurrentUser.require(request).userId()));
    }

    @PatchMapping("/{periodId}/reopen")
    public ResponseEntity<PeriodResponse> reopenPeriod(@PathVariable Long periodId) {
        return ResponseEntity.ok(periodService.reopenPeriod(periodId));
    }
}
