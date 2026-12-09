package it.fightersprogram.collection.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import it.fightersprogram.catalog.EffectCardView;
import it.fightersprogram.collection.EffectCollectionService;
import it.fightersprogram.identity.CurrentUser;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@Tag(name = "Collection")
public class EffectCollectionController {

    private final EffectCollectionService effectCollectionService;

    @GetMapping("/api/me/effect-cards")
    @Operation(summary = "Effect cards owned by the current user, by code")
    public List<EffectCardView> owned(@AuthenticationPrincipal Jwt token) {
        return effectCollectionService.ownedEffects(CurrentUser.id(token));
    }
}
