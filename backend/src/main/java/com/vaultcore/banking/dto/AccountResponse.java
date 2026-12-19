package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.AccountType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        UUID userId,
        String ownerEmail,
        String accountNumber,
        String name,
        AccountType accountType,
        String currency,
        BigDecimal balance,
        boolean active,
        Instant createdAt
) {
}
