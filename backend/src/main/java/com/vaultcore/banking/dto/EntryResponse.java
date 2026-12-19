package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.EntryDirection;

import java.math.BigDecimal;
import java.util.UUID;

public record EntryResponse(
        UUID accountId,
        String accountNumber,
        String accountName,
        EntryDirection direction,
        BigDecimal amount,
        String currency
) {
}
