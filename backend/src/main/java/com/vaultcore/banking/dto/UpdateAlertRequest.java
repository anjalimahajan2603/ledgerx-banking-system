package com.vaultcore.banking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateAlertRequest(
        @NotBlank
        @Pattern(regexp = "OPEN|REVIEWED|DISMISSED", message = "status must be OPEN, REVIEWED or DISMISSED")
        String status
) {
}
