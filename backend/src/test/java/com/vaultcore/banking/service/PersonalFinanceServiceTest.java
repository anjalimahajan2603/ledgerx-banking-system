package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.EntryDirection;
import com.vaultcore.banking.domain.LedgerEntry;
import com.vaultcore.banking.domain.LedgerTransaction;
import com.vaultcore.banking.domain.Role;
import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.dto.PersonalFinanceDashboardResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.repository.AccountRepository;
import com.vaultcore.banking.repository.LedgerEntryRepository;
import com.vaultcore.banking.repository.LedgerTransactionRepository;
import com.vaultcore.banking.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PersonalFinanceServiceTest {

    private AccountRepository accountRepository;
    private LedgerEntryRepository ledgerEntryRepository;
    private LedgerTransactionRepository ledgerTransactionRepository;
    private PersonalFinanceService service;
    private AuthUser principal;
    private UUID userId;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        ledgerEntryRepository = mock(LedgerEntryRepository.class);
        ledgerTransactionRepository = mock(LedgerTransactionRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC);
        service = new PersonalFinanceService(accountRepository, ledgerEntryRepository,
                ledgerTransactionRepository, clock);
        userId = UUID.randomUUID();
        principal = new AuthUser(userId, "planner@example.com", "hash", Role.CUSTOMER);
    }

    @Test
    void dashboardClassifiesNetFlowsAndIgnoresInternalTransfers() {
        User user = user(userId);
        Account checking = account(user, "USD");
        Account savings = account(user, "USD");
        Account eurAccount = account(user, "EUR");
        User other = user(UUID.randomUUID());
        Account otherUsd = account(other, "USD");
        Account otherEur = account(other, "EUR");

        LedgerTransaction internal = transaction(TransactionCategory.OTHER,
                posting(checking, EntryDirection.DEBIT, "100.00", "USD"),
                posting(savings, EntryDirection.CREDIT, "100.00", "USD"));
        LedgerTransaction food = transaction(TransactionCategory.FOOD,
                posting(checking, EntryDirection.DEBIT, "50.00", "USD"),
                posting(otherUsd, EntryDirection.CREDIT, "50.00", "USD"));
        LedgerTransaction income = transaction(TransactionCategory.INCOME,
                posting(otherUsd, EntryDirection.DEBIT, "500.00", "USD"),
                posting(checking, EntryDirection.CREDIT, "500.00", "USD"));
        LedgerTransaction eurBills = transaction(TransactionCategory.BILLS,
                posting(eurAccount, EntryDirection.DEBIT, "30.00", "EUR"),
                posting(otherEur, EntryDirection.CREDIT, "30.00", "EUR"));

        when(accountRepository.findByUserIdOrderByCreatedAtAsc(userId))
                .thenReturn(List.of(checking, savings, eurAccount));
        when(ledgerEntryRepository.sumBalance(checking.getId(), EntryDirection.CREDIT))
                .thenReturn(new BigDecimal("450.00"));
        when(ledgerEntryRepository.sumBalance(savings.getId(), EntryDirection.CREDIT))
                .thenReturn(new BigDecimal("100.00"));
        when(ledgerTransactionRepository.findForUserBetween(eq(userId), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(internal, food, income, eurBills));

        PersonalFinanceDashboardResponse response = service.dashboard(principal, "2026-12", "USD");

        assertThat(response.totalBalance()).isEqualByComparingTo("550.00");
        assertThat(response.totalIncome()).isEqualByComparingTo("500.00");
        assertThat(response.totalExpenses()).isEqualByComparingTo("50.00");
        assertThat(response.netSavings()).isEqualByComparingTo("450.00");
        assertThat(response.spendingBreakdown()).hasSize(1);
        assertThat(response.spendingBreakdown().get(0).category()).isEqualTo(TransactionCategory.FOOD);
        assertThat(response.spendingBreakdown().get(0).amount()).isEqualByComparingTo("50.00");
        assertThat(response.spendingBreakdown().get(0).percentage()).isEqualByComparingTo("100.0");
    }

    @Test
    void invalidMonthIsRejected() {
        assertThatThrownBy(() -> service.resolveMonth("2026/12"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void monthlyFlowExcludesOtherCurrencies() {
        User user = user(userId);
        Account usdAccount = account(user, "USD");
        Account eurAccount = account(user, "EUR");
        User other = user(UUID.randomUUID());
        Account otherUsd = account(other, "USD");
        Account otherEur = account(other, "EUR");

        LedgerTransaction usdExpense = transaction(TransactionCategory.FOOD,
                posting(usdAccount, EntryDirection.DEBIT, "20.00", "USD"),
                posting(otherUsd, EntryDirection.CREDIT, "20.00", "USD"));
        LedgerTransaction eurExpense = transaction(TransactionCategory.BILLS,
                posting(eurAccount, EntryDirection.DEBIT, "15.00", "EUR"),
                posting(otherEur, EntryDirection.CREDIT, "15.00", "EUR"));

        when(ledgerTransactionRepository.findForUserBetween(eq(userId), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(usdExpense, eurExpense));

        PersonalFinanceService.MonthlyFlow flow = service.calculateMonthlyFlow(userId, YearMonth.of(2026, 12), "USD");

        assertThat(flow.income()).isEqualByComparingTo("0.00");
        assertThat(flow.expenses()).isEqualByComparingTo("20.00");
        assertThat(flow.expensesByCategory()).containsOnlyKeys(TransactionCategory.FOOD);
    }

    private static User user(UUID id) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Account account(User user, String currency) {
        Account account = new Account();
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
        account.setUser(user);
        account.setCurrency(currency);
        return account;
    }

    private static LedgerTransaction transaction(TransactionCategory category, Entry... postings) {
        LedgerTransaction transaction = new LedgerTransaction();
        transaction.setCategory(category);
        for (Entry posting : postings) {
            transaction.addEntry(new LedgerEntry(
                    posting.account(),
                    posting.direction(),
                    new BigDecimal(posting.amount()),
                    posting.currency()));
        }
        return transaction;
    }

    private static Entry posting(Account account, EntryDirection direction, String amount, String currency) {
        return new Entry(account, direction, amount, currency);
    }

    private record Entry(Account account, EntryDirection direction, String amount, String currency) {
    }
}
