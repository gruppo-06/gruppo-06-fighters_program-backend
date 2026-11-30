package it.fightersprogram.matches.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import it.fightersprogram.identity.CurrentUser;
import it.fightersprogram.matches.FriendProfile;
import it.fightersprogram.matches.FriendProfileService;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@Tag(name = "Friends")
public class FriendProfileController {

    private final FriendProfileService friendProfileService;

    @GetMapping("/api/me/friends/{nickname}/profile")
    @Operation(summary = "A friend's match record, your head-to-head, their latest matches and their decks")
    public FriendProfile profile(@AuthenticationPrincipal Jwt token, @PathVariable String nickname) {
        return friendProfileService.profile(CurrentUser.id(token), nickname);
    }
}
