package com.bank.auditservice.dto.request;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Payload sent by the transaction-service after every transaction.
 * Received at POST /api/v1/audit/events via X-Internal-API-Key auth.
 */
@Data
public class AuditEventRequest {

    private String transactionRef;
    private String transactionType;   // DEPOSIT | WITHDRAWAL | TRANSFER
    private String status;            // SUCCESS | FAILED | PENDING

    private String fromAccount;       // null for deposits
    private String toAccount;         // null for withdrawals

    private String initiatedByCustomerId;
    private String initiatedByEmail;  // fetched by transaction-service or audit-service
    private String initiatedByName;

    private BigDecimal amount;
    private BigDecimal feeAmount;
    private BigDecimal feeRate;
    private BigDecimal totalDebited;
    private BigDecimal balanceBefore;
    private BigDecimal balanceAfter;

    private String description;
    private LocalDateTime transactionTime;
}
