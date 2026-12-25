package com.paymatch.ar.service;

import com.paymatch.ar.dto.ClientLedgerResponse;
import com.paymatch.ar.dto.ClientResponse;
import com.paymatch.ar.dto.CreateClientRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.exception.DuplicateResourceException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Client master data, credit profile, and ledger totals.
 */
@Service
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;
    private final AuditService auditService;
    private final SettingsService settingsService;

    public ClientServiceImpl(ClientRepository clientRepository,
                             InvoiceRepository invoiceRepository,
                             InvoiceService invoiceService,
                             AuditService auditService,
                             SettingsService settingsService) {
        this.clientRepository = clientRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceService = invoiceService;
        this.auditService = auditService;
        this.settingsService = settingsService;
    }

    @Override
    public ClientResponse createClient(CreateClientRequest request, Long userId) {
        if (request == null || isBlank(request.clientCode()) || isBlank(request.name()) || isBlank(request.email())) {
            throw new IllegalArgumentException("Client code, name, and email are required");
        }

        String normalizedCode = request.clientCode().trim().toUpperCase();
        if (clientRepository.findByCode(normalizedCode).isPresent()) {
            throw new DuplicateResourceException("Client code already exists: " + normalizedCode);
        }

        int terms = request.paymentTermsDays() != null && request.paymentTermsDays() > 0
                ? request.paymentTermsDays()
                : settingsService.getDefaultPaymentTermsDays();
        BigDecimal creditLimit = request.creditLimit() != null && request.creditLimit().compareTo(BigDecimal.ZERO) >= 0
                ? request.creditLimit()
                : settingsService.getDefaultCreditLimit();

        Client client = new Client();
        client.setClientCode(normalizedCode);
        client.setName(request.name().trim());
        client.setEmail(request.email().trim().toLowerCase());
        client.setPhone(request.phone());
        client.setGstin(request.gstin());
        client.setPaymentTermsDays(terms);
        client.setCreditLimit(creditLimit);
        client.setOnAccountCredit(BigDecimal.ZERO);

        Client saved = clientRepository.save(client);
        auditService.log("CLIENT", saved.getClientId(), "CREATE",
                "Onboarded " + saved.getClientCode(), userId);
        return toResponse(saved);
    }

    @Override
    public ClientResponse getClientById(Long clientId) {
        return toResponse(findOrThrow(clientId));
    }

    @Override
    public ClientLedgerResponse getClientLedger(Long clientId) {
        Client client = findOrThrow(clientId);
        List<InvoiceResponse> openInvoices = invoiceRepository.findByClientId(clientId).stream()
                .filter(this::isOpenInvoice)
                .map(invoiceService::toResponse)
                .toList();
        return new ClientLedgerResponse(
                client.getClientId(),
                client.getClientCode(),
                client.getName(),
                invoiceRepository.sumBilledByClient(clientId),
                invoiceRepository.sumPaidByClient(clientId),
                invoiceRepository.sumOutstandingByClient(clientId),
                client.getOnAccountCredit(),
                openInvoices
        );
    }

    @Override
    public List<ClientResponse> listClients() {
        return clientRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    private boolean isOpenInvoice(Invoice invoice) {
        return invoice.getOutstandingAmount().compareTo(BigDecimal.ZERO) > 0
                && invoice.getStatus() != InvoiceStatus.DRAFT
                && invoice.getStatus() != InvoiceStatus.CANCELLED;
    }

    private Client findOrThrow(Long clientId) {
        return clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + clientId));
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
