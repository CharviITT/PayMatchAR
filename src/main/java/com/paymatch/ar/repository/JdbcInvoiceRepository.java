package com.paymatch.ar.repository;

import com.paymatch.ar.model.HoldStatus;
import com.paymatch.ar.model.Invoice;
import com.paymatch.ar.model.InvoiceLine;
import com.paymatch.ar.model.InvoiceStatus;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * JDBC implementation of {@link InvoiceRepository} backed by MySQL.
 */
@Repository
public class JdbcInvoiceRepository implements InvoiceRepository {

    private static final String BASE_SELECT =
            "SELECT invoice_id, invoice_number, client_id, period_id, invoice_date, due_date, client_po_ref, "
            + "subtotal, tax_total, tds_expected, total_amount, paid_amount, credited_amount, outstanding_amount, "
            + "status, hold_status, hold_reason, created_by, created_at FROM invoices ";

    private static final RowMapper<Invoice> INVOICE_ROW_MAPPER = (rs, rowNum) -> {
        Invoice inv = new Invoice();
        inv.setInvoiceId(rs.getLong("invoice_id"));
        inv.setInvoiceNumber(rs.getString("invoice_number"));
        inv.setClientId(rs.getLong("client_id"));
        inv.setPeriodId(rs.getLong("period_id"));
        inv.setInvoiceDate(rs.getDate("invoice_date").toLocalDate());
        inv.setDueDate(rs.getDate("due_date").toLocalDate());
        inv.setClientPoRef(rs.getString("client_po_ref"));
        inv.setSubtotal(rs.getBigDecimal("subtotal"));
        inv.setTaxTotal(rs.getBigDecimal("tax_total"));
        inv.setTdsExpected(rs.getBigDecimal("tds_expected"));
        inv.setTotalAmount(rs.getBigDecimal("total_amount"));
        inv.setPaidAmount(rs.getBigDecimal("paid_amount"));
        inv.setCreditedAmount(rs.getBigDecimal("credited_amount"));
        inv.setOutstandingAmount(rs.getBigDecimal("outstanding_amount"));
        inv.setStatus(InvoiceStatus.valueOf(rs.getString("status")));
        inv.setHoldStatus(HoldStatus.valueOf(rs.getString("hold_status")));
        inv.setHoldReason(rs.getString("hold_reason"));
        inv.setCreatedBy(rs.getLong("created_by"));
        Timestamp createdTs = rs.getTimestamp("created_at");
        inv.setCreatedAt(createdTs != null ? createdTs.toInstant() : null);
        return inv;
    };

    private static final RowMapper<InvoiceLine> LINE_ROW_MAPPER = (rs, rowNum) -> new InvoiceLine(
            rs.getLong("line_id"),
            rs.getLong("invoice_id"),
            rs.getString("description"),
            rs.getInt("quantity"),
            rs.getBigDecimal("unit_price"),
            rs.getBigDecimal("tax_rate"),
            rs.getBigDecimal("line_total")
    );

    private final JdbcOperations jdbcOperations;

    public JdbcInvoiceRepository(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    @Override
    public Invoice save(Invoice invoice) {
        String sql = "INSERT INTO invoices (invoice_number, client_id, period_id, invoice_date, due_date, "
                + "client_po_ref, subtotal, tax_total, tds_expected, total_amount, paid_amount, credited_amount, "
                + "outstanding_amount, status, hold_status, hold_reason, created_by) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcOperations.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, invoice.getInvoiceNumber());
            ps.setLong(2, invoice.getClientId());
            ps.setLong(3, invoice.getPeriodId());
            ps.setDate(4, Date.valueOf(invoice.getInvoiceDate()));
            ps.setDate(5, Date.valueOf(invoice.getDueDate()));
            ps.setString(6, invoice.getClientPoRef());
            ps.setBigDecimal(7, invoice.getSubtotal());
            ps.setBigDecimal(8, invoice.getTaxTotal());
            ps.setBigDecimal(9, invoice.getTdsExpected());
            ps.setBigDecimal(10, invoice.getTotalAmount());
            ps.setBigDecimal(11, invoice.getPaidAmount());
            ps.setBigDecimal(12, invoice.getCreditedAmount());
            ps.setBigDecimal(13, invoice.getOutstandingAmount());
            ps.setString(14, invoice.getStatus().name());
            ps.setString(15, invoice.getHoldStatus().name());
            ps.setString(16, invoice.getHoldReason());
            ps.setLong(17, invoice.getCreatedBy());
            return ps;
        }, keyHolder);

        if (keyHolder.getKey() != null) {
            invoice.setInvoiceId(keyHolder.getKey().longValue());
        }

        saveLines(invoice);
        return invoice;
    }

    private void saveLines(Invoice invoice) {
        String lineSql = "INSERT INTO invoice_lines (invoice_id, description, quantity, unit_price, tax_rate, line_total) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        for (InvoiceLine line : invoice.getLines()) {
            KeyHolder lineKey = new GeneratedKeyHolder();
            jdbcOperations.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(lineSql, Statement.RETURN_GENERATED_KEYS);
                ps.setLong(1, invoice.getInvoiceId());
                ps.setString(2, line.getDescription());
                ps.setInt(3, line.getQuantity());
                ps.setBigDecimal(4, line.getUnitPrice());
                ps.setBigDecimal(5, line.getTaxRate());
                ps.setBigDecimal(6, line.getLineTotal());
                return ps;
            }, lineKey);
            if (lineKey.getKey() != null) {
                line.setLineId(lineKey.getKey().longValue());
                line.setInvoiceId(invoice.getInvoiceId());
            }
        }
    }

    @Override
    public Optional<Invoice> findById(Long invoiceId) {
        Optional<Invoice> invoice = jdbcOperations.query(
                BASE_SELECT + "WHERE invoice_id = ?", INVOICE_ROW_MAPPER, invoiceId).stream().findFirst();
        invoice.ifPresent(this::attachLines);
        return invoice;
    }

    @Override
    public Optional<Invoice> findByNumber(String invoiceNumber) {
        Optional<Invoice> invoice = jdbcOperations.query(
                BASE_SELECT + "WHERE invoice_number = ?", INVOICE_ROW_MAPPER, invoiceNumber).stream().findFirst();
        invoice.ifPresent(this::attachLines);
        return invoice;
    }

    @Override
    public List<Invoice> findAll() {
        List<Invoice> invoices = jdbcOperations.query(BASE_SELECT + "ORDER BY invoice_id DESC", INVOICE_ROW_MAPPER);
        invoices.forEach(this::attachLines);
        return invoices;
    }

    @Override
    public List<Invoice> findOpenByClientOrderByDueDate(Long clientId) {
        String sql = BASE_SELECT + "WHERE client_id = ? AND status IN ('POSTED', 'PARTIAL', 'OVERDUE') "
                + "AND outstanding_amount > 0 ORDER BY due_date ASC, invoice_id ASC";
        return jdbcOperations.query(sql, INVOICE_ROW_MAPPER, clientId);
    }

    @Override
    public BigDecimal sumOutstandingByClient(Long clientId) {
        String sql = "SELECT COALESCE(SUM(outstanding_amount), 0.00) FROM invoices "
                + "WHERE client_id = ? AND status IN ('POSTED', 'PARTIAL', 'OVERDUE')";
        BigDecimal result = jdbcOperations.queryForObject(sql, BigDecimal.class, clientId);
        return result != null ? result : BigDecimal.ZERO;
    }

    @Override
    public void updateStatus(Long invoiceId, InvoiceStatus status) {
        jdbcOperations.update("UPDATE invoices SET status = ? WHERE invoice_id = ?", status.name(), invoiceId);
    }

    @Override
    public void updateHoldStatus(Long invoiceId, HoldStatus holdStatus, String holdReason) {
        jdbcOperations.update("UPDATE invoices SET hold_status = ?, hold_reason = ? WHERE invoice_id = ?",
                holdStatus.name(), holdReason, invoiceId);
    }

    @Override
    public void updateAmountsAndStatus(Long invoiceId, BigDecimal paidAmount, BigDecimal creditedAmount,
                                       BigDecimal outstandingAmount, InvoiceStatus status) {
        String sql = "UPDATE invoices SET paid_amount = ?, credited_amount = ?, outstanding_amount = ?, status = ? "
                + "WHERE invoice_id = ?";
        jdbcOperations.update(sql, paidAmount, creditedAmount, outstandingAmount, status.name(), invoiceId);
    }

    @Override
    public void updateDraft(Invoice invoice) {
        jdbcOperations.update(
                "UPDATE invoices SET invoice_date = ?, due_date = ?, client_po_ref = ?, subtotal = ?, tax_total = ?, "
                        + "tds_expected = ?, total_amount = ?, outstanding_amount = ?, period_id = ? WHERE invoice_id = ? AND status = 'DRAFT'",
                Date.valueOf(invoice.getInvoiceDate()),
                Date.valueOf(invoice.getDueDate()),
                invoice.getClientPoRef(),
                invoice.getSubtotal(),
                invoice.getTaxTotal(),
                invoice.getTdsExpected(),
                invoice.getTotalAmount(),
                invoice.getOutstandingAmount(),
                invoice.getPeriodId(),
                invoice.getInvoiceId());
        jdbcOperations.update("DELETE FROM invoice_lines WHERE invoice_id = ?", invoice.getInvoiceId());
        saveLines(invoice);
    }

    @Override
    public int nextSequenceForYear(int year) {
        String prefix = "INV-" + year + "-";
        List<String> numbers = jdbcOperations.query(
                "SELECT invoice_number FROM invoices WHERE invoice_number LIKE ?",
                (rs, rowNum) -> rs.getString("invoice_number"),
                prefix + "%");
        int max = 0;
        for (String number : numbers) {
            String suffix = number.substring(prefix.length());
            if (suffix.chars().allMatch(Character::isDigit)) {
                max = Math.max(max, Integer.parseInt(suffix));
            }
        }
        return max + 1;
    }

    @Override
    public void markOverdueInvoices(java.time.LocalDate today) {
        jdbcOperations.update(
                "UPDATE invoices SET status = 'OVERDUE' WHERE status IN ('POSTED', 'PARTIAL') "
                        + "AND due_date < ? AND outstanding_amount > 0",
                Date.valueOf(today));
    }

    @Override
    public List<Invoice> findByClientId(Long clientId) {
        List<Invoice> invoices = jdbcOperations.query(
                BASE_SELECT + "WHERE client_id = ? ORDER BY invoice_id DESC", INVOICE_ROW_MAPPER, clientId);
        invoices.forEach(this::attachLines);
        return invoices;
    }

    @Override
    public BigDecimal sumBilledByClient(Long clientId) {
        BigDecimal result = jdbcOperations.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0.00) FROM invoices WHERE client_id = ? AND status <> 'DRAFT' AND status <> 'CANCELLED'",
                BigDecimal.class, clientId);
        return result != null ? result : BigDecimal.ZERO;
    }

    @Override
    public BigDecimal sumPaidByClient(Long clientId) {
        BigDecimal result = jdbcOperations.queryForObject(
                "SELECT COALESCE(SUM(paid_amount), 0.00) FROM invoices WHERE client_id = ? AND status <> 'DRAFT' AND status <> 'CANCELLED'",
                BigDecimal.class, clientId);
        return result != null ? result : BigDecimal.ZERO;
    }

    private void attachLines(Invoice invoice) {
        String sql = "SELECT line_id, invoice_id, description, quantity, unit_price, tax_rate, line_total "
                + "FROM invoice_lines WHERE invoice_id = ? ORDER BY line_id ASC";
        invoice.setLines(jdbcOperations.query(sql, LINE_ROW_MAPPER, invoice.getInvoiceId()));
    }
}
