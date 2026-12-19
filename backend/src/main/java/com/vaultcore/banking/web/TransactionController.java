package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.TransactionResponse;
import com.vaultcore.banking.dto.UpdateTransactionRequest;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final AccountService accountService;

    public TransactionController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public List<TransactionResponse> listTransactions(@AuthenticationPrincipal AuthUser principal,
                                                      @RequestParam(defaultValue = "50") int limit) {
        return accountService.listUserTransactions(principal, limit);
    }

    @PatchMapping("/{transactionId}")
    public TransactionResponse updateTransaction(@AuthenticationPrincipal AuthUser principal,
                                                 @PathVariable UUID transactionId,
                                                 @Valid @RequestBody UpdateTransactionRequest request) {
        return accountService.updateTransactionMetadata(transactionId, request, principal);
    }
}
