package it.fightersprogram.engine;

import java.util.List;

/**
 * One card's side of a round.
 *
 * @param deckPosition       zero-based position in the shuffled deck; tells apart copies of the same card
 * @param hits               hits thrown: more than one for a combo, zero if knocked out before striking
 * @param reflectedDamage    damage sent back to the attacker with Punish
 * @param directHealthDamage damage dealt straight to the opposing player's health with Final Move
 * @param activeEffects      codes of the effect cards active on it when the round started
 */
public record FighterLog(
        int deckPosition,
        String cardCode,
        String cardName,
        Faction faction,
        boolean hasFactionAdvantage,
        int printedAttack,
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
        List<String> activeEffects) {

    public FighterLog {
        activeEffects = activeEffects == null ? List.of() : List.copyOf(activeEffects);
    }

    public FighterLog(int deckPosition, String cardCode, String cardName, Faction faction, boolean hasFactionAdvantage,
            int printedAttack, int effectiveAttack, int damageDealt, int defenseBefore, int defenseAfter,
            boolean struckFirst, boolean dodged, boolean criticalHit) {
        this(deckPosition, cardCode, cardName, faction, hasFactionAdvantage, printedAttack, effectiveAttack, damageDealt,
                defenseBefore, defenseAfter, struckFirst, dodged, criticalHit, 1, 0, 0, List.of());
    }

    public FighterLog(int deckPosition, String cardCode, String cardName, Faction faction, boolean hasFactionAdvantage,
            int printedAttack, int effectiveAttack, int damageDealt, int defenseBefore, int defenseAfter) {
        this(deckPosition, cardCode, cardName, faction, hasFactionAdvantage, printedAttack, effectiveAttack, damageDealt,
                defenseBefore, defenseAfter, false, false, false);
    }
}
