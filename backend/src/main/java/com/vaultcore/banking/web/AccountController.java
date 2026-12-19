package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.AccountResponse;
import com.vaultcore.banking.dto.CreateAccountRequest;
import com.vaultcore.banking.dto.TransactionResponse;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public List<AccountResponse> listAccounts(@AuthenticationPrincipal AuthUser principal) {
        return accountService.listAccounts(principal);
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@AuthenticationPrincipal AuthUser principal,
                                                         @Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accountService.createAccount(principal, request));
    }

    @GetMapping("/{accountId}")
    public AccountResponse getAccount(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID accountId) {
        return accountService.getAccount(accountId, principal);
    }

    @GetMapping("/{accountId}/transactions")
    public List<TransactionResponse> listAccountTransactions(@AuthenticationPrincipal AuthUser principal,
                                                             @PathVariable UUID accountId,
                                                             @RequestParam(defaultValue = "50") int limit) {
        return accountService.listAccountTransactions(accountId, principal, limit);
    }
}
