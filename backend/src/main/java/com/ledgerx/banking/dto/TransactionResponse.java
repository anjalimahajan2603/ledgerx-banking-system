package com.ledgerx.banking.dto;

import com.ledgerx.banking.domain.TransactionStatus;
import com.ledgerx.banking.domain.TransactionType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        String reference,
        TransactionType type,
        TransactionStatus status,
        String description,
        Instant createdAt,
        List<EntryResponse> entries
) {
}
