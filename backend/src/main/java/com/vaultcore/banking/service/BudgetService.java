package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Budget;
import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.dto.BudgetRequest;
import com.vaultcore.banking.dto.BudgetResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.exception.NotFoundException;
import com.vaultcore.banking.repository.BudgetRepository;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class BudgetService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final BudgetRepository budgetRepository;
    private final UserRepository userRepository;
    private final PersonalFinanceService personalFinanceService;
    private final AuditService auditService;

    public BudgetService(BudgetRepository budgetRepository,
                         UserRepository userRepository,
                         PersonalFinanceService personalFinanceService,
                         AuditService auditService) {
        this.budgetRepository = budgetRepository;
        this.userRepository = userRepository;
        this.personalFinanceService = personalFinanceService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<BudgetResponse> listBudgets(AuthUser principal, String month, String currency) {
        YearMonth resolvedMonth = personalFinanceService.resolveMonth(month);
        List<Budget> budgets;
        if (currency == null || currency.isBlank()) {
            budgets = budgetRepository.findByUserIdOrderByCategoryAscCurrencyAsc(principal.id());
        } else {
            String resolvedCurrency = normalizeCurrency(currency);
            budgets = budgetRepository.findByUserIdAndCurrencyOrderByCategoryAsc(principal.id(), resolvedCurrency);
        }

        Map<String, PersonalFinanceService.MonthlyFlow> flows = new HashMap<>();
        return budgets.stream()
                .map(budget -> toResponse(budget, flowFor(principal.id(), resolvedMonth, budget.getCurrency(), flows)))
                .toList();
    }

    @Transactional
    public BudgetResponse createBudget(AuthUser principal, BudgetRequest request) {
        validateCategory(request.category());
        String currency = normalizeCurrency(request.currency());
        if (budgetRepository.existsByUserIdAndCategoryAndCurrency(principal.id(), request.category(), currency)) {
            throw new ConflictException("A budget already exists for this category and currency");
        }
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new NotFoundException("User not found"));

        Budget budget = new Budget();
        budget.setUser(user);
        budget.setCategory(request.category());
        budget.setMonthlyLimit(request.monthlyLimit().setScale(2, RoundingMode.HALF_UP));
        budget.setCurrency(currency);
        Budget saved = budgetRepository.saveAndFlush(budget);
        auditService.record(principal.email(), "BUDGET_CREATED", "Budget", saved.getId().toString(),
                saved.getCategory() + " limit=" + saved.getMonthlyLimit() + " " + saved.getCurrency());
        return toResponse(saved, currentFlow(principal.id(), saved.getCurrency()));
    }

    @Transactional
    public BudgetResponse updateBudget(UUID budgetId, AuthUser principal, BudgetRequest request) {
        validateCategory(request.category());
        String currency = normalizeCurrency(request.currency());
        Budget budget = budgetRepository.findByIdAndUserId(budgetId, principal.id())
                .orElseThrow(() -> new NotFoundException("Budget not found"));

        budgetRepository.findByUserIdAndCategoryAndCurrency(principal.id(), request.category(), currency)
                .filter(existing -> !existing.getId().equals(budgetId))
                .ifPresent(existing -> {
                    throw new ConflictException("A budget already exists for this category and currency");
                });

        budget.setCategory(request.category());
        budget.setMonthlyLimit(request.monthlyLimit().setScale(2, RoundingMode.HALF_UP));
        budget.setCurrency(currency);
        Budget saved = budgetRepository.saveAndFlush(budget);
        auditService.record(principal.email(), "BUDGET_UPDATED", "Budget", saved.getId().toString(),
                saved.getCategory() + " limit=" + saved.getMonthlyLimit() + " " + saved.getCurrency());
        return toResponse(saved, currentFlow(principal.id(), saved.getCurrency()));
    }

    @Transactional
    public void deleteBudget(UUID budgetId, AuthUser principal) {
        Budget budget = budgetRepository.findByIdAndUserId(budgetId, principal.id())
                .orElseThrow(() -> new NotFoundException("Budget not found"));
        budgetRepository.delete(budget);
        auditService.record(principal.email(), "BUDGET_DELETED", "Budget", budgetId.toString(),
                budget.getCategory() + " " + budget.getCurrency());
    }

    private PersonalFinanceService.MonthlyFlow currentFlow(UUID userId, String currency) {
        return personalFinanceService.calculateMonthlyFlow(userId, personalFinanceService.currentMonth(), currency);
    }

    private PersonalFinanceService.MonthlyFlow flowFor(UUID userId,
                                                      YearMonth month,
                                                      String currency,
                                                      Map<String, PersonalFinanceService.MonthlyFlow> cache) {
        return cache.computeIfAbsent(currency,
                key -> personalFinanceService.calculateMonthlyFlow(userId, month, key));
    }

    private static BudgetResponse toResponse(Budget budget, PersonalFinanceService.MonthlyFlow flow) {
        BigDecimal monthlyLimit = budget.getMonthlyLimit().setScale(2, RoundingMode.HALF_UP);
        BigDecimal spent = flow.expensesByCategory()
                .getOrDefault(budget.getCategory(), ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal remaining = monthlyLimit.subtract(spent).setScale(2, RoundingMode.HALF_UP);
        BigDecimal percentUsed = monthlyLimit.signum() > 0
                ? spent.multiply(HUNDRED).divide(monthlyLimit, 1, RoundingMode.HALF_UP)
                : ZERO;
        return new BudgetResponse(
                budget.getId(),
                budget.getCategory(),
                monthlyLimit,
                budget.getCurrency(),
                spent,
                remaining,
                percentUsed,
                spent.compareTo(monthlyLimit) > 0,
                budget.getCreatedAt(),
                budget.getUpdatedAt());
    }

    private static void validateCategory(TransactionCategory category) {
        if (category == TransactionCategory.INCOME) {
            throw new BadRequestException("Budgets can only be created for expense categories");
        }
    }

    private static String normalizeCurrency(String currency) {
        String value = currency == null || currency.isBlank()
                ? "USD"
                : currency.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z]{3}")) {
            throw new BadRequestException("currency must be a 3-letter ISO code");
        }
        return value;
    }
}
