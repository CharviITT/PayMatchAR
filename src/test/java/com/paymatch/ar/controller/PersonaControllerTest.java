package com.paymatch.ar.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paymatch.ar.config.RoleAuthorizationInterceptor;
import com.paymatch.ar.dto.CreateInvoiceRequest;
import com.paymatch.ar.dto.InvoiceLineRequest;
import com.paymatch.ar.dto.InvoiceResponse;
import com.paymatch.ar.exception.AuthenticationException;
import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.InvoiceStatus;
import com.paymatch.ar.model.Role;
import com.paymatch.ar.service.InvoiceService;
import com.paymatch.ar.service.SessionRegistry;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class PersonaControllerTest {

    @Test
    void clerkInvoiceCreateIsAttributedToTheSignedInPersona() {
        InvoiceService invoiceService = mock(InvoiceService.class);
        InvoiceController controller = new InvoiceController(invoiceService);
        MockHttpServletRequest request = requestFor(2L, Role.AR_CLERK);
        CreateInvoiceRequest body = new CreateInvoiceRequest(
                101L, LocalDate.of(2026, 12, 10), "PO-1", BigDecimal.ZERO, 99L, true,
                List.of(new InvoiceLineRequest("Consulting", 1, new BigDecimal("1000.00"), new BigDecimal("18.00"))));
        when(invoiceService.createInvoice(any())).thenReturn(sampleInvoice());

        var response = controller.createInvoice(body, request);

        ArgumentCaptor<CreateInvoiceRequest> captor = ArgumentCaptor.forClass(CreateInvoiceRequest.class);
        verify(invoiceService).createInvoice(captor.capture());
        assertEquals(2L, captor.getValue().createdBy());
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
    }

    @Test
    void adminInvoiceCreateIsAttributedToTheSignedInPersona() {
        InvoiceService invoiceService = mock(InvoiceService.class);
        InvoiceController controller = new InvoiceController(invoiceService);
        MockHttpServletRequest request = requestFor(1L, Role.FINANCE_ADMIN);
        CreateInvoiceRequest body = new CreateInvoiceRequest(
                101L, LocalDate.of(2026, 12, 10), "PO-1", BigDecimal.ZERO, null, false,
                List.of(new InvoiceLineRequest("Support", 1, new BigDecimal("500.00"), BigDecimal.ZERO)));
        when(invoiceService.createInvoice(any())).thenReturn(sampleInvoice());

        controller.createInvoice(body, request);

        ArgumentCaptor<CreateInvoiceRequest> captor = ArgumentCaptor.forClass(CreateInvoiceRequest.class);
        verify(invoiceService).createInvoice(captor.capture());
        assertEquals(1L, captor.getValue().createdBy());
    }

    @Test
    void auditorCannotCreateInvoiceWithoutASession() {
        InvoiceController controller = new InvoiceController(mock(InvoiceService.class));
        CreateInvoiceRequest body = new CreateInvoiceRequest(
                101L, LocalDate.of(2026, 12, 10), null, null, 3L, true,
                List.of(new InvoiceLineRequest("Support", 1, new BigDecimal("500.00"), BigDecimal.ZERO)));

        assertThrows(AuthenticationException.class,
                () -> controller.createInvoice(body, new MockHttpServletRequest()));
    }

    private MockHttpServletRequest requestFor(Long userId, Role role) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(RoleAuthorizationInterceptor.SESSION_ATTR,
                new SessionRegistry.SessionInfo(userId, role.name(), role.name().toLowerCase() + "@paymatch.local", role));
        return request;
    }

    private InvoiceResponse sampleInvoice() {
        return new InvoiceResponse(
                10L, "INV-2026-0104", 101L, 2L, LocalDate.of(2026, 12, 10), LocalDate.of(2027, 1, 9),
                "PO-1", new BigDecimal("1000.00"), new BigDecimal("180.00"), BigDecimal.ZERO,
                new BigDecimal("1180.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1180.00"),
                InvoiceStatus.POSTED, HoldStatus.NONE, null, List.of());
    }
}
