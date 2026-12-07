package it.fightersprogram.progression.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import it.fightersprogram.identity.CurrentUser;
import it.fightersprogram.progression.DailyChallengeService;
import it.fightersprogram.progression.DailyChallengesView;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/me/daily-challenges")
@RequiredArgsConstructor
@Tag(name = "Daily challenges")
public class DailyChallengeController {

    private final DailyChallengeService dailyChallengeService;

    @GetMapping
    @Operation(summary = "Today's daily challenges with progress, completion and claim state")
    public DailyChallengesView today(@AuthenticationPrincipal Jwt token) {
        return dailyChallengeService.today(CurrentUser.id(token));
    }

    @PostMapping("/{code}/claim")
    @Operation(summary = "Claim the credit reward of a completed daily challenge and return the updated list")
    public DailyChallengesView claim(@AuthenticationPrincipal Jwt token, @PathVariable String code) {
        return dailyChallengeService.claim(CurrentUser.id(token), code);
    }
}
