package com.vaultcore.banking.dto;

import java.math.BigDecimal;

public record SavingsPlanResponse(
        BigDecimal remainingAmount,
        long monthsRemaining,
        BigDecimal monthlyRequired,
        boolean overdue
) {
}
