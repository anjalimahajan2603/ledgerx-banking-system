package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;
import jakarta.validation.constraints.NotNull;

public record UpdateTransactionRequest(
        @NotNull TransactionCategory category,
        @NotNull Boolean recurring
) {
}
