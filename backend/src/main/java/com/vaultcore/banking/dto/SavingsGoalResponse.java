package com.vaultcore.banking.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record SavingsGoalResponse(
        UUID id,
        String title,
        BigDecimal targetAmount,
        BigDecimal currentAmount,
        String currency,
        LocalDate targetDate,
        BigDecimal progressPercent,
        SavingsPlanResponse plan,
        Instant createdAt,
        Instant updatedAt
) {
}
