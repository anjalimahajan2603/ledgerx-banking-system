package com.ledgerx.banking.service;

import com.ledgerx.banking.domain.FraudAlert;
import com.ledgerx.banking.dto.AccountResponse;
import com.ledgerx.banking.dto.AuditLogResponse;
import com.ledgerx.banking.dto.FraudAlertResponse;
import com.ledgerx.banking.dto.FundAccountRequest;
import com.ledgerx.banking.dto.UpdateAlertRequest;
import com.ledgerx.banking.dto.UserResponse;
import com.ledgerx.banking.exception.NotFoundException;
import com.ledgerx.banking.repository.FraudAlertRepository;
import com.ledgerx.banking.repository.UserRepository;
import com.ledgerx.banking.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class AdminService {

    private final AuditService auditService;
    private final FraudAlertRepository fraudAlertRepository;
    private final UserRepository userRepository;
    private final AccountService accountService;

    public AdminService(AuditService auditService,
                        FraudAlertRepository fraudAlertRepository,
                        UserRepository userRepository,
                        AccountService accountService) {
        this.auditService = auditService;
        this.fraudAlertRepository = fraudAlertRepository;
        this.userRepository = userRepository;
        this.accountService = accountService;
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> auditLogs(int limit) {
        return auditService.recent(limit);
    }

    @Transactional(readOnly = true)
    public List<FraudAlertResponse> fraudAlerts() {
        return fraudAlertRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(FraudAlertResponse::from)
                .toList();
    }

    @Transactional
    public FraudAlertResponse updateAlert(UUID alertId, UpdateAlertRequest request, AuthUser admin) {
        FraudAlert alert = fraudAlertRepository.findById(alertId)
                .orElseThrow(() -> new NotFoundException("Fraud alert not found"));
        alert.setStatus(request.status());
        FraudAlert saved = fraudAlertRepository.save(alert);
        auditService.record(admin.email(), "FRAUD_ALERT_UPDATED", "FraudAlert", saved.getId().toString(),
                "rule=" + saved.getRuleCode() + " status=" + saved.getStatus());
        return FraudAlertResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> users() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream().map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> accounts() {
        return accountService.listAllAccounts();
    }

    public AccountResponse fundAccount(UUID accountId, FundAccountRequest request, AuthUser admin) {
        return accountService.fundAccount(accountId, request, admin);
    }
}
