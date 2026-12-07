package it.fightersprogram.engine;

import java.util.List;

/**
 * One round of a turn. Only the round that ends a turn can carry health damage and replacements.
 *
 * @param healthDamage   health lost by the player whose card was the only one knocked out; zero otherwise
 * @param replacementOne card drawn by player one after this round, or {@code null}
 * @param replacementTwo card drawn by player two after this round, or {@code null}
 * @param effects        what effect cards did in this round, in the order it happened
 */
public record TurnLog(
        int turnNumber,
        int roundNumber,
        FighterLog fighterOne,
        FighterLog fighterTwo,
        RoundOutcome outcome,
        int healthDamage,
        int healthOneAfter,
        int healthTwoAfter,
        CardRef replacementOne,
        CardRef replacementTwo,
        List<EffectEvent> effects,
        String narration) {

    public TurnLog {
        effects = effects == null ? List.of() : List.copyOf(effects);
    }

    public TurnLog(int turnNumber, int roundNumber, FighterLog fighterOne, FighterLog fighterTwo,
            RoundOutcome outcome, int healthDamage, int healthOneAfter, int healthTwoAfter, CardRef replacementOne,
            CardRef replacementTwo, String narration) {
        this(turnNumber, roundNumber, fighterOne, fighterTwo, outcome, healthDamage, healthOneAfter, healthTwoAfter,
                replacementOne, replacementTwo, List.of(), narration);
    }

    TurnLog withNarration(String text) {
        return new TurnLog(turnNumber, roundNumber, fighterOne, fighterTwo, outcome, healthDamage, healthOneAfter,
                healthTwoAfter, replacementOne, replacementTwo, effects, text);
    }
}
