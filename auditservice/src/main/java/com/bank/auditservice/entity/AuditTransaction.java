package com.bank.auditservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "audit_transactions", indexes = {
    @Index(name = "idx_audit_account",     columnList = "account_number"),
    @Index(name = "idx_audit_customer",    columnList = "customer_id"),
    @Index(name = "idx_audit_txn_ref",     columnList = "transaction_ref"),
    @Index(name = "idx_audit_created_at",  columnList = "created_at"),
    @Index(name = "idx_audit_type",        columnList = "transaction_type")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "audit_id", updatable = false, nullable = false)
    private UUID auditId;

    @Column(name = "transaction_ref", nullable = false, unique = true, length = 20)
    private String transactionRef;

    // The primary account affected (from_account for debit, to_account for credit/deposit)
    @Column(name = "account_number", length = 20)
    private String accountNumber;

    // The counterpart account (for transfers)
    @Column(name = "counterpart_account", length = 20)
    private String counterpartAccount;

    @Column(name = "customer_id", nullable = false, length = 15)
    private String customerId;

    @Column(name = "customer_email", length = 150)
    private String customerEmail;

    @Column(name = "customer_name", length = 100)
    private String customerName;

    @Column(name = "transaction_type", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private TransactionType transactionType;

    // CREDIT = money came in (deposit, received transfer)
    // DEBIT  = money went out (withdrawal, sent transfer)
    @Column(name = "flow_direction", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private FlowDirection flowDirection;

    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "fee_amount", precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal feeAmount = BigDecimal.ZERO;

    @Column(name = "total_debited", precision = 18, scale = 2)
    @Builder.Default
    private BigDecimal totalDebited = BigDecimal.ZERO;

    @Column(name = "balance_before", precision = 18, scale = 2)
    private BigDecimal balanceBefore;

    @Column(name = "balance_after", precision = 18, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "status", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private TransactionStatus status;

    @Column(name = "description", length = 255)
    private String description;

    // Timestamp of the original transaction (from transaction-service)
    @Column(name = "transaction_time", nullable = false)
    private LocalDateTime transactionTime;

    // When this audit record was created
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Whether the email notification was sent
    @Column(name = "email_sent", nullable = false)
    @Builder.Default
    private boolean emailSent = false;

    public enum TransactionType {
        DEPOSIT, WITHDRAWAL, TRANSFER
    }

    public enum FlowDirection {
        CREDIT, DEBIT
    }

    public enum TransactionStatus {
        SUCCESS, FAILED, PENDING
    }
}
