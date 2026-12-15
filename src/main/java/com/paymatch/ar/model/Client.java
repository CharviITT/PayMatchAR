package com.paymatch.ar.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Domain entity representing a billed client and their credit profile.
 */
public class Client {

    private Long clientId;
    private String clientCode;
    private String name;
    private String email;
    private String phone;
    private String gstin;
    private int paymentTermsDays;
    private BigDecimal creditLimit;
    private BigDecimal onAccountCredit;
    private Instant createdAt;

    public Client() {
    }

    public Client(Long clientId, String clientCode, String name, String email, String phone,
                  String gstin, int paymentTermsDays, BigDecimal creditLimit,
                  BigDecimal onAccountCredit, Instant createdAt) {
        this.clientId = clientId;
        this.clientCode = clientCode;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.gstin = gstin;
        this.paymentTermsDays = paymentTermsDays;
        this.creditLimit = creditLimit;
        this.onAccountCredit = onAccountCredit;
        this.createdAt = createdAt;
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public String getClientCode() { return clientCode; }
    public void setClientCode(String clientCode) { this.clientCode = clientCode; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public int getPaymentTermsDays() { return paymentTermsDays; }
    public void setPaymentTermsDays(int paymentTermsDays) { this.paymentTermsDays = paymentTermsDays; }

    public BigDecimal getCreditLimit() { return creditLimit; }
    public void setCreditLimit(BigDecimal creditLimit) { this.creditLimit = creditLimit; }

    public BigDecimal getOnAccountCredit() { return onAccountCredit; }
    public void setOnAccountCredit(BigDecimal onAccountCredit) { this.onAccountCredit = onAccountCredit; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
