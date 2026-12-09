package it.fightersprogram.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class EffectStrikeTest {

    private static final BaseRules RULES = new BaseRules(1, 1000, 1, 5, 10);
    private static final int SEEDS = 300;
    private static final int UNBREAKABLE = 1_000_000;

    private static final FighterCard ATTACKER = card("AA01", 100, UNBREAKABLE, 500, 250);
    private static final FighterCard DEFENDER = card("BB01", 100, UNBREAKABLE, 500, 250);

    @Test
    void aHitComboTurnsTheFirstStrikeIntoAFlurryOfHits() {
        assertEquals(3, firstRound(0, effect(EffectType.HIT_COMBO_3), none()).first().hits());
        assertEquals(6, firstRound(0, effect(EffectType.HIT_COMBO_6), none()).first().hits());
        assertEquals(10, firstRound(0, effect(EffectType.HIT_COMBO_10), none()).first().hits());
        assertEquals(1, firstRound(0, none(), none()).first().hits());
    }

    @Test
    void aHitComboIsUsedUpByTheFirstStrike() {
        RoundResult round = firstRound(0, effect(EffectType.HIT_COMBO_3), none());

        assertEquals(List.of(EffectType.HIT_COMBO_3), round.first().usedEffects());
    }

    @Test
    void longerCombosDealMoreDamageOnAverage() {
        double three = averageDamageDealt(effect(EffectType.HIT_COMBO_3));
        double six = averageDamageDealt(effect(EffectType.HIT_COMBO_6));
        double ten = averageDamageDealt(effect(EffectType.HIT_COMBO_10));
        double plain = averageDamageDealt(none());

        assertTrue(plain < three && three < six && six < ten,
                "plain %.0f, 3 hits %.0f, 6 hits %.0f, 10 hits %.0f".formatted(plain, three, six, ten));
    }

    @Test
    void perfectInputMakesOneStrikeACriticalHitThatCannotBeDodged() {
        FighterCard slow = card("AA01", 100, UNBREAKABLE, 0, 0);
        FighterCard elusive = card("BB01", 100, UNBREAKABLE, 1000, 0);
        boolean laterStrikeWasNormal = false;
        for (long seed = 0; seed < SEEDS; seed++) {
            RuleSet.Duel duel = new AdvancedRuleSet(RULES, false).startMatch(seed);
            RoundResult first = duel.resolve(inPlay(slow, effect(EffectType.PERFECT_INPUT)), inPlay(elusive, none()));
            assertTrue(first.first().criticalHit(), "seed " + seed);
            assertFalse(first.second().dodged(), "seed " + seed);
            assertEquals(List.of(EffectType.PERFECT_INPUT), first.first().usedEffects());

            RoundResult second = duel.resolve(inPlay(slow, none()), inPlay(elusive, none()));
            laterStrikeWasNormal |= second.second().dodged() || !second.first().criticalHit();
        }

        assertTrue(laterStrikeWasNormal);
    }

    @Test
    void frameTrapHalvesTheDamageTaken() {
        for (long seed = 0; seed < SEEDS; seed++) {
            int plain = firstRound(seed, none(), none()).first().damageDealt();
            int trapped = firstRound(seed, none(), effect(EffectType.FRAME_TRAP)).first().damageDealt();

            assertEquals(halved(plain), trapped, "seed " + seed);
        }
    }

    @Test
    void punishReflectsPartOfTheDamageTakenToTheAttacker() {
        for (long seed = 0; seed < SEEDS; seed++) {
            RoundResult plain = firstRound(seed, none(), none());
            RoundResult punished = firstRound(seed, none(), effect(EffectType.PUNISH));
            int reflected = (int) Math.round(plain.first().damageDealt() * EffectRules.PUNISH_REFLECTED_SHARE);

            assertEquals(reflected, punished.second().reflectedDamage(), "seed " + seed);
            assertEquals(plain.first().defenseAfter() - reflected, punished.first().defenseAfter(), "seed " + seed);
        }
    }

    @Test
    void superMeterRaisesTheAttackForEveryRoundSpentOnTheField() {
        FighterInPlay charged = new FighterInPlay(ATTACKER, UNBREAKABLE, effect(EffectType.SUPER_METER), 4);
        FighterInPlay fresh = new FighterInPlay(ATTACKER, UNBREAKABLE, effect(EffectType.SUPER_METER), 0);

        RoundResult chargedRound = new AdvancedRuleSet(RULES, false).startMatch(0)
                .resolve(charged, inPlay(DEFENDER, none()));
        RoundResult freshRound = new AdvancedRuleSet(RULES, false).startMatch(0)
                .resolve(fresh, inPlay(DEFENDER, none()));

        int expected = (int) Math.round(100 * (1 + 4 * EffectRules.SUPER_METER_ATTACK_PER_ROUND));
        assertEquals(expected, chargedRound.first().effectiveAttack());
        assertEquals(100, freshRound.first().effectiveAttack());
    }

    @Test
    void superMeterStopsGrowingAtItsCap() {
        FighterInPlay veteran = new FighterInPlay(ATTACKER, UNBREAKABLE, effect(EffectType.SUPER_METER), 1000);

        RoundResult round = new AdvancedRuleSet(RULES, false).startMatch(0).resolve(veteran, inPlay(DEFENDER, none()));

        assertEquals((int) Math.round(100 * (1 + EffectRules.SUPER_METER_MAX_BONUS)), round.first().effectiveAttack());
    }

    @Test
    void finalMoveHitsThePlayerInsteadOfTheCardForHalfTheDamage() {
        for (long seed = 0; seed < SEEDS; seed++) {
            RoundResult plain = firstRound(seed, none(), none());
            RoundResult finalMove = firstRound(seed, effect(EffectType.FINAL_MOVE), none());

            assertEquals(0, finalMove.first().damageDealt(), "seed " + seed);
            assertEquals(UNBREAKABLE, finalMove.second().defenseAfter(), "seed " + seed);
            assertEquals(halved(plain.first().damageDealt()), finalMove.first().directHealthDamage(), "seed " + seed);
        }
    }

    private static double averageDamageDealt(List<EffectCard> attackerEffects) {
        double total = 0;
        for (long seed = 0; seed < SEEDS; seed++) {
            total += firstRound(seed, attackerEffects, none()).first().damageDealt();
        }
        return total / SEEDS;
    }

    private static RoundResult firstRound(long seed, List<EffectCard> attackerEffects,
            List<EffectCard> defenderEffects) {
        return new AdvancedRuleSet(RULES, false).startMatch(seed)
                .resolve(inPlay(ATTACKER, attackerEffects), inPlay(DEFENDER, defenderEffects));
    }

    private static int halved(int damage) {
        return damage == 0 ? 0 : Math.max(1, (int) Math.round(damage * 0.5));
    }

    private static FighterInPlay inPlay(FighterCard card, List<EffectCard> effects) {
        return FighterInPlay.enter(card, effects);
    }

    private static List<EffectCard> effect(EffectType type) {
        return List.of(new EffectCard("EF", type.name(), type));
    }

    private static List<EffectCard> none() {
        return List.of();
    }

    private static FighterCard card(String code, int attack, int defense, int speed, int critical) {
        return new FighterCard(code, "Fighter " + code, Faction.AFRICAN, attack, defense, speed, critical);
    }
}
