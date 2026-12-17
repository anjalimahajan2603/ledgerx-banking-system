package com.ledgerx.banking.dto;

import com.ledgerx.banking.domain.EntryDirection;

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
