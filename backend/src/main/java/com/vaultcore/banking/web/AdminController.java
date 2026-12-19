package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.AccountResponse;
import com.vaultcore.banking.dto.AuditLogResponse;
import com.vaultcore.banking.dto.FraudAlertResponse;
import com.vaultcore.banking.dto.FundAccountRequest;
import com.vaultcore.banking.dto.UpdateAlertRequest;
import com.vaultcore.banking.dto.UserResponse;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/audit-logs")
    public List<AuditLogResponse> auditLogs(@RequestParam(defaultValue = "100") int limit) {
        return adminService.auditLogs(limit);
    }

    @GetMapping("/fraud-alerts")
    public List<FraudAlertResponse> fraudAlerts() {
        return adminService.fraudAlerts();
    }

    @PatchMapping("/fraud-alerts/{alertId}")
    public FraudAlertResponse updateAlert(@PathVariable UUID alertId,
                                          @Valid @RequestBody UpdateAlertRequest request,
                                          @AuthenticationPrincipal AuthUser principal) {
        return adminService.updateAlert(alertId, request, principal);
    }

    @GetMapping("/users")
    public List<UserResponse> users() {
        return adminService.users();
    }

    @GetMapping("/accounts")
    public List<AccountResponse> accounts() {
        return adminService.accounts();
    }

    @PostMapping("/accounts/{accountId}/fund")
    public AccountResponse fundAccount(@PathVariable UUID accountId,
                                       @Valid @RequestBody FundAccountRequest request,
                                       @AuthenticationPrincipal AuthUser principal) {
        return adminService.fundAccount(accountId, request, principal);
    }
}
