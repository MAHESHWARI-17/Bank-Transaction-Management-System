package com.bank.auditservice.dto.response;

import com.bank.auditservice.entity.AuditTransaction;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class AuditTransactionResponse {

    private String transactionRef;
    private String accountNumber;
    private String counterpartAccount;
    private String customerId;
    private String transactionType;
    private String flowDirection;   // CREDIT or DEBIT
    private BigDecimal amount;
    private BigDecimal feeAmount;
    private BigDecimal totalDebited;
    private BigDecimal balanceBefore;
    private BigDecimal balanceAfter;
    private String status;
    private String description;
    private LocalDateTime transactionTime;
    private String summary;

    public static AuditTransactionResponse from(AuditTransaction a) {
        String summary = buildSummary(a);
        return AuditTransactionResponse.builder()
                .transactionRef(a.getTransactionRef())
                .accountNumber(a.getAccountNumber())
                .counterpartAccount(a.getCounterpartAccount())
                .customerId(a.getCustomerId())
                .transactionType(a.getTransactionType().name())
                .flowDirection(a.getFlowDirection().name())
                .amount(a.getAmount())
                .feeAmount(a.getFeeAmount())
                .totalDebited(a.getTotalDebited())
                .balanceBefore(a.getBalanceBefore())
                .balanceAfter(a.getBalanceAfter())
                .status(a.getStatus().name())
                .description(a.getDescription())
                .transactionTime(a.getTransactionTime())
                .summary(summary)
                .build();
    }

    private static String buildSummary(AuditTransaction a) {
        return switch (a.getTransactionType()) {
            case DEPOSIT -> String.format(
                    "CREDIT ₹%.2f deposited to %s. Balance: ₹%.2f",
                    a.getAmount(), a.getAccountNumber(), a.getBalanceAfter());
            case WITHDRAWAL -> String.format(
                    "DEBIT ₹%.2f withdrawn from %s (Fee: ₹%.2f). Balance: ₹%.2f",
                    a.getAmount(), a.getAccountNumber(),
                    a.getFeeAmount(), a.getBalanceAfter());
            case TRANSFER -> {
                if (a.getFlowDirection() == AuditTransaction.FlowDirection.DEBIT) {
                    yield String.format(
                            "DEBIT ₹%.2f transferred to %s (Fee: ₹%.2f). Balance: ₹%.2f",
                            a.getAmount(), a.getCounterpartAccount(),
                            a.getFeeAmount(), a.getBalanceAfter());
                } else {
                    yield String.format(
                            "CREDIT ₹%.2f received from %s. Balance: ₹%.2f",
                            a.getAmount(), a.getCounterpartAccount(), a.getBalanceAfter());
                }
            }
        };
    }
}
