package it.fightersprogram.collection;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import it.fightersprogram.identity.UserRegistered;
import lombok.RequiredArgsConstructor;

/**
 * Every new player starts with a few random effect cards, so they can fill the effect section of a deck.
 */
@Component
@RequiredArgsConstructor
public class StarterEffectCards {

    private final EffectCollectionService effectCollectionService;

    @EventListener
    public void grantStarterEffects(UserRegistered event) {
        effectCollectionService.grantStarterEffects(event.userId());
    }
}
