package com.vaultcore.banking.web;

import com.vaultcore.banking.dto.JourneyOverviewResponse;
import com.vaultcore.banking.dto.QuizAnswerRequest;
import com.vaultcore.banking.dto.QuizAnswerResponse;
import com.vaultcore.banking.security.AuthUser;
import com.vaultcore.banking.service.JourneyService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/journey")
public class JourneyController {

    private final JourneyService journeyService;

    public JourneyController(JourneyService journeyService) {
        this.journeyService = journeyService;
    }

    @GetMapping("/overview")
    public JourneyOverviewResponse overview(@AuthenticationPrincipal AuthUser principal) {
        return journeyService.overview(principal);
    }

    @PostMapping("/quiz")
    public QuizAnswerResponse answerQuiz(@AuthenticationPrincipal AuthUser principal,
                                         @Valid @RequestBody QuizAnswerRequest request) {
        return journeyService.answerQuiz(principal, request);
    }
}
