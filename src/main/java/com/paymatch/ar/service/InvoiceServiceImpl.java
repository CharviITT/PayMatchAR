package com.paymatch.ar.service;

import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.InvoiceLineRequest;
import com.paymatch.ar.dto.InvoiceLineResponse;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.exception.ResourceNotFoundException;
import com.paymatch.ar.model.AccountingPeriod;
import com.paymatch.ar.model.Client;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceLine;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.repository.ClientRepository;
import com.paymatch.ar.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link InvoiceService}.
 */
@Service
public class InvoiceServiceImpl implements InvoiceService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final InvoiceRepository invoiceRepository;
    private final ClientRepository clientRepository;
    private final AccountingPeriodService periodService;

    public InvoiceServiceImpl(InvoiceRepository invoiceRepository,
                              ClientRepository clientRepository,
                              AccountingPeriodService periodService) {
        this.invoiceRepository = invoiceRepository;
        this.clientRepository = clientRepository;
        this.periodService = periodService;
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
        if (request.postImmediately()) {
            validateCreditLimit(client, invoice.getTotalAmount());
            invoice.setStatus(InvoiceStatus.POSTED);
        }

        return toResponse(invoiceRepository.save(invoice));
    }

    @Override
    @Transactional
    public InvoiceResponse postInvoice(Long invoiceId) {
        Invoice invoice = findOrThrow(invoiceId);
        if (invoice.getStatus() != InvoiceStatus.DRAFT) {
            throw new IllegalArgumentException("Only DRAFT invoices can be posted");
        }
        periodService.requireOpenPeriodForDate(invoice.getInvoiceDate());

        Client client = clientRepository.findById(invoice.getClientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found: " + invoice.getClientId()));
        validateCreditLimit(client, invoice.getTotalAmount());

        invoiceRepository.updateStatus(invoiceId, InvoiceStatus.POSTED);
        invoice.setStatus(InvoiceStatus.POSTED);
        return toResponse(invoice);
    }

    @Override
    public InvoiceResponse placeOnHold(Long invoiceId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Hold reason is required");
        }
        Invoice invoice = findOrThrow(invoiceId);
        if (invoice.getStatus() == InvoiceStatus.PAID || invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new IllegalArgumentException("Cannot place PAID or CANCELLED invoice on hold");
        }
        invoiceRepository.updateHoldStatus(invoiceId, HoldStatus.ON_HOLD, reason.trim());
        invoice.setHoldStatus(HoldStatus.ON_HOLD);
        invoice.setHoldReason(reason.trim());
        return toResponse(invoice);
    }

    @Override
    public InvoiceResponse releaseHold(Long invoiceId) {
        Invoice invoice = findOrThrow(invoiceId);
        if (invoice.getHoldStatus() != HoldStatus.ON_HOLD) {
            throw new IllegalArgumentException("Invoice is not currently ON_HOLD");
        }
        invoiceRepository.updateHoldStatus(invoiceId, HoldStatus.RELEASED, null);
        invoice.setHoldStatus(HoldStatus.RELEASED);
        invoice.setHoldReason(null);
        return toResponse(invoice);
    }

    @Override
    public InvoiceResponse getInvoice(Long invoiceId) {
        return toResponse(findOrThrow(invoiceId));
    }

    @Override
    public List<InvoiceResponse> listInvoices() {
        return invoiceRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    private Invoice buildInvoice(CreateInvoiceRequest request, Client client,
                                 AccountingPeriod period, LocalDate invoiceDate) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        List<InvoiceLine> lines = new ArrayList<>();

        for (InvoiceLineRequest lineReq : request.lines()) {
            int qty = lineReq.quantity() != null && lineReq.quantity() > 0 ? lineReq.quantity() : 1;
            BigDecimal taxRate = lineReq.taxRate() != null ? lineReq.taxRate() : BigDecimal.ZERO;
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

        BigDecimal totalAmount = subtotal.add(taxTotal);
        BigDecimal tdsExpected = request.tdsExpected() != null ? request.tdsExpected() : BigDecimal.ZERO;

        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber(generateInvoiceNumber(invoiceDate));
        invoice.setClientId(client.getClientId());
        invoice.setPeriodId(period.getPeriodId());
        invoice.setInvoiceDate(invoiceDate);
        invoice.setDueDate(invoiceDate.plusDays(client.getPaymentTermsDays()));
        invoice.setClientPoRef(request.clientPoRef());
        invoice.setSubtotal(subtotal);
        invoice.setTaxTotal(taxTotal);
        invoice.setTdsExpected(tdsExpected);
        invoice.setTotalAmount(totalAmount);
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setCreditedAmount(BigDecimal.ZERO);
        invoice.setOutstandingAmount(totalAmount);
        invoice.setStatus(InvoiceStatus.DRAFT);
        invoice.setHoldStatus(HoldStatus.NONE);
        invoice.setCreatedBy(request.createdBy() != null ? request.createdBy() : 1L);
        invoice.setLines(lines);
        return invoice;
    }

    private void validateCreditLimit(Client client, BigDecimal newAmount) {
        BigDecimal currentExposure = invoiceRepository.sumOutstandingByClient(client.getClientId());
        if (currentExposure.add(newAmount).compareTo(client.getCreditLimit()) > 0) {
            throw new IllegalArgumentException("Client credit limit exceeded for " + client.getClientCode());
        }
    }

    private void validateCreateRequest(CreateInvoiceRequest request) {
        if (request == null || request.clientId() == null || request.lines() == null || request.lines().isEmpty()) {
            throw new IllegalArgumentException("Client ID and at least one invoice line are required");
        }
        for (InvoiceLineRequest line : request.lines()) {
            if (line.description() == null || line.description().isBlank()
                    || line.unitPrice() == null || line.unitPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Each invoice line requires a description and positive unit price");
            }
        }
    }

    private String generateInvoiceNumber(LocalDate date) {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "INV-" + date.getYear() + "-" + suffix;
    }

    private Invoice findOrThrow(Long invoiceId) {
        return invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
    }

    private InvoiceResponse toResponse(Invoice inv) {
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
