package com.vaultcore.banking.dto;

import com.vaultcore.banking.domain.FraudAlert;
import com.vaultcore.banking.domain.FraudSeverity;

import java.time.Instant;
import java.util.UUID;

public record FraudAlertResponse(
        UUID id,
        String ruleCode,
        FraudSeverity severity,
        String message,
        String status,
        UUID transactionId,
        String transactionReference,
        Instant createdAt
) {
    public static FraudAlertResponse from(FraudAlert alert) {
        return new FraudAlertResponse(
                alert.getId(),
                alert.getRuleCode(),
                alert.getSeverity(),
                alert.getMessage(),
                alert.getStatus(),
                alert.getTransaction() != null && alert.getTransaction().getId() != null
                        ? alert.getTransaction().getId() : null,
                alert.getTransaction() != null && alert.getTransaction().getId() != null
                        ? alert.getTransaction().getReference() : null,
                alert.getCreatedAt()
        );
    }
}
