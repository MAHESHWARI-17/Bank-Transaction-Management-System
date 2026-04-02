package com.bank.accountidentityservice.service;

import com.bank.accountidentityservice.dto.request.ComplianceOfficerLoginRequest;
import com.bank.accountidentityservice.dto.request.ComplianceOfficerRegisterRequest;
import com.bank.accountidentityservice.dto.request.AccountActionRequest;
import com.bank.accountidentityservice.dto.response.AccountResponse;
import com.bank.accountidentityservice.dto.response.ComplianceLoginResponse;
import com.bank.accountidentityservice.dto.response.ComplianceOfficerResponse;
import com.bank.accountidentityservice.dto.response.UserProfileResponse;
import com.bank.accountidentityservice.entity.Account;
import com.bank.accountidentityservice.entity.ComplianceOfficer;
import com.bank.accountidentityservice.entity.RefreshToken;
import com.bank.accountidentityservice.entity.User;
import com.bank.accountidentityservice.exception.CustomExceptions.*;
import com.bank.accountidentityservice.repository.AccountRepository;
import com.bank.accountidentityservice.repository.ComplianceOfficerRepository;
import com.bank.accountidentityservice.repository.RefreshTokenRepository;
import com.bank.accountidentityservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ComplianceService {

    private final ComplianceOfficerRepository complianceOfficerRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthService authService;

    // ── Compliance officer self-registration (pending approval) ───
    @Transactional
    public ComplianceOfficerResponse register(ComplianceOfficerRegisterRequest request) {
        if (complianceOfficerRepository.existsByEmail(request.getEmail())) {
            throw new UserAlreadyExistsException(
                    "A compliance officer with this email already exists.");
        }

        ComplianceOfficer officer = ComplianceOfficer.builder()
                .officerId(null)   // assigned only after approval
                .fullName(request.getFullName())
                .dob(request.getDob())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .status(ComplianceOfficer.OfficerStatus.PENDING)
                .build();

        complianceOfficerRepository.save(officer);

        log.info("Compliance officer registration submitted: {}", request.getEmail());

        return ComplianceOfficerResponse.from(officer);
    }

    // ── Login (only APPROVED officers) ───────────────────────────
    //@Transactional
    // ── Login (only APPROVED officers) ───────────────────────────
    public ComplianceLoginResponse login(ComplianceOfficerLoginRequest request) {
        ComplianceOfficer officer = complianceOfficerRepository
                .findByOfficerId(request.getOfficerId())
                .orElseThrow(() -> new InvalidCredentialsException(
                        "Invalid officer ID or password."));

        if (officer.getStatus() == ComplianceOfficer.OfficerStatus.PENDING) {
            throw new AccountLockedOrDisabledException(
                    "Your registration is pending admin approval.");
        }
        if (officer.getStatus() == ComplianceOfficer.OfficerStatus.REJECTED) {
            throw new AccountLockedOrDisabledException(
                    "Your registration was rejected. Reason: " +
                            (officer.getRejectionReason() != null ? officer.getRejectionReason() : "N/A"));
        }
        if (officer.getStatus() == ComplianceOfficer.OfficerStatus.SUSPENDED) {
            throw new AccountLockedOrDisabledException(
                    "Your account has been suspended. Please contact admin.");
        }

        if (!passwordEncoder.matches(request.getPassword(), officer.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid officer ID or password.");
        }

        String accessToken = jwtService.generateAccessToken(
                officer.getOfficerId(), List.of("COMPLIANCE"));

        log.info("Compliance officer logged in: {}", officer.getOfficerId());

        return ComplianceLoginResponse.builder()
                .officerId(officer.getOfficerId())
                .fullName(officer.getFullName())
                .email(officer.getEmail())
                .role("COMPLIANCE")
                .accessToken(accessToken)
                .refreshToken("")
                .accessTokenExpiresInMs(jwtService.getAccessTokenExpiryMs())
                .build();
    }


    // ── Freeze an account ─────────────────────────────────────────
    @Transactional
    public AccountResponse freezeAccount(AccountActionRequest request) {
        Account account = accountRepository.findByAccountNumber(request.getAccountNumber())
                .orElseThrow(() -> new AccountNotFoundException(
                        "Account not found: " + request.getAccountNumber()));

        if (account.getStatus() == Account.AccountStatus.FROZEN) {
            throw new IllegalStateException("Account is already frozen.");
        }

        account.setStatus(Account.AccountStatus.FROZEN);
        accountRepository.save(account);

        log.info("Account frozen by compliance: {}", request.getAccountNumber());
        return authService.mapAccount(account);
    }

    // ── Lock a user account ───────────────────────────────────────
    @Transactional
    public UserProfileResponse lockUser(String customerId) {
        User user = userRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new UserNotFoundException(
                        "User not found: " + customerId));

        user.setStatus(User.UserStatus.LOCKED);
        userRepository.save(user);

        log.info("User locked by compliance: {}", customerId);

        List<Account> accounts = accountRepository.findByCustomerId(customerId);
        return authService.buildProfileResponse(user, accounts);
    }

    // ── Unlock a user account ─────────────────────────────────────
    @Transactional
    public UserProfileResponse unlockUser(String customerId) {
        User user = userRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new UserNotFoundException(
                        "User not found: " + customerId));

        if (user.getStatus() != User.UserStatus.LOCKED) {
            throw new IllegalStateException("User account is not currently locked.");
        }

        user.setStatus(User.UserStatus.ACTIVE);
        userRepository.save(user);

        log.info("User unlocked by compliance: {}", customerId);

        List<Account> accounts = accountRepository.findByCustomerId(customerId);
        return authService.buildProfileResponse(user, accounts);
    }

    // ── Unfreeze an account ───────────────────────────────────────
    @Transactional
    public AccountResponse unfreezeAccount(AccountActionRequest request) {
        Account account = accountRepository.findByAccountNumber(request.getAccountNumber())
                .orElseThrow(() -> new AccountNotFoundException(
                        "Account not found: " + request.getAccountNumber()));

        if (account.getStatus() != Account.AccountStatus.FROZEN) {
            throw new IllegalStateException("Account is not currently frozen.");
        }

        account.setStatus(Account.AccountStatus.ACTIVE);
        accountRepository.save(account);

        log.info("Account unfrozen by compliance: {}", request.getAccountNumber());
        return authService.mapAccount(account);
    }

    // ── View any user's profile ───────────────────────────────────
    public UserProfileResponse getUserProfile(String customerId) {
        User user = userRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new UserNotFoundException(
                        "User not found: " + customerId));
        List<Account> accounts = accountRepository.findByCustomerId(customerId);
        return authService.buildProfileResponse(user, accounts);
    }

    // ── List all users ────────────────────────────────────────────
    public List<UserProfileResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(user -> {
                    List<Account> accounts = accountRepository.findByCustomerId(user.getCustomerId());
                    return authService.buildProfileResponse(user, accounts);
                })
                .collect(Collectors.toList());
    }
}
