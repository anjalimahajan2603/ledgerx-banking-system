package com.vaultcore.banking.dto;

public record JourneyOverviewResponse(
        UserProgressResponse progress,
        QuizQuestionResponse todayQuiz
) {
}
