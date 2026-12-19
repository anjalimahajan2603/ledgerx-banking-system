package com.vaultcore.banking.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

public record SavingsGoalRequest(
        @NotBlank @Size(max = 120) String title,
        @NotNull @DecimalMin(value = "0.01", message = "targetAmount must be at least 0.01")
        @Digits(integer = 17, fraction = 2, message = "targetAmount supports at most 2 decimal places") BigDecimal targetAmount,
        @DecimalMin(value = "0.00", message = "currentAmount must not be negative")
        @Digits(integer = 17, fraction = 2, message = "currentAmount supports at most 2 decimal places") BigDecimal currentAmount,
        @Pattern(regexp = "[A-Za-z]{3}", message = "currency must be a 3-letter ISO code") String currency,
        @NotNull LocalDate targetDate
) {
    public SavingsGoalRequest {
        title = title == null ? null : title.trim();
        if (currentAmount == null) {
            currentAmount = BigDecimal.ZERO.setScale(2);
        }
        currency = currency == null || currency.isBlank()
                ? "USD"
                : currency.trim().toUpperCase(Locale.ROOT);
    }
}
