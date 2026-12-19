package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record TransferRequest(
        @NotNull UUID sourceAccountId,
        @NotNull UUID destinationAccountId,
        @NotNull @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @Digits(integer = 17, fraction = 2, message = "amount supports at most 2 decimal places") BigDecimal amount,
        @Size(max = 255) String description,
        TransactionCategory category,
        boolean recurring
) {
    public TransferRequest {
        if (category == null) {
            category = TransactionCategory.UNCATEGORIZED;
        }
    }
}
