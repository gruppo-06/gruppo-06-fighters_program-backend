package it.fightersprogram.engine;

import java.util.List;
import java.util.Objects;

/**
 * A fighter on the field.
 *
 * @param effects      effect cards played on it that are still active
 * @param roundsInPlay rounds it has already fought since it entered
 */
public record FighterInPlay(FighterCard card, int remainingDefense, List<EffectCard> effects, int roundsInPlay) {

    public FighterInPlay {
        Objects.requireNonNull(card, "card");
        if (remainingDefense < 0) {
            throw new IllegalArgumentException(
                    "Remaining defense of " + card.code() + " must not be negative, got " + remainingDefense);
        }
        effects = List.copyOf(effects);
    }

    public FighterInPlay(FighterCard card, int remainingDefense) {
        this(card, remainingDefense, List.of(), 0);
    }

    public static FighterInPlay enter(FighterCard card) {
        return new FighterInPlay(card, card.defense());
    }

    public static FighterInPlay enter(FighterCard card, List<EffectCard> effects) {
        return new FighterInPlay(card, card.defense(), effects, 0);
    }

    public boolean has(EffectType type) {
        return effectOf(type) != null;
    }

    public EffectCard effectOf(EffectType type) {
        return effects.stream().filter(effect -> effect.type() == type).findFirst().orElse(null);
    }
}
