package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.EntryDirection;
import com.vaultcore.banking.domain.LedgerEntry;
import com.vaultcore.banking.domain.LedgerTransaction;
import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.dto.PersonalFinanceDashboardResponse;
import com.vaultcore.banking.dto.PersonalFinanceDashboardResponse.SpendingItem;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.repository.AccountRepository;
import com.vaultcore.banking.repository.LedgerEntryRepository;
import com.vaultcore.banking.repository.LedgerTransactionRepository;
import com.vaultcore.banking.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class PersonalFinanceService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerTransactionRepository ledgerTransactionRepository;
    private final Clock clock;

    public PersonalFinanceService(AccountRepository accountRepository,
                                  LedgerEntryRepository ledgerEntryRepository,
                                  LedgerTransactionRepository ledgerTransactionRepository,
                                  Clock clock) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.ledgerTransactionRepository = ledgerTransactionRepository;
        this.clock = clock;
    }

    public YearMonth resolveMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now(clock);
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("month must use YYYY-MM format");
        }
    }

    public YearMonth currentMonth() {
        return YearMonth.now(clock);
    }

    @Transactional(readOnly = true)
    public PersonalFinanceDashboardResponse dashboard(AuthUser principal, String month, String currency) {
        YearMonth resolvedMonth = resolveMonth(month);
        String resolvedCurrency = normalizeCurrency(currency);

        BigDecimal totalBalance = ZERO;
        for (Account account : accountRepository.findByUserIdOrderByCreatedAtAsc(principal.id())) {
            if (resolvedCurrency.equalsIgnoreCase(account.getCurrency())) {
                totalBalance = totalBalance.add(balanceOf(account.getId()));
            }
        }

        MonthlyFlow flow = calculateMonthlyFlow(principal.id(), resolvedMonth, resolvedCurrency);
        BigDecimal income = flow.income().setScale(2, RoundingMode.HALF_UP);
        BigDecimal expenses = flow.expenses().setScale(2, RoundingMode.HALF_UP);

        List<SpendingItem> breakdown = new ArrayList<>();
        for (Map.Entry<TransactionCategory, BigDecimal> entry : flow.expensesByCategory().entrySet()) {
            BigDecimal amount = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            BigDecimal percentage = expenses.signum() > 0
                    ? amount.multiply(HUNDRED).divide(expenses, 1, RoundingMode.HALF_UP)
                    : ZERO;
            breakdown.add(new SpendingItem(entry.getKey(), amount, percentage));
        }
        breakdown.sort(Comparator.comparing(SpendingItem::amount).reversed());

        return new PersonalFinanceDashboardResponse(
                resolvedMonth.toString(),
                resolvedCurrency,
                totalBalance.setScale(2, RoundingMode.HALF_UP),
                income,
                expenses,
                income.subtract(expenses).setScale(2, RoundingMode.HALF_UP),
                List.copyOf(breakdown));
    }

    @Transactional(readOnly = true)
    public MonthlyFlow calculateMonthlyFlow(UUID userId, YearMonth month, String currency) {
        String resolvedCurrency = normalizeCurrency(currency);
        Instant from = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        BigDecimal income = ZERO;
        BigDecimal expenses = ZERO;
        Map<TransactionCategory, BigDecimal> byCategory = new EnumMap<>(TransactionCategory.class);

        for (LedgerTransaction transaction : ledgerTransactionRepository.findForUserBetween(userId, from, to)) {
            BigDecimal net = ZERO;
            for (LedgerEntry entry : transaction.getEntries()) {
                if (!entry.getAccount().getUser().getId().equals(userId)) {
                    continue;
                }
                if (!resolvedCurrency.equalsIgnoreCase(entry.getCurrency())) {
                    continue;
                }
                if (entry.getDirection() == EntryDirection.CREDIT) {
                    net = net.add(entry.getAmount());
                } else {
                    net = net.subtract(entry.getAmount());
                }
            }
            if (net.signum() > 0) {
                income = income.add(net);
            } else if (net.signum() < 0) {
                BigDecimal spent = net.abs();
                expenses = expenses.add(spent);
                TransactionCategory category = transaction.getCategory() == null
                        ? TransactionCategory.UNCATEGORIZED
                        : transaction.getCategory();
                byCategory.merge(category, spent, BigDecimal::add);
            }
        }

        Map<TransactionCategory, BigDecimal> normalized = new EnumMap<>(TransactionCategory.class);
        byCategory.forEach((category, amount) -> normalized.put(category, amount.setScale(2, RoundingMode.HALF_UP)));
        return new MonthlyFlow(
                income.setScale(2, RoundingMode.HALF_UP),
                expenses.setScale(2, RoundingMode.HALF_UP),
                Collections.unmodifiableMap(normalized));
    }

    private BigDecimal balanceOf(UUID accountId) {
        BigDecimal sum = ledgerEntryRepository.sumBalance(accountId, EntryDirection.CREDIT);
        return sum == null ? ZERO : sum.setScale(2, RoundingMode.HALF_UP);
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

    public record MonthlyFlow(
            BigDecimal income,
            BigDecimal expenses,
            Map<TransactionCategory, BigDecimal> expensesByCategory
    ) {
    }
}
