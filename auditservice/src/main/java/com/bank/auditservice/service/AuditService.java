package com.bank.auditservice.service;

import com.bank.auditservice.dto.request.AuditEventRequest;
import com.bank.auditservice.dto.response.AuditTransactionResponse;
import com.bank.auditservice.entity.AuditTransaction;
import com.bank.auditservice.repository.AuditTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    private final AuditTransactionRepository auditTransactionRepository;

    // ── Receive and persist audit event from transaction-service ──
    @Transactional
    public void recordEvent(AuditEventRequest req) {

        if (auditTransactionRepository.existsByTransactionRef(req.getTransactionRef())) {
            log.warn("Duplicate audit event ignored: {}", req.getTransactionRef());
            return;
        }

        AuditTransaction.TransactionType type =
                AuditTransaction.TransactionType.valueOf(req.getTransactionType());
        AuditTransaction.TransactionStatus status =
                AuditTransaction.TransactionStatus.valueOf(req.getStatus());

        List<AuditTransaction> records = buildAuditRecords(req, type, status);
        auditTransactionRepository.saveAll(records);

        log.info("Audit event recorded: {} | type={} | status={}",
                req.getTransactionRef(), type, status);
    }

    // ── Customer: own transactions for an account in date range ───
    public List<AuditTransactionResponse> getForCustomer(
            String customerId, String accountNumber, LocalDate from, LocalDate to) {

        return auditTransactionRepository
                .findByAccountAndCustomerAndDateRange(
                        accountNumber, customerId,
                        from.atStartOfDay(), to.atTime(23, 59, 59))
                .stream()
                .map(AuditTransactionResponse::from)
                .collect(Collectors.toList());
    }

    // ── Customer: credit/debit summary for own account ────────────
    public Map<String, Object> getSummaryForCustomer(
            String customerId, String accountNumber, LocalDate from, LocalDate to) {

        List<AuditTransaction> txns = auditTransactionRepository
                .findByAccountAndCustomerAndDateRange(
                        accountNumber, customerId,
                        from.atStartOfDay(), to.atTime(23, 59, 59));

        return buildSummary(accountNumber, from, to, txns);
    }

    // ── Compliance/Admin: transactions for ANY account ────────────
    public List<AuditTransactionResponse> getForAccount(
            String accountNumber, LocalDate from, LocalDate to) {

        return auditTransactionRepository
                .findByAccountAndDateRange(
                        accountNumber,
                        from.atStartOfDay(), to.atTime(23, 59, 59))
                .stream()
                .map(AuditTransactionResponse::from)
                .collect(Collectors.toList());
    }

    // ── Compliance/Admin: summary for any account ─────────────────
    public Map<String, Object> getSummaryForAccount(
            String accountNumber, LocalDate from, LocalDate to) {

        List<AuditTransaction> txns = auditTransactionRepository
                .findByAccountAndDateRange(
                        accountNumber,
                        from.atStartOfDay(), to.atTime(23, 59, 59));

        return buildSummary(accountNumber, from, to, txns);
    }

    // ── Compliance/Admin: all transactions by a customer ──────────
    public List<AuditTransactionResponse> getForCustomerAllAccounts(
            String customerId, LocalDate from, LocalDate to) {

        return auditTransactionRepository
                .findByCustomerAndDateRange(
                        customerId,
                        from.atStartOfDay(), to.atTime(23, 59, 59))
                .stream()
                .map(AuditTransactionResponse::from)
                .collect(Collectors.toList());
    }

    // ── Private helpers ───────────────────────────────────────────

    private List<AuditTransaction> buildAuditRecords(
            AuditEventRequest req,
            AuditTransaction.TransactionType type,
            AuditTransaction.TransactionStatus status) {

        List<AuditTransaction> records = new ArrayList<>();

        switch (type) {
            case DEPOSIT -> records.add(buildRecord(req, type, status,
                    req.getToAccount(), null,
                    req.getInitiatedByCustomerId(),
                    req.getInitiatedByEmail(), req.getInitiatedByName(),
                    AuditTransaction.FlowDirection.CREDIT,
                    req.getAmount(), BigDecimal.ZERO, req.getAmount(),
                    req.getBalanceBefore(), req.getBalanceAfter()));

            case WITHDRAWAL -> records.add(buildRecord(req, type, status,
                    req.getFromAccount(), null,
                    req.getInitiatedByCustomerId(),
                    req.getInitiatedByEmail(), req.getInitiatedByName(),
                    AuditTransaction.FlowDirection.DEBIT,
                    req.getAmount(), req.getFeeAmount(), req.getTotalDebited(),
                    req.getBalanceBefore(), req.getBalanceAfter()));

            case TRANSFER -> {
                // Debit record for sender
                records.add(buildRecord(req, type, status,
                        req.getFromAccount(), req.getToAccount(),
                        req.getInitiatedByCustomerId(),
                        req.getInitiatedByEmail(), req.getInitiatedByName(),
                        AuditTransaction.FlowDirection.DEBIT,
                        req.getAmount(), req.getFeeAmount(), req.getTotalDebited(),
                        req.getBalanceBefore(), req.getBalanceAfter()));

                // Credit record for recipient (ref suffixed so it stays unique)
                AuditEventRequest creditReq = shallowCopy(req);
                records.add(buildRecord(creditReq, type, status,
                        req.getToAccount(), req.getFromAccount(),
                        req.getInitiatedByCustomerId(),
                        req.getInitiatedByEmail(), req.getInitiatedByName(),
                        AuditTransaction.FlowDirection.CREDIT,
                        req.getAmount(), BigDecimal.ZERO, req.getAmount(),
                        null, null));
            }
        }
        return records;
    }

    private AuditTransaction buildRecord(
            AuditEventRequest req,
            AuditTransaction.TransactionType type,
            AuditTransaction.TransactionStatus status,
            String accountNumber, String counterpart,
            String customerId, String email, String name,
            AuditTransaction.FlowDirection flow,
            BigDecimal amount, BigDecimal fee, BigDecimal totalDebited,
            BigDecimal balanceBefore, BigDecimal balanceAfter) {

        // For the credit side of a transfer we suffix the ref so uniqueness holds
        String ref = (flow == AuditTransaction.FlowDirection.CREDIT
                      && type == AuditTransaction.TransactionType.TRANSFER)
                ? req.getTransactionRef() + "-CR"
                : req.getTransactionRef();

        return AuditTransaction.builder()
                .transactionRef(ref)
                .accountNumber(accountNumber)
                .counterpartAccount(counterpart)
                .customerId(customerId)
                .customerEmail(email)
                .customerName(name)
                .transactionType(type)
                .flowDirection(flow)
                .amount(amount)
                .feeAmount(fee)
                .totalDebited(totalDebited)
                .balanceBefore(balanceBefore)
                .balanceAfter(balanceAfter)
                .status(status)
                .description(req.getDescription())
                .transactionTime(req.getTransactionTime() != null
                        ? req.getTransactionTime() : LocalDateTime.now())
                .build();
    }

    private Map<String, Object> buildSummary(
            String accountNumber, LocalDate from, LocalDate to,
            List<AuditTransaction> txns) {

        BigDecimal totalCredit = BigDecimal.ZERO;
        BigDecimal totalDebit  = BigDecimal.ZERO;
        int creditCount = 0;
        int debitCount  = 0;

        for (AuditTransaction t : txns) {
            if (t.getStatus() != AuditTransaction.TransactionStatus.SUCCESS) continue;
            if (t.getFlowDirection() == AuditTransaction.FlowDirection.CREDIT) {
                totalCredit = totalCredit.add(t.getAmount());
                creditCount++;
            } else {
                totalDebit = totalDebit.add(t.getTotalDebited());
                debitCount++;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("accountNumber",     accountNumber);
        summary.put("fromDate",          from.toString());
        summary.put("toDate",            to.toString());
        summary.put("totalTransactions", txns.size());
        summary.put("totalCredit",       totalCredit);
        summary.put("creditCount",       creditCount);
        summary.put("totalDebit",        totalDebit);
        summary.put("debitCount",        debitCount);
        summary.put("netFlow",           totalCredit.subtract(totalDebit));
        return summary;
    }

    private AuditEventRequest shallowCopy(AuditEventRequest src) {
        AuditEventRequest copy = new AuditEventRequest();
        copy.setTransactionRef(src.getTransactionRef());
        copy.setTransactionType(src.getTransactionType());
        copy.setStatus(src.getStatus());
        copy.setFromAccount(src.getFromAccount());
        copy.setToAccount(src.getToAccount());
        copy.setInitiatedByCustomerId(src.getInitiatedByCustomerId());
        copy.setInitiatedByEmail(src.getInitiatedByEmail());
        copy.setInitiatedByName(src.getInitiatedByName());
        copy.setAmount(src.getAmount());
        copy.setFeeAmount(src.getFeeAmount());
        copy.setFeeRate(src.getFeeRate());
        copy.setTotalDebited(src.getTotalDebited());
        copy.setBalanceBefore(src.getBalanceBefore());
        copy.setBalanceAfter(src.getBalanceAfter());
        copy.setDescription(src.getDescription());
        copy.setTransactionTime(src.getTransactionTime());
        return copy;
    }
}
