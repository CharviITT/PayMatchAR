package com.paymatch.ar.service;

import com.paymatch.ar.dto.ClientLedgerResponse;
import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import java.util.List;

/**
 * Business contract for client onboarding and credit profile management.
 */
public interface ClientService {

    ClientResponse createClient(CreateClientRequest request, Long userId);

    ClientResponse getClientById(Long clientId);

    ClientLedgerResponse getClientLedger(Long clientId);

    List<ClientResponse> listClients();
}
