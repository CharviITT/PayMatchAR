-- PayMatch AR — Normalized MySQL Schema (9 Tables)

CREATE TABLE IF NOT EXISTS users (
    user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NULL,
    password_setup_code VARCHAR(64) NULL,
    role ENUM('FINANCE_ADMIN', 'AR_CLERK', 'AUDITOR') NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS clients (
    client_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    email VARCHAR(150) NOT NULL,
    phone VARCHAR(30),
    gstin VARCHAR(30),
    payment_terms_days INT NOT NULL DEFAULT 30,
    credit_limit DECIMAL(15, 2) NOT NULL DEFAULT 100000.00,
    on_account_credit DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS accounting_periods (
    period_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    period_code VARCHAR(10) NOT NULL UNIQUE, -- Format: YYYY-MM
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status ENUM('OPEN', 'CLOSED') NOT NULL DEFAULT 'OPEN',
    closed_by BIGINT NULL,
    closed_at TIMESTAMP NULL,
    CONSTRAINT fk_period_closed_by FOREIGN KEY (closed_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS invoices (
    invoice_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    invoice_number VARCHAR(50) NOT NULL UNIQUE,
    client_id BIGINT NOT NULL,
    period_id BIGINT NOT NULL,
    invoice_date DATE NOT NULL,
    due_date DATE NOT NULL,
    client_po_ref VARCHAR(60),
    subtotal DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tax_total DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tds_expected DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    total_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    paid_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    credited_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    outstanding_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    status ENUM('DRAFT', 'POSTED', 'PARTIAL', 'PAID', 'OVERDUE', 'CANCELLED') NOT NULL DEFAULT 'DRAFT',
    hold_status ENUM('NONE', 'ON_HOLD', 'RELEASED') NOT NULL DEFAULT 'NONE',
    hold_reason VARCHAR(255),
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_inv_client FOREIGN KEY (client_id) REFERENCES clients(client_id),
    CONSTRAINT fk_inv_period FOREIGN KEY (period_id) REFERENCES accounting_periods(period_id),
    CONSTRAINT fk_inv_user FOREIGN KEY (created_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS invoice_lines (
    line_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    invoice_id BIGINT NOT NULL,
    description VARCHAR(255) NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    unit_price DECIMAL(15, 2) NOT NULL,
    tax_rate DECIMAL(5, 2) NOT NULL DEFAULT 0.00,
    line_total DECIMAL(15, 2) NOT NULL,
    CONSTRAINT fk_line_invoice FOREIGN KEY (invoice_id) REFERENCES invoices(invoice_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS credit_notes (
    credit_note_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    credit_note_number VARCHAR(50) NOT NULL UNIQUE,
    invoice_id BIGINT NOT NULL,
    client_id BIGINT NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    status ENUM('PENDING_APPROVAL', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by BIGINT NOT NULL,
    approved_by BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cn_invoice FOREIGN KEY (invoice_id) REFERENCES invoices(invoice_id),
    CONSTRAINT fk_cn_client FOREIGN KEY (client_id) REFERENCES clients(client_id),
    CONSTRAINT fk_cn_req_by FOREIGN KEY (requested_by) REFERENCES users(user_id),
    CONSTRAINT fk_cn_app_by FOREIGN KEY (approved_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS payments (
    payment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bank_reference VARCHAR(100) NOT NULL UNIQUE,
    client_id BIGINT NULL,
    payment_date DATE NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    allocated_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    unallocated_amount DECIMAL(15, 2) NOT NULL,
    tds_deducted DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    discount_taken DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    payment_mode VARCHAR(40) NOT NULL,
    bank_remark VARCHAR(255),
    match_status ENUM('UNMATCHED', 'MATCHED', 'PARTIALLY_ALLOCATED', 'OVERPAID_TO_CREDIT', 'SUSPENSE', 'REFUNDED') NOT NULL DEFAULT 'UNMATCHED',
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pay_client FOREIGN KEY (client_id) REFERENCES clients(client_id),
    CONSTRAINT fk_pay_user FOREIGN KEY (created_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS payment_allocations (
    allocation_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id BIGINT NOT NULL,
    invoice_id BIGINT NOT NULL,
    allocated_amount DECIMAL(15, 2) NOT NULL,
    writeoff_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    tds_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    discount_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    match_strategy VARCHAR(60) NOT NULL,
    allocated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    allocated_by BIGINT NOT NULL,
    CONSTRAINT fk_alloc_payment FOREIGN KEY (payment_id) REFERENCES payments(payment_id),
    CONSTRAINT fk_alloc_invoice FOREIGN KEY (invoice_id) REFERENCES invoices(invoice_id),
    CONSTRAINT fk_alloc_user FOREIGN KEY (allocated_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    entity_type VARCHAR(50) NOT NULL,
    entity_id BIGINT NOT NULL,
    action VARCHAR(60) NOT NULL,
    details VARCHAR(500),
    performed_by BIGINT NULL,
    performed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user FOREIGN KEY (performed_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS app_settings (
    setting_key VARCHAR(80) PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by BIGINT NULL,
    CONSTRAINT fk_setting_user FOREIGN KEY (updated_by) REFERENCES users(user_id)
);

CREATE TABLE IF NOT EXISTS lookup_values (
    lookup_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lookup_type VARCHAR(40) NOT NULL,
    lookup_code VARCHAR(60) NOT NULL,
    lookup_label VARCHAR(120) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE KEY uk_lookup_type_code (lookup_type, lookup_code)
);

ALTER TABLE payments MODIFY COLUMN payment_mode VARCHAR(40) NOT NULL;
ALTER TABLE users MODIFY COLUMN password_hash VARCHAR(255) NULL;
