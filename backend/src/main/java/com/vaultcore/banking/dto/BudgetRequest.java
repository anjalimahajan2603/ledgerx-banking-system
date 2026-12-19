package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.util.Locale;

public record BudgetRequest(
        @NotNull TransactionCategory category,
        @NotNull @DecimalMin(value = "0.01", message = "monthlyLimit must be at least 0.01")
        @Digits(integer = 17, fraction = 2, message = "monthlyLimit supports at most 2 decimal places") BigDecimal monthlyLimit,
        @Pattern(regexp = "[A-Za-z]{3}", message = "currency must be a 3-letter ISO code") String currency
) {
    public BudgetRequest {
        currency = currency == null || currency.isBlank()
                ? "USD"
                : currency.trim().toUpperCase(Locale.ROOT);
    }
}
