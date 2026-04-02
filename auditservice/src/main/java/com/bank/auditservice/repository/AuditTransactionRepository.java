package com.bank.auditservice.repository;

import com.bank.auditservice.entity.AuditTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuditTransactionRepository extends JpaRepository<AuditTransaction, UUID> {

    // Customer: fetch own transactions for a specific account within date range
    @Query("SELECT a FROM AuditTransaction a " +
           "WHERE a.accountNumber = :accountNumber " +
           "AND a.customerId = :customerId " +
           "AND a.transactionTime BETWEEN :from AND :to " +
           "ORDER BY a.transactionTime DESC")
    List<AuditTransaction> findByAccountAndCustomerAndDateRange(
            @Param("accountNumber") String accountNumber,
            @Param("customerId") String customerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    // Compliance/Admin: fetch ALL transactions for ANY account in date range
    @Query("SELECT a FROM AuditTransaction a " +
           "WHERE a.accountNumber = :accountNumber " +
           "AND a.transactionTime BETWEEN :from AND :to " +
           "ORDER BY a.transactionTime DESC")
    List<AuditTransaction> findByAccountAndDateRange(
            @Param("accountNumber") String accountNumber,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    // Compliance/Admin: all transactions by a customer across all accounts
    @Query("SELECT a FROM AuditTransaction a " +
           "WHERE a.customerId = :customerId " +
           "AND a.transactionTime BETWEEN :from AND :to " +
           "ORDER BY a.transactionTime DESC")
    List<AuditTransaction> findByCustomerAndDateRange(
            @Param("customerId") String customerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    // Check if a transaction ref already exists (deduplication)
    boolean existsByTransactionRef(String transactionRef);

    Optional<AuditTransaction> findByTransactionRef(String transactionRef);
}
