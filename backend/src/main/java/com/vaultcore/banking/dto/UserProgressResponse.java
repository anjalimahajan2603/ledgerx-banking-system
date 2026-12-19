package com.vaultcore.banking.dto;

import java.time.LocalDate;

public record UserProgressResponse(
        int xp,
        int level,
        int streakDays,
        LocalDate lastQuizDate,
        boolean quizCompletedToday,
        int xpIntoLevel,
        int xpForNextLevel,
        int levelProgressPercent
) {
}
