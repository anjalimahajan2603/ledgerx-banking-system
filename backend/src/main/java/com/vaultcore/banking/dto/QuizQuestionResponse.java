package com.vaultcore.banking.dto;

import java.time.LocalDate;
import java.util.List;

public record QuizQuestionResponse(
        String id,
        String prompt,
        List<String> options,
        LocalDate quizDate
) {
}
