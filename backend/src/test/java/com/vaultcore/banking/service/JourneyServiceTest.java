package com.vaultcore.banking.service;

import com.vaultcore.banking.domain.Role;
import com.vaultcore.banking.domain.User;
import com.vaultcore.banking.domain.UserProgress;
import com.vaultcore.banking.dto.JourneyOverviewResponse;
import com.vaultcore.banking.dto.QuizAnswerRequest;
import com.vaultcore.banking.dto.QuizAnswerResponse;
import com.vaultcore.banking.exception.ConflictException;
import com.vaultcore.banking.repository.UserProgressRepository;
import com.vaultcore.banking.repository.UserRepository;
import com.vaultcore.banking.security.AuthUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JourneyServiceTest {

    private UserProgressRepository progressRepository;
    private UserRepository userRepository;
    private AuditService auditService;
    private DailyQuizBank quizBank;
    private JourneyService service;
    private AuthUser principal;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        progressRepository = mock(UserProgressRepository.class);
        userRepository = mock(UserRepository.class);
        auditService = mock(AuditService.class);
        quizBank = new DailyQuizBank();
        Clock clock = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC);
        today = LocalDate.of(2026, 12, 20);
        service = new JourneyService(progressRepository, userRepository, quizBank, auditService, clock);
        principal = new AuthUser(UUID.randomUUID(), "learner@example.com", "hash", Role.CUSTOMER);
    }

    @Test
    void firstCorrectAnswerAwardsXpAndStartsStreak() {
        UserProgress progress = progress(0, 1, 0, null);
        DailyQuizBank.QuizQuestion question = quizBank.getDailyQuestion(today);
        when(progressRepository.findByUserIdForUpdate(principal.id())).thenReturn(Optional.of(progress));
        when(progressRepository.saveAndFlush(any(UserProgress.class))).thenAnswer(inv -> inv.getArgument(0));

        QuizAnswerResponse response = service.answerQuiz(principal,
                new QuizAnswerRequest(question.id(), question.correctOptionIndex()));

        assertThat(response.correct()).isTrue();
        assertThat(response.xpEarned()).isEqualTo(10);
        assertThat(response.progress().xp()).isEqualTo(10);
        assertThat(response.progress().level()).isEqualTo(1);
        assertThat(response.progress().streakDays()).isEqualTo(1);
        assertThat(response.progress().quizCompletedToday()).isTrue();
    }

    @Test
    void consecutiveCorrectDayLevelsUpAndExtendsStreak() {
        UserProgress progress = progress(90, 1, 2, today.minusDays(1));
        DailyQuizBank.QuizQuestion question = quizBank.getDailyQuestion(today);
        when(progressRepository.findByUserIdForUpdate(principal.id())).thenReturn(Optional.of(progress));
        when(progressRepository.saveAndFlush(any(UserProgress.class))).thenAnswer(inv -> inv.getArgument(0));

        QuizAnswerResponse response = service.answerQuiz(principal,
                new QuizAnswerRequest(question.id(), question.correctOptionIndex()));

        assertThat(response.progress().xp()).isEqualTo(100);
        assertThat(response.progress().level()).isEqualTo(2);
        assertThat(response.progress().streakDays()).isEqualTo(3);
        assertThat(response.progress().xpIntoLevel()).isZero();
    }

    @Test
    void wrongAnswerResetsStreakButUsesDailyAttempt() {
        UserProgress progress = progress(50, 1, 4, today.minusDays(1));
        DailyQuizBank.QuizQuestion question = quizBank.getDailyQuestion(today);
        int wrongIndex = (question.correctOptionIndex() + 1) % question.options().size();
        when(progressRepository.findByUserIdForUpdate(principal.id())).thenReturn(Optional.of(progress));
        when(progressRepository.saveAndFlush(any(UserProgress.class))).thenAnswer(inv -> inv.getArgument(0));

        QuizAnswerResponse response = service.answerQuiz(principal,
                new QuizAnswerRequest(question.id(), wrongIndex));

        assertThat(response.correct()).isFalse();
        assertThat(response.xpEarned()).isZero();
        assertThat(response.progress().xp()).isEqualTo(50);
        assertThat(response.progress().streakDays()).isZero();
        assertThat(response.progress().lastQuizDate()).isEqualTo(today);
    }

    @Test
    void missedDayStartsNewStreak() {
        UserProgress progress = progress(20, 1, 5, today.minusDays(2));
        DailyQuizBank.QuizQuestion question = quizBank.getDailyQuestion(today);
        when(progressRepository.findByUserIdForUpdate(principal.id())).thenReturn(Optional.of(progress));
        when(progressRepository.saveAndFlush(any(UserProgress.class))).thenAnswer(inv -> inv.getArgument(0));

        QuizAnswerResponse response = service.answerQuiz(principal,
                new QuizAnswerRequest(question.id(), question.correctOptionIndex()));

        assertThat(response.progress().streakDays()).isEqualTo(1);
    }

    @Test
    void sameDaySecondAttemptIsRejected() {
        UserProgress progress = progress(10, 1, 1, today);
        DailyQuizBank.QuizQuestion question = quizBank.getDailyQuestion(today);
        when(progressRepository.findByUserIdForUpdate(principal.id())).thenReturn(Optional.of(progress));

        assertThatThrownBy(() -> service.answerQuiz(principal,
                new QuizAnswerRequest(question.id(), question.correctOptionIndex())))
                .isInstanceOf(ConflictException.class);
        verify(progressRepository, never()).saveAndFlush(any());
    }

    @Test
    void overviewCreatesProgressAndReturnsQuestionWithoutAnswer() {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", principal.id());
        when(progressRepository.findByUserId(principal.id())).thenReturn(Optional.empty());
        when(userRepository.findById(principal.id())).thenReturn(Optional.of(user));
        when(progressRepository.saveAndFlush(any(UserProgress.class))).thenAnswer(inv -> {
            UserProgress saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        JourneyOverviewResponse response = service.overview(principal);

        assertThat(response.progress().xp()).isZero();
        assertThat(response.progress().level()).isEqualTo(1);
        assertThat(response.todayQuiz().id()).isEqualTo(quizBank.getDailyQuestion(today).id());
        assertThat(response.todayQuiz().options())
                .containsExactlyElementsOf(quizBank.getDailyQuestion(today).options());
    }

    private UserProgress progress(int xp, int level, int streakDays, LocalDate lastQuizDate) {
        UserProgress progress = new UserProgress();
        ReflectionTestUtils.setField(progress, "id", UUID.randomUUID());
        progress.setXp(xp);
        progress.setLevel(level);
        progress.setStreakDays(streakDays);
        progress.setLastQuizDate(lastQuizDate);
        return progress;
    }
}
