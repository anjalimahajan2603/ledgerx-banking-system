package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.TransactionCategory;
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
        TransactionCategory category,
        boolean recurring,
        String description,
        Instant createdAt,
        boolean editable,
        List<EntryResponse> entries
) {
}
