package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.BudgetRequest;
import com.vaultcore.banking.dto.BudgetResponse;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.BudgetService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public List<BudgetResponse> listBudgets(@AuthenticationPrincipal AuthUser principal,
                                            @RequestParam(required = false) String month,
                                            @RequestParam(required = false) String currency) {
        return budgetService.listBudgets(principal, month, currency);
    }

    @PostMapping
    public ResponseEntity<BudgetResponse> createBudget(@AuthenticationPrincipal AuthUser principal,
                                                       @Valid @RequestBody BudgetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(budgetService.createBudget(principal, request));
    }

    @PutMapping("/{budgetId}")
    public BudgetResponse updateBudget(@AuthenticationPrincipal AuthUser principal,
                                       @PathVariable UUID budgetId,
                                       @Valid @RequestBody BudgetRequest request) {
        return budgetService.updateBudget(budgetId, principal, request);
    }

    @DeleteMapping("/{budgetId}")
    public ResponseEntity<Void> deleteBudget(@AuthenticationPrincipal AuthUser principal,
                                             @PathVariable UUID budgetId) {
        budgetService.deleteBudget(budgetId, principal);
        return ResponseEntity.noContent().build();
    }
}
