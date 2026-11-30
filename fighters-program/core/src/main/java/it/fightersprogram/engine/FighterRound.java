package it.fightersprogram.engine;

import java.util.List;

/**
 * One fighter's side of a round.
 *
 * @param hits               hits thrown by its strike: more than one for a combo, zero if it was knocked out first
 * @param reflectedDamage    damage it sent back to the attacker with Punish
 * @param directHealthDamage damage it dealt straight to the opposing player's health with Final Move
 * @param usedEffects        one-shot effects its strike used up
 */
public record FighterRound(
        FighterCard card,
        boolean hasFactionAdvantage,
        int effectiveAttack,
        int damageDealt,
        int defenseBefore,
        int defenseAfter,
        boolean struckFirst,
        boolean dodged,
        boolean criticalHit,
        int hits,
        int reflectedDamage,
        int directHealthDamage,
        List<EffectType> usedEffects) {

    public FighterRound {
        usedEffects = List.copyOf(usedEffects);
    }

    public FighterRound(FighterCard card, boolean hasFactionAdvantage, int effectiveAttack, int damageDealt,
            int defenseBefore, int defenseAfter, boolean struckFirst, boolean dodged, boolean criticalHit) {
        this(card, hasFactionAdvantage, effectiveAttack, damageDealt, defenseBefore, defenseAfter, struckFirst, dodged,
                criticalHit, 1, 0, 0, List.of());
    }

    public FighterRound(FighterCard card, boolean hasFactionAdvantage, int effectiveAttack, int damageDealt,
            int defenseBefore, int defenseAfter) {
        this(card, hasFactionAdvantage, effectiveAttack, damageDealt, defenseBefore, defenseAfter, false, false, false);
    }

    public boolean isKnockedOut() {
        return defenseAfter == 0;
    }
}
