package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Account;
import com.vaultcore.banking.domain.AccountType;
import com.vaultcore.banking.domain.FraudAlert;
import com.vaultcore.banking.domain.FraudSeverity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FraudDetectionServiceTest {

    private FraudDetectionService service;

    @BeforeEach
    void setUp() {
        service = new FraudDetectionService(
                new BigDecimal("10000.00"),
                5,
                24,
                new BigDecimal("5000.00"));
    }

    @Test
    void smallTransferFromEstablishedAccountRaisesNoAlerts() {
        Account account = accountOpenedHoursAgo(72);

        List<FraudAlert> alerts = service.evaluate(account, new BigDecimal("250.00"), 0);

        assertThat(alerts).isEmpty();
    }

    @Test
    void amountAtOrAboveLargeThresholdIsFlaggedHigh() {
        Account account = accountOpenedHoursAgo(72);

        List<FraudAlert> alerts = service.evaluate(account, new BigDecimal("10000.00"), 0);

        assertThat(alerts).extracting(FraudAlert::getRuleCode).containsExactly("LARGE_AMOUNT");
        assertThat(alerts).extracting(FraudAlert::getSeverity).containsExactly(FraudSeverity.HIGH);
    }

    @Test
    void velocityRuleTriggersAtConfiguredThreshold() {
        Account account = accountOpenedHoursAgo(72);

        List<FraudAlert> belowThreshold = service.evaluate(account, new BigDecimal("100.00"), 4);
        List<FraudAlert> atThreshold = service.evaluate(account, new BigDecimal("100.00"), 5);

        assertThat(belowThreshold).isEmpty();
        assertThat(atThreshold).extracting(FraudAlert::getRuleCode).containsExactly("HIGH_VELOCITY");
        assertThat(atThreshold).extracting(FraudAlert::getSeverity).containsExactly(FraudSeverity.MEDIUM);
    }

    @Test
    void newAccountSendingLargeAmountTriggersBothLargeAndNewAccountRules() {
        Account account = accountOpenedHoursAgo(2);

        List<FraudAlert> alerts = service.evaluate(account, new BigDecimal("12000.00"), 0);

        assertThat(alerts).extracting(FraudAlert::getRuleCode)
                .containsExactly("LARGE_AMOUNT", "NEW_ACCOUNT_LARGE_TRANSFER");
        assertThat(alerts).allMatch(alert -> alert.getSeverity() == FraudSeverity.HIGH);
    }

    private Account accountOpenedHoursAgo(long hours) {
        Account account = new Account();
        account.setAccountType(AccountType.CHECKING);
        account.setCurrency("USD");
        account.setName("Test Account");
        account.setCreatedAt(Instant.now().minus(hours, ChronoUnit.HOURS));
        return account;
    }
}
