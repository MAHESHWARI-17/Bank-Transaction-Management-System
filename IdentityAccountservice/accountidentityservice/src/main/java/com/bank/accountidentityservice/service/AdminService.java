package com.bank.accountidentityservice.service;

import com.bank.accountidentityservice.config.AppConfig;
import com.bank.accountidentityservice.dto.request.AdminLoginRequest;
import com.bank.accountidentityservice.dto.request.ApproveRejectOfficerRequest;
import com.bank.accountidentityservice.dto.response.ComplianceLoginResponse;
import com.bank.accountidentityservice.dto.response.ComplianceOfficerResponse;
import com.bank.accountidentityservice.entity.ComplianceOfficer;
import com.bank.accountidentityservice.exception.CustomExceptions.*;
import com.bank.accountidentityservice.repository.ComplianceOfficerRepository;
import com.bank.accountidentityservice.repository.RefreshTokenRepository;
import com.bank.accountidentityservice.util.OfficerIdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminService {

    private final ComplianceOfficerRepository complianceOfficerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final OfficerIdGenerator officerIdGenerator;
    private final AppConfig appConfig;

    @Value("${app.admin.id}")
    private String adminId;

    @Value("${app.admin.password}")
    private String adminPassword;

    @Value("${app.admin.name:System Administrator}")
    private String adminName;

    // ── Admin Login ───────────────────────────────────────────────
    // Admin is a static credential — no refresh token stored
    // (refresh_tokens has a FK to users table; ADMIN001 is not a user row)
    public ComplianceLoginResponse adminLogin(AdminLoginRequest request) {
        if (!adminId.equals(request.getAdminId())) {
            throw new InvalidCredentialsException("Invalid admin credentials.");
        }
        if (!adminPassword.equals(request.getPassword())) {
            throw new InvalidCredentialsException("Invalid admin credentials.");
        }

        String accessToken = jwtService.generateAccessToken(adminId, List.of("ADMIN"));
        // Admin gets a long-lived access token (7 days) instead of refresh token
        String longLivedToken = jwtService.generateAccessToken(adminId, List.of("ADMIN"));

        log.info("Admin logged in: {}", adminId);

        return ComplianceLoginResponse.builder()
                .officerId(adminId)
                .fullName(adminName)
                .email("admin@securebank.com")
                .role("ADMIN")
                .accessToken(accessToken)
                .refreshToken(longLivedToken)
                .accessTokenExpiresInMs(jwtService.getAccessTokenExpiryMs())
                .build();
    }

    // ── List all pending compliance officer requests ──────────────
    public List<ComplianceOfficerResponse> getPendingRequests() {
        return complianceOfficerRepository
                .findByStatus(ComplianceOfficer.OfficerStatus.PENDING)
                .stream()
                .map(ComplianceOfficerResponse::from)
                .collect(Collectors.toList());
    }

    // ── List all compliance officers (all statuses) ───────────────
    public List<ComplianceOfficerResponse> getAllOfficers() {
        return complianceOfficerRepository.findAll()
                .stream()
                .map(ComplianceOfficerResponse::from)
                .collect(Collectors.toList());
    }

    // ── Approve a compliance officer registration ─────────────────
    @Transactional
    public ComplianceOfficerResponse approveOfficer(String adminCustomerId,
                                                    ApproveRejectOfficerRequest request) {
        ComplianceOfficer officer = complianceOfficerRepository
                .findByEmail(request.getOfficerEmail())
                .orElseThrow(() -> new UserNotFoundException(
                        "No compliance officer found with email: " + request.getOfficerEmail()));

        if (officer.getStatus() != ComplianceOfficer.OfficerStatus.PENDING) {
            throw new IllegalStateException(
                    "This request is already " + officer.getStatus().name().toLowerCase() + ".");
        }

        String officerId = officerIdGenerator.generate();
        officer.setOfficerId(officerId);
        officer.setStatus(ComplianceOfficer.OfficerStatus.APPROVED);
        officer.setApprovedBy(adminCustomerId);
        officer.setApprovedAt(LocalDateTime.now());
        complianceOfficerRepository.save(officer);

        emailService.sendOfficerApprovalEmail(officer.getEmail(), officer.getFullName(), officerId);

        log.info("Compliance officer approved: {} → officerId={}", officer.getEmail(), officerId);

        return ComplianceOfficerResponse.from(officer);
    }

    // ── Reject a compliance officer registration ──────────────────
    @Transactional
    public ComplianceOfficerResponse rejectOfficer(String adminCustomerId,
                                                   ApproveRejectOfficerRequest request) {
        ComplianceOfficer officer = complianceOfficerRepository
                .findByEmail(request.getOfficerEmail())
                .orElseThrow(() -> new UserNotFoundException(
                        "No compliance officer found with email: " + request.getOfficerEmail()));

        if (officer.getStatus() != ComplianceOfficer.OfficerStatus.PENDING) {
            throw new IllegalStateException(
                    "This request is already " + officer.getStatus().name().toLowerCase() + ".");
        }

        officer.setStatus(ComplianceOfficer.OfficerStatus.REJECTED);
        officer.setRejectionReason(request.getRejectionReason());
        officer.setApprovedBy(adminCustomerId);
        complianceOfficerRepository.save(officer);

        emailService.sendOfficerRejectionEmail(
                officer.getEmail(), officer.getFullName(),
                request.getRejectionReason());

        log.info("Compliance officer rejected: {}", officer.getEmail());

        return ComplianceOfficerResponse.from(officer);
    }

    // ── Remove (suspend) a compliance officer ─────────────────────
    @Transactional
    public ComplianceOfficerResponse removeOfficer(String officerId) {
        ComplianceOfficer officer = complianceOfficerRepository.findByOfficerId(officerId)
                .orElseThrow(() -> new UserNotFoundException(
                        "No compliance officer found with ID: " + officerId));

        officer.setStatus(ComplianceOfficer.OfficerStatus.SUSPENDED);
        complianceOfficerRepository.save(officer);

        refreshTokenRepository.revokeAllByCustomerId(officerId);

        log.info("Compliance officer suspended: {}", officerId);
        return ComplianceOfficerResponse.from(officer);
    }

    // ── Reactivate a suspended officer ────────────────────────────
    @Transactional
    public ComplianceOfficerResponse reactivateOfficer(String officerId) {
        ComplianceOfficer officer = complianceOfficerRepository.findByOfficerId(officerId)
                .orElseThrow(() -> new UserNotFoundException(
                        "No compliance officer found with ID: " + officerId));

        if (officer.getStatus() != ComplianceOfficer.OfficerStatus.SUSPENDED) {
            throw new IllegalStateException("Officer is not currently suspended.");
        }

        officer.setStatus(ComplianceOfficer.OfficerStatus.APPROVED);
        complianceOfficerRepository.save(officer);

        log.info("Compliance officer reactivated: {}", officerId);
        return ComplianceOfficerResponse.from(officer);
    }
}