package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.SavingsGoalRequest;
import com.vaultcore.banking.dto.SavingsGoalResponse;
import com.vaultcore.banking.dto.SavingsPlanResponse;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.SavingsGoalService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/savings-goals")
public class SavingsGoalController {

    private final SavingsGoalService savingsGoalService;

    public SavingsGoalController(SavingsGoalService savingsGoalService) {
        this.savingsGoalService = savingsGoalService;
    }

    @GetMapping
    public List<SavingsGoalResponse> listGoals(@AuthenticationPrincipal AuthUser principal) {
        return savingsGoalService.listGoals(principal);
    }

    @GetMapping("/calculator")
    public SavingsPlanResponse calculatePlan(@RequestParam BigDecimal targetAmount,
                                             @RequestParam(defaultValue = "0.00") BigDecimal currentAmount,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate targetDate) {
        return savingsGoalService.calculatePlan(targetAmount, currentAmount, targetDate);
    }

    @PostMapping
    public ResponseEntity<SavingsGoalResponse> createGoal(@AuthenticationPrincipal AuthUser principal,
                                                          @Valid @RequestBody SavingsGoalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(savingsGoalService.createGoal(principal, request));
    }

    @PutMapping("/{goalId}")
    public SavingsGoalResponse updateGoal(@AuthenticationPrincipal AuthUser principal,
                                         @PathVariable UUID goalId,
                                         @Valid @RequestBody SavingsGoalRequest request) {
        return savingsGoalService.updateGoal(goalId, principal, request);
    }

    @DeleteMapping("/{goalId}")
    public ResponseEntity<Void> deleteGoal(@AuthenticationPrincipal AuthUser principal,
                                           @PathVariable UUID goalId) {
        savingsGoalService.deleteGoal(goalId, principal);
        return ResponseEntity.noContent().build();
    }
}
