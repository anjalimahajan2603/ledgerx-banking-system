package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.SavingsGoal;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.dto.SavingsGoalRequest;
import com.vaultcore.banking.dto.SavingsGoalResponse;
import com.vaultcore.banking.dto.SavingsPlanResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.NotFoundException;
import com.vaultcore.banking.repository.SavingsGoalRepository;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class SavingsGoalService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final SavingsGoalRepository savingsGoalRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final Clock clock;

    public SavingsGoalService(SavingsGoalRepository savingsGoalRepository,
                              UserRepository userRepository,
                              AuditService auditService,
                              Clock clock) {
        this.savingsGoalRepository = savingsGoalRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<SavingsGoalResponse> listGoals(AuthUser principal) {
        LocalDate today = LocalDate.now(clock);
        return savingsGoalRepository.findByUserIdOrderByTargetDateAsc(principal.id())
                .stream()
                .map(goal -> toResponse(goal, today))
                .toList();
    }

    @Transactional
    public SavingsGoalResponse createGoal(AuthUser principal, SavingsGoalRequest request) {
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new NotFoundException("User not found"));

        SavingsGoal goal = new SavingsGoal();
        goal.setUser(user);
        applyRequest(goal, request);
        SavingsGoal saved = savingsGoalRepository.saveAndFlush(goal);
        auditService.record(principal.email(), "SAVINGS_GOAL_CREATED", "SavingsGoal", saved.getId().toString(),
                saved.getTitle() + " target=" + saved.getTargetAmount() + " " + saved.getCurrency());
        return toResponse(saved, LocalDate.now(clock));
    }

    @Transactional
    public SavingsGoalResponse updateGoal(UUID goalId, AuthUser principal, SavingsGoalRequest request) {
        SavingsGoal goal = savingsGoalRepository.findByIdAndUserId(goalId, principal.id())
                .orElseThrow(() -> new NotFoundException("Savings goal not found"));
        applyRequest(goal, request);
        SavingsGoal saved = savingsGoalRepository.saveAndFlush(goal);
        auditService.record(principal.email(), "SAVINGS_GOAL_UPDATED", "SavingsGoal", saved.getId().toString(),
                saved.getTitle() + " current=" + saved.getCurrentAmount() + "/" + saved.getTargetAmount()
                        + " " + saved.getCurrency());
        return toResponse(saved, LocalDate.now(clock));
    }

    @Transactional
    public void deleteGoal(UUID goalId, AuthUser principal) {
        SavingsGoal goal = savingsGoalRepository.findByIdAndUserId(goalId, principal.id())
                .orElseThrow(() -> new NotFoundException("Savings goal not found"));
        savingsGoalRepository.delete(goal);
        auditService.record(principal.email(), "SAVINGS_GOAL_DELETED", "SavingsGoal", goalId.toString(),
                goal.getTitle());
    }

    public SavingsPlanResponse calculatePlan(BigDecimal targetAmount, BigDecimal currentAmount, LocalDate targetDate) {
        return calculatePlan(targetAmount, currentAmount, targetDate, LocalDate.now(clock));
    }

    private static void applyRequest(SavingsGoal goal, SavingsGoalRequest request) {
        goal.setTitle(request.title().trim());
        goal.setTargetAmount(request.targetAmount().setScale(2, RoundingMode.HALF_UP));
        goal.setCurrentAmount(request.currentAmount().setScale(2, RoundingMode.HALF_UP));
        goal.setCurrency(request.currency());
        goal.setTargetDate(request.targetDate());
    }

    private static SavingsGoalResponse toResponse(SavingsGoal goal, LocalDate today) {
        BigDecimal target = goal.getTargetAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal current = goal.getCurrentAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal progressPercent = target.signum() > 0
                ? current.multiply(HUNDRED).divide(target, 1, RoundingMode.HALF_UP)
                .min(BigDecimal.valueOf(100))
                : ZERO;
        SavingsPlanResponse plan = calculatePlan(target, current, goal.getTargetDate(), today);
        return new SavingsGoalResponse(
                goal.getId(),
                goal.getTitle(),
                target,
                current,
                goal.getCurrency(),
                goal.getTargetDate(),
                progressPercent,
                plan,
                goal.getCreatedAt(),
                goal.getUpdatedAt());
    }

    private static SavingsPlanResponse calculatePlan(BigDecimal targetAmount,
                                                     BigDecimal currentAmount,
                                                     LocalDate targetDate,
                                                     LocalDate today) {
        if (targetAmount == null || targetAmount.signum() <= 0) {
            throw new BadRequestException("targetAmount must be greater than 0");
        }
        BigDecimal target = targetAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal current = currentAmount == null
                ? ZERO
                : currentAmount.setScale(2, RoundingMode.HALF_UP);
        if (current.signum() < 0) {
            throw new BadRequestException("currentAmount must not be negative");
        }
        if (targetDate == null) {
            throw new BadRequestException("targetDate is required");
        }

        BigDecimal remaining = target.subtract(current).max(ZERO).setScale(2, RoundingMode.HALF_UP);
        if (remaining.signum() == 0) {
            return new SavingsPlanResponse(ZERO, 0, ZERO, targetDate.isBefore(today));
        }
        if (targetDate.isBefore(today)) {
            return new SavingsPlanResponse(remaining, 0, remaining, true);
        }

        long months = Math.max(1, ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(targetDate)));
        BigDecimal monthlyRequired = remaining.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
        return new SavingsPlanResponse(remaining, months, monthlyRequired, false);
    }
}
