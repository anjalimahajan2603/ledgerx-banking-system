package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionStatus;
import com.vaultcore.banking.domain.TransactionType;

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
