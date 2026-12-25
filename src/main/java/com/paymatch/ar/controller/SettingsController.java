package com.paymatch.ar.controller;

import com.paymatch.ar.dto.AppSettingsResponse;
import com.paymatch.ar.dto.CreateLookupRequest;
import com.paymatch.ar.dto.LookupValueResponse;
import com.paymatch.ar.dto.MetaResponse;
import com.paymatch.ar.service.SettingsService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping("/api/meta")
    public ResponseEntity<MetaResponse> getMeta() {
        return ResponseEntity.ok(settingsService.getMeta());
    }

    @GetMapping("/api/settings")
    public ResponseEntity<AppSettingsResponse> getSettings() {
        return ResponseEntity.ok(settingsService.getSettings());
    }

    @PutMapping("/api/settings")
    public ResponseEntity<AppSettingsResponse> updateSettings(
            @RequestBody AppSettingsResponse request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(settingsService.updateSettings(
                request, CurrentUser.require(httpRequest).userId()));
    }

    @GetMapping("/api/lookups")
    public ResponseEntity<List<LookupValueResponse>> listLookups(
            @RequestParam(required = false) String type) {
        return ResponseEntity.ok(settingsService.listLookups(type));
    }

    @PostMapping("/api/lookups")
    public ResponseEntity<LookupValueResponse> createLookup(@RequestBody CreateLookupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.createLookup(request));
    }

    @PatchMapping("/api/lookups/{lookupId}/status")
    public ResponseEntity<LookupValueResponse> updateLookupStatus(
            @PathVariable Long lookupId,
            @RequestParam boolean active) {
        return ResponseEntity.ok(settingsService.setLookupActive(lookupId, active));
    }
}
