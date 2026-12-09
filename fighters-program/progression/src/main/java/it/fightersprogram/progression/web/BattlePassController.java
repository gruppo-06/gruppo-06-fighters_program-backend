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
import it.fightersprogram.progression.BattlePassService;
import it.fightersprogram.progression.BattlePassView;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/me/battle-pass")
@RequiredArgsConstructor
@Tag(name = "Battle pass")
public class BattlePassController {

    private final BattlePassService battlePassService;

    @GetMapping
    @Operation(summary = "The running season with your XP, level and every level's reward and claim state")
    public BattlePassView battlePass(@AuthenticationPrincipal Jwt token) {
        return battlePassService.view(CurrentUser.id(token));
    }

    @PostMapping("/levels/{level}/claim")
    @Operation(summary = "Claim the reward of a reached battle pass level and return the updated battle pass")
    public BattlePassView claim(@AuthenticationPrincipal Jwt token, @PathVariable int level) {
        return battlePassService.claim(CurrentUser.id(token), level);
    }
}
