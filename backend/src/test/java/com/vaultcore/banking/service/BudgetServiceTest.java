package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Budget;
import com.vaultcore.banking.domain.Role;
import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.dto.BudgetRequest;
import com.vaultcore.banking.dto.BudgetResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.repository.BudgetRepository;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BudgetServiceTest {

    private BudgetRepository budgetRepository;
    private UserRepository userRepository;
    private PersonalFinanceService personalFinanceService;
    private AuditService auditService;
    private BudgetService service;
    private AuthUser principal;

    @BeforeEach
    void setUp() {
        budgetRepository = mock(BudgetRepository.class);
        userRepository = mock(UserRepository.class);
        personalFinanceService = mock(PersonalFinanceService.class);
        auditService = mock(AuditService.class);
        service = new BudgetService(budgetRepository, userRepository, personalFinanceService, auditService);
        principal = new AuthUser(UUID.randomUUID(), "planner@example.com", "hash", Role.CUSTOMER);
    }

    @Test
    void listBudgetsReportsSpendingAgainstLimit() {
        Budget budget = new Budget();
        ReflectionTestUtils.setField(budget, "id", UUID.randomUUID());
        budget.setCategory(TransactionCategory.FOOD);
        budget.setMonthlyLimit(new BigDecimal("500.00"));
        budget.setCurrency("USD");

        when(personalFinanceService.resolveMonth("2026-12")).thenReturn(YearMonth.of(2026, 12));
        when(budgetRepository.findByUserIdAndCurrencyOrderByCategoryAsc(principal.id(), "USD"))
                .thenReturn(List.of(budget));
        when(personalFinanceService.calculateMonthlyFlow(principal.id(), YearMonth.of(2026, 12), "USD"))
                .thenReturn(new PersonalFinanceService.MonthlyFlow(
                        new BigDecimal("2000.00"),
                        new BigDecimal("600.00"),
                        Map.of(TransactionCategory.FOOD, new BigDecimal("600.00"))));

        List<BudgetResponse> responses = service.listBudgets(principal, "2026-12", "usd");

        assertThat(responses).hasSize(1);
        BudgetResponse response = responses.get(0);
        assertThat(response.spent()).isEqualByComparingTo("600.00");
        assertThat(response.remaining()).isEqualByComparingTo("-100.00");
        assertThat(response.percentUsed()).isEqualByComparingTo("120.0");
        assertThat(response.overBudget()).isTrue();
    }

    @Test
    void incomeCategoryCannotHaveBudget() {
        assertThatThrownBy(() -> service.createBudget(principal,
                new BudgetRequest(TransactionCategory.INCOME, new BigDecimal("100.00"), "USD")))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(budgetRepository, userRepository, auditService);
    }

    @Test
    void duplicateBudgetIsRejected() {
        when(budgetRepository.existsByUserIdAndCategoryAndCurrency(
                principal.id(), TransactionCategory.FOOD, "USD")).thenReturn(true);

        assertThatThrownBy(() -> service.createBudget(principal,
                new BudgetRequest(TransactionCategory.FOOD, new BigDecimal("250.00"), "usd")))
                .isInstanceOf(ConflictException.class);
    }
}
