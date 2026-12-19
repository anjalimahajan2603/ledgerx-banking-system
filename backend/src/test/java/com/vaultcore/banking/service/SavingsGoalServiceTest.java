package com.vaultcore.banking.service;

import com.vaultcore.banking.dto.SavingsPlanResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.repository.SavingsGoalRepository;
import com.vaultcore.banking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class SavingsGoalServiceTest {

    private SavingsGoalService service;
    private final LocalDate today = LocalDate.of(2026, 12, 20);

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC);
        service = new SavingsGoalService(
                mock(SavingsGoalRepository.class),
                mock(UserRepository.class),
                mock(AuditService.class),
                clock);
    }

    @Test
    void monthlyPlanDividesRemainingAmountAcrossFutureMonths() {
        SavingsPlanResponse plan = service.calculatePlan(
                new BigDecimal("1200.00"),
                new BigDecimal("0.00"),
                LocalDate.of(2027, 12, 20));

        assertThat(plan.remainingAmount()).isEqualByComparingTo("1200.00");
        assertThat(plan.monthsRemaining()).isEqualTo(12);
        assertThat(plan.monthlyRequired()).isEqualByComparingTo("100.00");
        assertThat(plan.overdue()).isFalse();
    }

    @Test
    void currentMonthTargetUsesOneContributionMonth() {
        SavingsPlanResponse plan = service.calculatePlan(
                new BigDecimal("500.00"),
                new BigDecimal("0.00"),
                LocalDate.of(2026, 12, 31));

        assertThat(plan.monthsRemaining()).isEqualTo(1);
        assertThat(plan.monthlyRequired()).isEqualByComparingTo("500.00");
        assertThat(plan.overdue()).isFalse();
    }

    @Test
    void overdueTargetRequiresFullRemainingAmount() {
        SavingsPlanResponse plan = service.calculatePlan(
                new BigDecimal("800.00"),
                new BigDecimal("200.00"),
                today.minusDays(1));

        assertThat(plan.remainingAmount()).isEqualByComparingTo("600.00");
        assertThat(plan.monthsRemaining()).isZero();
        assertThat(plan.monthlyRequired()).isEqualByComparingTo("600.00");
        assertThat(plan.overdue()).isTrue();
    }

    @Test
    void fullyFundedGoalNeedsNoMonthlyContribution() {
        SavingsPlanResponse plan = service.calculatePlan(
                new BigDecimal("1000.00"),
                new BigDecimal("1200.00"),
                LocalDate.of(2027, 6, 1));

        assertThat(plan.remainingAmount()).isEqualByComparingTo("0.00");
        assertThat(plan.monthsRemaining()).isZero();
        assertThat(plan.monthlyRequired()).isEqualByComparingTo("0.00");
        assertThat(plan.overdue()).isFalse();
    }

    @Test
    void negativeCurrentAmountIsRejected() {
        assertThatThrownBy(() -> service.calculatePlan(
                new BigDecimal("1000.00"),
                new BigDecimal("-1.00"),
                LocalDate.of(2027, 6, 1)))
                .isInstanceOf(BadRequestException.class);
    }
}
