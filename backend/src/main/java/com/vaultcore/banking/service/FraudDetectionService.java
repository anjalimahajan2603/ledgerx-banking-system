package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.FraudAlert;
import com.vaultcore.banking.domain.FraudSeverity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based fraud screening applied to outgoing transfers before they are
 * posted. Triggered rules produce alerts for the admin dashboard; HIGH severity
 * alerts mark the transaction as FLAGGED for manual review.
 */
@Service
public class FraudDetectionService {

    private final BigDecimal largeAmountThreshold;
    private final int velocityMaxTransfers;
    private final int newAccountAgeHours;
    private final BigDecimal newAccountLargeThreshold;

    public FraudDetectionService(@Value("${app.fraud.large-amount-threshold}") BigDecimal largeAmountThreshold,
                                 @Value("${app.fraud.velocity-max-transfers}") int velocityMaxTransfers,
                                 @Value("${app.fraud.new-account-age-hours}") int newAccountAgeHours,
                                 @Value("${app.fraud.new-account-large-threshold}") BigDecimal newAccountLargeThreshold) {
        this.largeAmountThreshold = largeAmountThreshold;
        this.velocityMaxTransfers = velocityMaxTransfers;
        this.newAccountAgeHours = newAccountAgeHours;
        this.newAccountLargeThreshold = newAccountLargeThreshold;
    }

    public List<FraudAlert> evaluate(Account sourceAccount, BigDecimal amount, long recentOutgoingCount) {
        List<FraudAlert> alerts = new ArrayList<>();
        String currency = sourceAccount.getCurrency();

        if (amount.compareTo(largeAmountThreshold) >= 0) {
            alerts.add(new FraudAlert(
                    "LARGE_AMOUNT",
                    FraudSeverity.HIGH,
                    "Transfer of " + amount + " " + currency + " meets or exceeds the large-amount threshold of " + largeAmountThreshold));
        }

        if (recentOutgoingCount >= velocityMaxTransfers) {
            alerts.add(new FraudAlert(
                    "HIGH_VELOCITY",
                    FraudSeverity.MEDIUM,
                    "Source account already made " + recentOutgoingCount + " outgoing transfers within the velocity window"));
        }

        Instant newAccountCutoff = Instant.now().minus(newAccountAgeHours, ChronoUnit.HOURS);
        if (sourceAccount.getCreatedAt() != null
                && sourceAccount.getCreatedAt().isAfter(newAccountCutoff)
                && amount.compareTo(newAccountLargeThreshold) >= 0) {
            alerts.add(new FraudAlert(
                    "NEW_ACCOUNT_LARGE_TRANSFER",
                    FraudSeverity.HIGH,
                    "Account opened less than " + newAccountAgeHours + "h ago is sending " + amount + " " + currency));
        }

        return alerts;
    }
}
