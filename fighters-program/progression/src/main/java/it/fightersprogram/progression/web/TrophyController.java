package it.fightersprogram.progression.web;

import java.util.List;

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
import it.fightersprogram.progression.TrophyService;
import it.fightersprogram.progression.TrophyView;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/me/trophies")
@RequiredArgsConstructor
@Tag(name = "Trophies")
public class TrophyController {

    private final TrophyService trophyService;

    @GetMapping
    @Operation(summary = "Your trophy list with progress, completion and claim state, in catalog order")
    public List<TrophyView> trophies(@AuthenticationPrincipal Jwt token) {
        return trophyService.list(CurrentUser.id(token));
    }

    @PostMapping("/{code}/claim")
    @Operation(summary = "Claim the credit reward of a completed trophy")
    public TrophyView claim(@AuthenticationPrincipal Jwt token, @PathVariable String code) {
        return trophyService.claim(CurrentUser.id(token), code);
    }
}
