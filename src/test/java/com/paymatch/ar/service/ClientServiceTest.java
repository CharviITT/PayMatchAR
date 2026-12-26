package com.paymatch.ar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paymatch.ar.dto.ClientLedgerResponse;
import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientServiceTest {

    private ClientRepository clientRepository;
    private InvoiceRepository invoiceRepository;
    private InvoiceService invoiceService;
    private ClientService clientService;

    @BeforeEach
    void setUp() {
        clientRepository = mock(ClientRepository.class);
        invoiceRepository = mock(InvoiceRepository.class);
        invoiceService = mock(InvoiceService.class);
        clientService = new ClientServiceImpl(
                clientRepository, invoiceRepository, invoiceService,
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

    @Test
    void ledgerReturnsLiveTotalsAndOpenInvoices() {
        Client client = new Client(101L, "ACME-01", "Acme Tech", "a@acme.in", null, null,
                30, new BigDecimal("100000.00"), new BigDecimal("250.00"), null);
        Invoice open = new Invoice();
        open.setInvoiceId(1L);
        open.setInvoiceNumber("INV-2026-0101");
        open.setClientId(101L);
        open.setOutstandingAmount(new BigDecimal("11800.00"));
        open.setStatus(InvoiceStatus.POSTED);
        open.setHoldStatus(HoldStatus.NONE);
        Invoice paid = new Invoice();
        paid.setInvoiceId(2L);
        paid.setOutstandingAmount(BigDecimal.ZERO);
        paid.setStatus(InvoiceStatus.PAID);

        when(clientRepository.findById(101L)).thenReturn(Optional.of(client));
        when(invoiceRepository.findByClientId(101L)).thenReturn(List.of(open, paid));
        when(invoiceRepository.sumBilledByClient(101L)).thenReturn(new BigDecimal("11800.00"));
        when(invoiceRepository.sumPaidByClient(101L)).thenReturn(BigDecimal.ZERO);
        when(invoiceRepository.sumOutstandingByClient(101L)).thenReturn(new BigDecimal("11800.00"));
        when(invoiceService.toResponse(open)).thenReturn(new InvoiceResponse(
                1L, "INV-2026-0101", 101L, 2L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                "PO-1", new BigDecimal("10000.00"), new BigDecimal("1800.00"), BigDecimal.ZERO,
                new BigDecimal("11800.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("11800.00"),
                InvoiceStatus.POSTED, HoldStatus.NONE, null, List.of()));

        ClientLedgerResponse ledger = clientService.getClientLedger(101L);

        assertEquals(new BigDecimal("11800.00"), ledger.billedTotal());
        assertEquals(new BigDecimal("250.00"), ledger.onAccountCredit());
        assertEquals(1, ledger.openInvoices().size());
        assertEquals("INV-2026-0101", ledger.openInvoices().get(0).invoiceNumber());
    }
}
