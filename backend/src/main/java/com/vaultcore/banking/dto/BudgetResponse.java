package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BudgetResponse(
        UUID id,
        TransactionCategory category,
        BigDecimal monthlyLimit,
        String currency,
        BigDecimal spent,
        BigDecimal remaining,
        BigDecimal percentUsed,
        boolean overBudget,
        Instant createdAt,
        Instant updatedAt
) {
}
