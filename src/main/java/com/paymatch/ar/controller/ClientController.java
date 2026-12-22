package com.paymatch.ar.controller;

import com.paymatch.ar.dto.ClientLedgerResponse;
import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import com.paymatch.ar.service.ClientService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for client onboarding, credit profiles, and ledgers.
 */
@RestController
@RequestMapping("/api/clients")
public class ClientController {

    private final ClientService clientService;

    public ClientController(ClientService clientService) {
        this.clientService = clientService;
    }

    @PostMapping
    public ResponseEntity<ClientResponse> createClient(
            @RequestBody CreateClientRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(clientService.createClient(request, CurrentUser.require(httpRequest).userId()));
    }

    @GetMapping
    public ResponseEntity<List<ClientResponse>> listClients() {
        return ResponseEntity.ok(clientService.listClients());
    }

    @GetMapping("/{clientId}")
    public ResponseEntity<ClientResponse> getClient(@PathVariable Long clientId) {
        return ResponseEntity.ok(clientService.getClientById(clientId));
    }

    @GetMapping("/{clientId}/ledger")
    public ResponseEntity<ClientLedgerResponse> getLedger(@PathVariable Long clientId) {
        return ResponseEntity.ok(clientService.getClientLedger(clientId));
    }
}
