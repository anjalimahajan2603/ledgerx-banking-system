package com.ledgerx.banking.web;

import com.ledgerx.banking.dto.TransactionResponse;
import com.ledgerx.banking.security.AuthUser;
import com.ledgerx.banking.service.AccountService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
}
