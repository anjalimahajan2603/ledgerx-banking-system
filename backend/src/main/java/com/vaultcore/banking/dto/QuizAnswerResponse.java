package com.vaultcore.banking.dto;

public record QuizAnswerResponse(
        boolean correct,
        int correctOptionIndex,
        String explanation,
        int xpEarned,
        UserProgressResponse progress
) {
}
