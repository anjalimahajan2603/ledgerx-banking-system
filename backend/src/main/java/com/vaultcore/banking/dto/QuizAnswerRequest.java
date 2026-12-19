package com.vaultcore.banking.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record QuizAnswerRequest(
        @NotBlank String questionId,
        @NotNull @Min(0) Integer selectedOptionIndex
) {
}
