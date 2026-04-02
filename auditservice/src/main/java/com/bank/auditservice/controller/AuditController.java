package com.bank.auditservice.controller;

import com.bank.auditservice.dto.request.AuditEventRequest;
import com.bank.auditservice.dto.response.ApiResponse;
import com.bank.auditservice.dto.response.AuditTransactionResponse;
import com.bank.auditservice.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    // ── POST /api/v1/audit/events ─────────────────────────────────
    // Internal endpoint — called by transaction-service with X-Internal-API-Key header.
    // NOT exposed through the API gateway to public clients.
    @PostMapping("/api/v1/audit/events")
    public ResponseEntity<ApiResponse<Void>> receiveEvent(
            @RequestBody AuditEventRequest request) {
        auditService.recordEvent(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Audit event recorded."));
    }

    // ── GET /audit/my-transactions ────────────────────────────────
    // Customer views own transactions for a specific account within a date range.
    // ?accountNumber=SB100000000001&from=2026-01-29&to=2026-02-15
    @GetMapping("/audit/my-transactions")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<List<AuditTransactionResponse>>> getMyTransactions(
            @AuthenticationPrincipal String customerId,
            @RequestParam String accountNumber,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        List<AuditTransactionResponse> result =
                auditService.getForCustomer(customerId, accountNumber, from, to);

        return ResponseEntity.ok(ApiResponse.success(
                "Transactions fetched from " + from + " to " + to + ".", result));
    }

    // ── GET /audit/summary ────────────────────────────────────────
    // Customer views credit/debit summary for own account in a date range.
    @GetMapping("/audit/summary")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMySummary(
            @AuthenticationPrincipal String customerId,
            @RequestParam String accountNumber,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        Map<String, Object> summary =
                auditService.getSummaryForCustomer(customerId, accountNumber, from, to);

        return ResponseEntity.ok(ApiResponse.success("Audit summary fetched.", summary));
    }

    // ── GET /audit/compliance/transactions ────────────────────────
    // Compliance officer or admin views transactions for ANY account in date range.
    // ?accountNumber=SB100000000001&from=2026-01-29&to=2026-02-15
    @GetMapping("/audit/compliance/transactions")
    @PreAuthorize("hasAnyRole('COMPLIANCE','ADMIN')")
    public ResponseEntity<ApiResponse<List<AuditTransactionResponse>>> getTransactionsForAccount(
            @RequestParam String accountNumber,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        List<AuditTransactionResponse> result =
                auditService.getForAccount(accountNumber, from, to);

        return ResponseEntity.ok(ApiResponse.success(
                "Audit transactions fetched for account " + accountNumber
                + " from " + from + " to " + to + ".", result));
    }

    // ── GET /audit/compliance/summary ─────────────────────────────
    // Compliance officer or admin views credit/debit summary for any account.
    @GetMapping("/audit/compliance/summary")
    @PreAuthorize("hasAnyRole('COMPLIANCE','ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSummaryForAccount(
            @RequestParam String accountNumber,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        Map<String, Object> summary =
                auditService.getSummaryForAccount(accountNumber, from, to);

        return ResponseEntity.ok(ApiResponse.success(
                "Audit summary fetched for account " + accountNumber + ".", summary));
    }

    // ── GET /audit/compliance/user/{customerId} ───────────────────
    // Compliance officer or admin views ALL transactions by a customer across all accounts.
    @GetMapping("/audit/compliance/user/{customerId}")
    @PreAuthorize("hasAnyRole('COMPLIANCE','ADMIN')")
    public ResponseEntity<ApiResponse<List<AuditTransactionResponse>>> getTransactionsForCustomer(
            @PathVariable String customerId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        List<AuditTransactionResponse> result =
                auditService.getForCustomerAllAccounts(customerId, from, to);

        return ResponseEntity.ok(ApiResponse.success(
                "All audit transactions for customer " + customerId
                + " from " + from + " to " + to + ".", result));
    }
}
