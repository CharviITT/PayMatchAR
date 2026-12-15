package com.paymatch.ar.service;

import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.repository.ClientRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link ClientService}.
 */
@Service
public class ClientServiceImpl implements ClientService {

    private static final int DEFAULT_PAYMENT_TERMS_DAYS = 30;
    private static final BigDecimal DEFAULT_CREDIT_LIMIT = new BigDecimal("100000.00");

    private final ClientRepository clientRepository;

    public ClientServiceImpl(ClientRepository clientRepository) {
        this.clientRepository = clientRepository;
    }

    @Override
    public ClientResponse createClient(CreateClientRequest request) {
        if (request == null || isBlank(request.clientCode()) || isBlank(request.name()) || isBlank(request.email())) {
            throw new IllegalArgumentException("Client code, name, and email are required");
        }

        String normalizedCode = request.clientCode().trim().toUpperCase();
        if (clientRepository.findByCode(normalizedCode).isPresent()) {
            throw new DuplicateResourceException("Client code already exists: " + normalizedCode);
        }

        int terms = request.paymentTermsDays() != null && request.paymentTermsDays() > 0
                ? request.paymentTermsDays()
                : DEFAULT_PAYMENT_TERMS_DAYS;
        BigDecimal creditLimit = request.creditLimit() != null && request.creditLimit().compareTo(BigDecimal.ZERO) >= 0
                ? request.creditLimit()
                : DEFAULT_CREDIT_LIMIT;

        Client client = new Client();
        client.setClientCode(normalizedCode);
        client.setName(request.name().trim());
        client.setEmail(request.email().trim().toLowerCase());
        client.setPhone(request.phone());
        client.setGstin(request.gstin());
        client.setPaymentTermsDays(terms);
        client.setCreditLimit(creditLimit);
        client.setOnAccountCredit(BigDecimal.ZERO);

        return toResponse(clientRepository.save(client));
    }

    @Override
    public ClientResponse getClientById(Long clientId) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + clientId));
        return toResponse(client);
    }

    @Override
    public List<ClientResponse> listClients() {
        return clientRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    private ClientResponse toResponse(Client client) {
        return new ClientResponse(
                client.getClientId(),
                client.getClientCode(),
                client.getName(),
                client.getEmail(),
                client.getPhone(),
                client.getGstin(),
                client.getPaymentTermsDays(),
                client.getCreditLimit(),
                client.getOnAccountCredit(),
                client.getCreatedAt()
        );
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
