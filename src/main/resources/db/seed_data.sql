-- PayMatch AR demo seed data. Safe to re-run because of INSERT IGNORE / unique keys.
-- Default password for all seeded staff: Password123
-- SHA-256: 008c70392e3abfbd0fa47bbc2ed96aa99bd49e159727fcba0f2e6abeb3a9d601

INSERT IGNORE INTO users (user_id, full_name, email, password_hash, role, is_active) VALUES
(1, 'Aarav Sharma', 'admin@paymatch.local', '008c70392e3abfbd0fa47bbc2ed96aa99bd49e159727fcba0f2e6abeb3a9d601', 'FINANCE_ADMIN', TRUE),
(2, 'Meenakshi Rao', 'clerk@paymatch.local', '008c70392e3abfbd0fa47bbc2ed96aa99bd49e159727fcba0f2e6abeb3a9d601', 'AR_CLERK', TRUE),
(3, 'Vikram Patel', 'auditor@paymatch.local', '008c70392e3abfbd0fa47bbc2ed96aa99bd49e159727fcba0f2e6abeb3a9d601', 'AUDITOR', TRUE);

INSERT IGNORE INTO accounting_periods (period_id, period_code, start_date, end_date, status) VALUES
(1, '2026-11', '2026-11-01', '2026-11-30', 'CLOSED'),
(2, '2026-12', '2026-12-01', '2026-12-31', 'OPEN');

INSERT IGNORE INTO clients (client_id, client_code, name, email, phone, gstin, payment_terms_days, credit_limit, on_account_credit) VALUES
(101, 'ACME-01', 'Acme Tech Pvt Ltd', 'accounts@acmetech.in', '+919876543210', '29ABCDE1234F1Z5', 30, 250000.00, 0.00),
(102, 'NOVA-02', 'Nova Retail LLP', 'finance@novaretail.in', '+919812345678', '27PQRSX9876K1Z2', 15, 150000.00, 0.00);

INSERT IGNORE INTO invoices (
    invoice_id, invoice_number, client_id, period_id, invoice_date, due_date, client_po_ref,
    subtotal, tax_total, tds_expected, total_amount, paid_amount, credited_amount, outstanding_amount,
    status, hold_status, hold_reason, created_by
) VALUES
(1, 'INV-2026-0101', 101, 2, '2026-12-01', '2026-12-31', 'PO-8801', 10000.00, 1800.00, 0.00, 11800.00, 0.00, 0.00, 11800.00, 'POSTED', 'NONE', NULL, 2),
(2, 'INV-2026-0102', 101, 2, '2026-12-02', '2026-12-17', 'PO-8802', 12000.00, 0.00, 0.00, 12000.00, 0.00, 0.00, 12000.00, 'POSTED', 'ON_HOLD', 'Disputed line item', 2),
(3, 'INV-2026-0103', 101, 2, '2026-12-03', '2026-12-18', 'PO-8803', 15000.00, 0.00, 0.00, 15000.00, 0.00, 0.00, 15000.00, 'POSTED', 'NONE', NULL, 2),
(4, 'INV-2026-0104', 102, 2, '2026-12-04', '2026-12-19', 'PO-9901', 5000.00, 0.00, 0.00, 5000.00, 0.00, 0.00, 5000.00, 'POSTED', 'NONE', NULL, 2);

INSERT IGNORE INTO invoice_lines (line_id, invoice_id, description, quantity, unit_price, tax_rate, line_total) VALUES
(1, 1, 'Cloud Consulting Retainer', 1, 10000.00, 18.00, 11800.00),
(2, 2, 'Implementation Support', 1, 12000.00, 0.00, 12000.00),
(3, 3, 'Managed Services', 1, 15000.00, 0.00, 15000.00),
(4, 4, 'Store Analytics Setup', 1, 5000.00, 0.00, 5000.00);
