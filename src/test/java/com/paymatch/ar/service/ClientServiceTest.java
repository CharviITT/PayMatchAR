package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientServiceTest {

    private ClientRepository clientRepository;
    private ClientService clientService;

    @BeforeEach
    void setUp() {
        clientRepository = mock(ClientRepository.class);
        clientService = new ClientServiceImpl(
                clientRepository, mock(InvoiceRepository.class), mock(InvoiceService.class),
                mock(AuditService.class), TestSettings.defaults());
    }

    @Test
    void createClientAppliesDefaultsAndNormalizesCode() {
        CreateClientRequest request = new CreateClientRequest(
                "acme-01", "Acme Tech", "accounts@acme.in", null, null, null, null);
        when(clientRepository.findByCode("ACME-01")).thenReturn(Optional.empty());
        when(clientRepository.save(any(Client.class))).thenAnswer(inv -> {
            Client c = inv.getArgument(0);
            c.setClientId(101L);
            return c;
        });

        ClientResponse response = clientService.createClient(request, 2L);

        assertEquals(101L, response.clientId());
        assertEquals("ACME-01", response.clientCode());
        assertEquals(30, response.paymentTermsDays());
        assertEquals(new BigDecimal("100000.00"), response.creditLimit());
    }

    @Test
    void createClientThrowsWhenCodeAlreadyExists() {
        CreateClientRequest request = new CreateClientRequest(
                "ACME-01", "Acme Tech", "accounts@acme.in", null, null, 30, BigDecimal.TEN);
        when(clientRepository.findByCode("ACME-01")).thenReturn(Optional.of(new Client()));

        assertThrows(DuplicateResourceException.class, () -> clientService.createClient(request, 2L));
    }
}
