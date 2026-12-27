package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.InvoiceLineRequest;
import com.paymatch.ar.dto.InvoiceLineResponse;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.dto.UpdateInvoiceRequest;
import com.paymatch.ar.exception.BusinessRuleException;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceLine;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import com.paymatch.ar.rule.RuleEngine;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Invoice lifecycle, tax calculation, credit-limit checks, and dispute holds.
 */
@Service
public class InvoiceServiceImpl implements InvoiceService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final AccountingPeriodService periodService;
    private final RuleEngine ruleEngine;
    private final AuditService auditService;
    private final SettingsService settingsService;

    public InvoiceServiceImpl(InvoiceRepository invoiceRepository,
                              ClientRepository clientRepository,
                              AccountingPeriodService periodService,
                              RuleEngine ruleEngine,
                              AuditService auditService,
                              SettingsService settingsService) {
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.periodService = periodService;
        this.ruleEngine = ruleEngine;
        this.auditService = auditService;
        this.settingsService = settingsService;
    }

    @Override
    @Transactional
    public InvoiceResponse createInvoice(CreateInvoiceRequest request) {
        validateCreateRequest(request);

        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + request.clientId()));

        LocalDate invoiceDate = request.invoiceDate() != null ? request.invoiceDate() : LocalDate.now();
        AccountingPeriod openPeriod = periodService.requireOpenPeriodForDate(invoiceDate);

        Invoice invoice = buildInvoice(request, client, openPeriod, invoiceDate);
        Long actorId = request.createdBy();
        if (request.postImmediately()) {
            assertCreditLimit(client, invoice.getTotalAmount());
            invoice.setStatus(InvoiceStatus.POSTED);
        }

        Invoice saved = invoiceRepository.save(invoice);
        auditService.log("INVOICE", saved.getInvoiceId(),
                saved.getStatus() == InvoiceStatus.POSTED ? "POST" : "CREATE_DRAFT",
                saved.getInvoiceNumber() + " total " + saved.getTotalAmount(), actorId);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public InvoiceResponse updateDraft(Long invoiceId, UpdateInvoiceRequest request, Long userId) {
        Invoice invoice = findOrThrow(invoiceId);
        if (!invoice.isDraft()) {
            throw new BusinessRuleException("Only DRAFT invoices can be edited");
        }
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("At least one invoice line is required");
        }

        Client client = clientRepository.findById(invoice.getClientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + invoice.getClientId()));
        LocalDate invoiceDate = request.invoiceDate() != null ? request.invoiceDate() : invoice.getInvoiceDate();
        AccountingPeriod openPeriod = periodService.requireOpenPeriodForDate(invoiceDate);

        applyLines(invoice, request.lines());
        invoice.setInvoiceDate(invoiceDate);
        invoice.setDueDate(invoiceDate.plusDays(client.getPaymentTermsDays()));
        invoice.setClientPoRef(request.clientPoRef());
        invoice.setTdsExpected(request.tdsExpected() != null ? request.tdsExpected() : BigDecimal.ZERO);
        invoice.setPeriodId(openPeriod.getPeriodId());
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setCreditedAmount(BigDecimal.ZERO);
        invoice.setOutstandingAmount(invoice.getTotalAmount());

        invoiceRepository.updateDraft(invoice);
        auditService.log("INVOICE", invoiceId, "UPDATE_DRAFT",
                "Updated draft " + invoice.getInvoiceNumber(), userId);
        return toResponse(invoice);
    }

    @Override
    @Transactional
    public InvoiceResponse postInvoice(Long invoiceId, Long userId) {
        Invoice invoice = findOrThrow(invoiceId);
        if (!invoice.canBePosted()) {
            throw new BusinessRuleException("Only DRAFT invoices can be posted");
        }
        periodService.requireOpenPeriodForDate(invoice.getInvoiceDate());

        Client client = clientRepository.findById(invoice.getClientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + invoice.getClientId()));
        assertCreditLimit(client, invoice.getTotalAmount());

        invoiceRepository.updateStatus(invoiceId, InvoiceStatus.POSTED);
        invoice.setStatus(InvoiceStatus.POSTED);
        auditService.log("INVOICE", invoiceId, "POST", "Posted " + invoice.getInvoiceNumber(), userId);
        return toResponse(invoice);
    }

    @Override
    public InvoiceResponse placeOnHold(Long invoiceId, String reason, Long userId) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Hold reason is required");
        }
        Invoice invoice = findOrThrow(invoiceId);
        if (invoice.getStatus() == InvoiceStatus.DRAFT || invoice.getStatus() == InvoiceStatus.PAID
                || invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new BusinessRuleException("Cannot place DRAFT, PAID, or CANCELLED invoice on hold");
        }
        invoiceRepository.updateHoldStatus(invoiceId, HoldStatus.ON_HOLD, reason.trim());
        invoice.setHoldStatus(HoldStatus.ON_HOLD);
        invoice.setHoldReason(reason.trim());
        auditService.log("INVOICE", invoiceId, "HOLD", reason.trim(), userId);
        return toResponse(invoice);
    }

    @Override
    public InvoiceResponse releaseHold(Long invoiceId, Long userId) {
        Invoice invoice = findOrThrow(invoiceId);
        if (!invoice.isOnHold()) {
            throw new BusinessRuleException("Invoice is not currently ON_HOLD");
        }
        invoiceRepository.updateHoldStatus(invoiceId, HoldStatus.RELEASED, null);
        invoice.setHoldStatus(HoldStatus.RELEASED);
        invoice.setHoldReason(null);
        auditService.log("INVOICE", invoiceId, "RELEASE_HOLD",
                "Released hold on " + invoice.getInvoiceNumber(), userId);
        return toResponse(invoice);
    }

    @Override
    public InvoiceResponse getInvoice(Long invoiceId) {
        invoiceRepository.markOverdueInvoices(LocalDate.now());
        return toResponse(findOrThrow(invoiceId));
    }

    @Override
    public List<InvoiceResponse> listInvoices() {
        invoiceRepository.markOverdueInvoices(LocalDate.now());
        return invoiceRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    private Invoice buildInvoice(CreateInvoiceRequest request, Client client,
                                 AccountingPeriod period, LocalDate invoiceDate) {
        Invoice invoice = new Invoice();
        applyLines(invoice, request.lines());
        invoice.setInvoiceNumber(generateInvoiceNumber(invoiceDate));
        invoice.setClientId(client.getClientId());
        invoice.setPeriodId(period.getPeriodId());
        invoice.setInvoiceDate(invoiceDate);
        invoice.setDueDate(invoiceDate.plusDays(client.getPaymentTermsDays()));
        invoice.setClientPoRef(request.clientPoRef());
        invoice.setTdsExpected(request.tdsExpected() != null ? request.tdsExpected() : BigDecimal.ZERO);
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setCreditedAmount(BigDecimal.ZERO);
        invoice.setOutstandingAmount(invoice.getTotalAmount());
        invoice.setStatus(InvoiceStatus.DRAFT);
        invoice.setHoldStatus(HoldStatus.NONE);
        invoice.setCreatedBy(request.createdBy());
        return invoice;
    }

    private void applyLines(Invoice invoice, List<InvoiceLineRequest> lineRequests) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        List<InvoiceLine> lines = new ArrayList<>();

        for (InvoiceLineRequest lineReq : lineRequests) {
            if (lineReq.description() == null || lineReq.description().isBlank()
                    || lineReq.unitPrice() == null || lineReq.unitPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Each invoice line requires a description and positive unit price");
            }
            int qty = lineReq.quantity() != null && lineReq.quantity() > 0 ? lineReq.quantity() : 1;
            BigDecimal taxRate = lineReq.taxRate() != null ? lineReq.taxRate() : settingsService.getDefaultTaxRate();
            BigDecimal net = lineReq.unitPrice().multiply(BigDecimal.valueOf(qty));
            BigDecimal tax = net.multiply(taxRate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = net.add(tax);

            subtotal = subtotal.add(net);
            taxTotal = taxTotal.add(tax);

            InvoiceLine line = new InvoiceLine();
            line.setDescription(lineReq.description().trim());
            line.setQuantity(qty);
            line.setUnitPrice(lineReq.unitPrice());
            line.setTaxRate(taxRate);
            line.setLineTotal(lineTotal);
            lines.add(line);
        }

        invoice.setSubtotal(subtotal);
        invoice.setTaxTotal(taxTotal);
        invoice.setTotalAmount(subtotal.add(taxTotal));
        invoice.setLines(lines);
    }

    private void assertCreditLimit(Client client, BigDecimal newAmount) {
        BigDecimal currentExposure = invoiceRepository.sumOutstandingByClient(client.getClientId());
        ruleEngine.assertCreditLimit(client.getClientCode(), currentExposure, newAmount, client.getCreditLimit());
    }

    private void validateCreateRequest(CreateInvoiceRequest request) {
        if (request == null || request.clientId() == null || request.createdBy() == null
                || request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Client ID, actor, and at least one invoice line are required");
        }
    }

    private String generateInvoiceNumber(LocalDate date) {
        int sequence = invoiceRepository.nextSequenceForYear(date.getYear());
        return String.format("%s-%d-%04d", settingsService.getInvoiceNumberPrefix(), date.getYear(), sequence);
    }

    private Invoice findOrThrow(Long invoiceId) {
        return invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
    }

    @Override
    public InvoiceResponse toResponse(Invoice inv) {
        List<InvoiceLineResponse> lineResponses = inv.getLines().stream()
                .map(l -> new InvoiceLineResponse(
                        l.getLineId(), l.getDescription(), l.getQuantity(),
                        l.getUnitPrice(), l.getTaxRate(), l.getLineTotal()))
                .toList();
        return new InvoiceResponse(
                inv.getInvoiceId(), inv.getInvoiceNumber(), inv.getClientId(), inv.getPeriodId(),
                inv.getInvoiceDate(), inv.getDueDate(), inv.getClientPoRef(),
                inv.getSubtotal(), inv.getTaxTotal(), inv.getTdsExpected(), inv.getTotalAmount(),
                inv.getPaidAmount(), inv.getCreditedAmount(), inv.getOutstandingAmount(),
                inv.getStatus(), inv.getHoldStatus(), inv.getHoldReason(), lineResponses
        );
    }
}
