package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;
import com.vaultcore.banking.domain.TransactionStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record TransferResponse(
        UUID transactionId,
        String reference,
        TransactionStatus status,
        BigDecimal amount,
        String currency,
        UUID sourceAccountId,
        BigDecimal sourceBalanceAfter,
        UUID destinationAccountId,
        String idempotencyKey,
        TransactionCategory category,
        boolean recurring,
        boolean replayed,
        List<FraudAlertResponse> alerts
) {
}
