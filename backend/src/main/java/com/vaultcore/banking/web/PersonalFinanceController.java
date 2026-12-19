package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.PersonalFinanceDashboardResponse;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.PersonalFinanceService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/personal-finance")
public class PersonalFinanceController {

    private final PersonalFinanceService personalFinanceService;

    public PersonalFinanceController(PersonalFinanceService personalFinanceService) {
        this.personalFinanceService = personalFinanceService;
    }

    @GetMapping("/dashboard")
    public PersonalFinanceDashboardResponse dashboard(@AuthenticationPrincipal AuthUser principal,
                                                       @RequestParam(required = false) String month,
                                                       @RequestParam(defaultValue = "USD") String currency) {
        return personalFinanceService.dashboard(principal, month, currency);
    }
}
