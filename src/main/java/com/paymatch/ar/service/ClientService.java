package com.paymatch.ar.service;

import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import java.util.List;

/**
 * Business contract for client onboarding and credit profile management.
 */
public interface ClientService {

    ClientResponse createClient(CreateClientRequest request);

    ClientResponse getClientById(Long clientId);

    List<ClientResponse> listClients();
}
