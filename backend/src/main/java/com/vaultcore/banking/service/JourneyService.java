package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.domain.UserProgress;
import com.vaultcore.banking.dto.JourneyOverviewResponse;
import com.vaultcore.banking.dto.QuizAnswerRequest;
import com.vaultcore.banking.dto.QuizAnswerResponse;
import com.vaultcore.banking.dto.QuizQuestionResponse;
import com.vaultcore.banking.dto.UserProgressResponse;
import com.vaultcore.banking.exception.BadRequestException;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.exception.NotFoundException;
import com.vaultcore.banking.repository.UserProgressRepository;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class JourneyService {

    private static final int XP_PER_CORRECT = 10;
    private static final int XP_PER_LEVEL = 100;

    private final UserProgressRepository userProgressRepository;
    private final UserRepository userRepository;
    private final DailyQuizBank dailyQuizBank;
    private final AuditService auditService;
    private final Clock clock;

    public JourneyService(UserProgressRepository userProgressRepository,
                          UserRepository userRepository,
                          DailyQuizBank dailyQuizBank,
                          AuditService auditService,
                          Clock clock) {
        this.userProgressRepository = userProgressRepository;
        this.userRepository = userRepository;
        this.dailyQuizBank = dailyQuizBank;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public JourneyOverviewResponse overview(AuthUser principal) {
        LocalDate today = LocalDate.now(clock);
        UserProgress progress = userProgressRepository.findByUserId(principal.id())
                .orElseGet(() -> createProgress(principal.id()));
        DailyQuizBank.QuizQuestion question = dailyQuizBank.getDailyQuestion(today);
        return new JourneyOverviewResponse(toProgressResponse(progress, today), toQuestionResponse(question, today));
    }

    @Transactional
    public QuizAnswerResponse answerQuiz(AuthUser principal, QuizAnswerRequest request) {
        LocalDate today = LocalDate.now(clock);
        UserProgress progress = userProgressRepository.findByUserIdForUpdate(principal.id())
                .orElseGet(() -> createProgress(principal.id()));

        if (today.equals(progress.getLastQuizDate())) {
            throw new ConflictException("Today's quiz has already been answered");
        }

        DailyQuizBank.QuizQuestion question = dailyQuizBank.getDailyQuestion(today);
        if (!question.id().equals(request.questionId())) {
            throw new BadRequestException("This question is not today's quiz");
        }
        if (request.selectedOptionIndex() == null
                || request.selectedOptionIndex() < 0
                || request.selectedOptionIndex() >= question.options().size()) {
            throw new BadRequestException("selectedOptionIndex is out of range");
        }

        boolean correct = request.selectedOptionIndex() == question.correctOptionIndex();
        int xpEarned = 0;
        if (correct) {
            progress.setXp(progress.getXp() + XP_PER_CORRECT);
            progress.setLevel(1 + (progress.getXp() / XP_PER_LEVEL));
            boolean consecutiveDay = progress.getLastQuizDate() != null
                    && progress.getLastQuizDate().equals(today.minusDays(1));
            progress.setStreakDays(consecutiveDay ? progress.getStreakDays() + 1 : 1);
            xpEarned = XP_PER_CORRECT;
        } else {
            progress.setStreakDays(0);
        }
        progress.setLastQuizDate(today);
        UserProgress saved = userProgressRepository.saveAndFlush(progress);

        auditService.record(principal.email(), "QUIZ_ANSWERED", "UserProgress", saved.getId().toString(),
                "question=" + question.id() + " correct=" + correct + " xpEarned=" + xpEarned);

        return new QuizAnswerResponse(
                correct,
                question.correctOptionIndex(),
                question.explanation(),
                xpEarned,
                toProgressResponse(saved, today));
    }

    private UserProgress createProgress(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
        UserProgress progress = new UserProgress();
        progress.setUser(user);
        progress.setXp(0);
        progress.setLevel(1);
        progress.setStreakDays(0);
        return userProgressRepository.saveAndFlush(progress);
    }

    private static UserProgressResponse toProgressResponse(UserProgress progress, LocalDate today) {
        int xp = progress.getXp();
        int xpIntoLevel = xp % XP_PER_LEVEL;
        int percent = (int) Math.round((xpIntoLevel * 100.0) / XP_PER_LEVEL);
        return new UserProgressResponse(
                xp,
                progress.getLevel(),
                progress.getStreakDays(),
                progress.getLastQuizDate(),
                today.equals(progress.getLastQuizDate()),
                xpIntoLevel,
                XP_PER_LEVEL,
                percent);
    }

    private static QuizQuestionResponse toQuestionResponse(DailyQuizBank.QuizQuestion question, LocalDate today) {
        return new QuizQuestionResponse(
                question.id(),
                question.prompt(),
                List.copyOf(question.options()),
                today);
    }
}
