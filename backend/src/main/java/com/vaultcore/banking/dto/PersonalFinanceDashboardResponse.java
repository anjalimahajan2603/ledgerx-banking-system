package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;

import java.math.BigDecimal;
import java.util.List;

public record PersonalFinanceDashboardResponse(
        String month,
        String currency,
        BigDecimal totalBalance,
        BigDecimal totalIncome,
        BigDecimal totalExpenses,
        BigDecimal netSavings,
        List<SpendingItem> spendingBreakdown
) {
    public record SpendingItem(
            TransactionCategory category,
            BigDecimal amount,
            BigDecimal percentage
    ) {
    }
}
