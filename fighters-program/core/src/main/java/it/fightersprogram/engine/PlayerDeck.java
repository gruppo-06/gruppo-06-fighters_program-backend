package it.fightersprogram.engine;

import java.util.List;

/**
 * The cards a player brings to a match: fighters, plus the effect cards shuffled among them.
 */
public record PlayerDeck(List<FighterCard> fighters, List<EffectCard> effects) {

    public PlayerDeck {
        fighters = List.copyOf(fighters);
        effects = List.copyOf(effects);
    }

    public static PlayerDeck fightersOnly(List<FighterCard> fighters) {
        return new PlayerDeck(fighters, List.of());
    }
}
