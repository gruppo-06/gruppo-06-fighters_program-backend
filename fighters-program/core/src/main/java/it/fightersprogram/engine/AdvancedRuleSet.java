package it.fightersprogram.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The advanced game mode: a coin decides who strikes first, speed makes strikes easier to dodge, and every strike can
 * vary in damage or be critical.
 */
public final class AdvancedRuleSet implements RuleSet {

    private static final long INITIATIVE_STREAM = 0x9E3779B97F4A7C15L;
    private static final long DODGE_STREAM = 0xC2B2AE3D27D4EB4FL;
    private static final long VARIANCE_STREAM = 0x165667B19E3779F9L;
    private static final long CRITICAL_STREAM = 0x27D4EB2F165667C5L;

    private static final int PERCENT = 100;
    private static final double MINIMUM_DODGE_CHANCE = 5.0;
    private static final double MAXIMUM_DODGE_CHANCE = 40.0;
    private static final double SPEED_POINTS_PER_DODGE_PERCENT = 15.0;
    private static final double MINIMUM_CRITICAL_CHANCE = 5.0;
    private static final double MAXIMUM_CRITICAL_CHANCE = 40.0;
    private static final double CRITICAL_MULTIPLIER = 2.0;
    private static final EffectRules.Combo SINGLE_STRIKE = new EffectRules.Combo(1, 1.0);

    private final BaseRules rules;
    private final boolean factionBonus;

    public AdvancedRuleSet(BaseRules rules, boolean factionBonus) {
        this.rules = rules;
        this.factionBonus = factionBonus;
    }

    @Override
    public GameMode mode() {
        return GameMode.ADVANCED;
    }

    @Override
    public BaseRules rules() {
        return rules;
    }

    @Override
    public Duel startMatch(long seed) {
        return new AdvancedDuel(rules.factionBonusPercent(), factionBonus,
                new SplittableRandom(seed ^ INITIATIVE_STREAM),
                new SplittableRandom(seed ^ DODGE_STREAM),
                new SplittableRandom(seed ^ VARIANCE_STREAM),
                new SplittableRandom(seed ^ CRITICAL_STREAM));
    }

    public static double dodgeChance(int defenderSpeed, int attackerSpeed) {
        double speedAdvantage = (double) defenderSpeed - attackerSpeed;
        double chance = MINIMUM_DODGE_CHANCE + speedAdvantage / SPEED_POINTS_PER_DODGE_PERCENT;
        return clamp(chance, 0.0, MAXIMUM_DODGE_CHANCE);
    }

    public static double criticalChance(int critical) {
        double chance = MINIMUM_CRITICAL_CHANCE + 0.035 * critical;
        return clamp(chance, MINIMUM_CRITICAL_CHANCE, MAXIMUM_CRITICAL_CHANCE);
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static final class AdvancedDuel implements RuleSet.Duel {

        private final int factionBonusPercent;
        private final boolean factionBonus;
        private final SplittableRandom initiativeRandom;
        private final SplittableRandom dodgeRandom;
        private final SplittableRandom varianceRandom;
        private final SplittableRandom criticalRandom;

        private FighterCard pairingCardOne;
        private FighterCard pairingCardTwo;
        private boolean initiativeCoinDrawn;
        private boolean firstCardInitiates;
        private int lastKnockoutRawDamage;
        private FighterCard lastKnockoutLoser;

        AdvancedDuel(int factionBonusPercent, boolean factionBonus, SplittableRandom initiativeRandom,
                SplittableRandom dodgeRandom, SplittableRandom varianceRandom, SplittableRandom criticalRandom) {
            this.factionBonusPercent = factionBonusPercent;
            this.factionBonus = factionBonus;
            this.initiativeRandom = initiativeRandom;
            this.dodgeRandom = dodgeRandom;
            this.varianceRandom = varianceRandom;
            this.criticalRandom = criticalRandom;
        }

        @Override
        public RoundResult resolve(FighterInPlay one, FighterInPlay two) {
            lastKnockoutRawDamage = 0;
            lastKnockoutLoser = null;

            boolean oneInitiates = oneInitiates(one.card(), two.card());
            FighterInPlay initialAttacker = oneInitiates ? one : two;
            FighterInPlay initialDefender = oneInitiates ? two : one;
            StrikeResult initialStrike = strike(initialAttacker, initialDefender);
            int attackerDefense = initialAttacker.remainingDefense() - initialStrike.reflectedDamage();
            int defenderDefense = initialDefender.remainingDefense() - initialStrike.rawDamage();

            StrikeResult secondStrike = null;
            if (defenderDefense <= 0) {
                rememberKnockout(initialDefender.card(), initialStrike.rawDamage());
            } else if (attackerDefense <= 0) {
                rememberKnockout(initialAttacker.card(), initialStrike.reflectedDamage());
            } else {
                secondStrike = strike(withDefense(initialDefender, defenderDefense),
                        withDefense(initialAttacker, attackerDefense));
                attackerDefense -= secondStrike.rawDamage();
                defenderDefense -= secondStrike.reflectedDamage();
                if (attackerDefense <= 0) {
                    rememberKnockout(initialAttacker.card(), secondStrike.rawDamage());
                } else if (defenderDefense <= 0) {
                    rememberKnockout(initialDefender.card(), secondStrike.reflectedDamage());
                }
            }

            FighterRound attackerRound = round(initialAttacker, initialDefender, initialStrike, secondStrike, true,
                    attackerDefense);
            FighterRound defenderRound = round(initialDefender, initialAttacker, secondStrike, initialStrike, false,
                    defenderDefense);
            return oneInitiates
                    ? new RoundResult(attackerRound, defenderRound)
                    : new RoundResult(defenderRound, attackerRound);
        }

        @Override
        public int healthDamage(FighterRound survivor, FighterRound loser) {
            if (lastKnockoutLoser == loser.card()) {
                return Math.max(0, lastKnockoutRawDamage - loser.defenseBefore());
            }
            return Math.max(0, survivor.effectiveAttack() - loser.defenseBefore());
        }

        private boolean oneInitiates(FighterCard cardOne, FighterCard cardTwo) {
            if (pairingCardOne != cardOne || pairingCardTwo != cardTwo) {
                pairingCardOne = cardOne;
                pairingCardTwo = cardTwo;
                initiativeCoinDrawn = false;
            }
            if (!initiativeCoinDrawn) {
                firstCardInitiates = initiativeRandom.nextBoolean();
                initiativeCoinDrawn = true;
            }
            return firstCardInitiates;
        }

        private StrikeResult strike(FighterInPlay attacker, FighterInPlay defender) {
            int effectiveAttack = effectiveAttack(attacker, defender);
            EffectType comboType = comboOf(attacker);
            EffectRules.Combo combo = comboType == null ? SINGLE_STRIKE : EffectRules.COMBOS.get(comboType);
            boolean isPerfectInput = attacker.has(EffectType.PERFECT_INPUT);
            double dodgeChance = dodgeChance(defender.card().speed(), attacker.card().speed());
            double criticalChance = criticalChance(attacker.card().critical());

            int rawDamage = 0;
            int dodgedHits = 0;
            boolean criticalHit = false;
            for (int hit = 0; hit < combo.hits(); hit++) {
                boolean dodged = !isPerfectInput && dodgeRandom.nextDouble() * PERCENT < dodgeChance;
                if (dodged) {
                    dodgedHits++;
                    continue;
                }
                double variance = 0.85 + 0.30 * varianceRandom.nextDouble();
                int hitDamage = (int) Math.round(effectiveAttack * combo.attackShare() * variance);
                boolean isCritical = isPerfectInput || criticalRandom.nextDouble() * PERCENT < criticalChance;
                if (isCritical) {
                    hitDamage = (int) Math.round(hitDamage * CRITICAL_MULTIPLIER);
                }
                criticalHit |= isCritical;
                rawDamage += hitDamage;
            }

            int directHealthDamage = 0;
            if (attacker.has(EffectType.FINAL_MOVE)) {
                directHealthDamage = EffectRules.share(rawDamage, EffectRules.FINAL_MOVE_HEALTH_SHARE);
                rawDamage = 0;
            } else if (defender.has(EffectType.FRAME_TRAP)) {
                rawDamage = EffectRules.share(rawDamage, EffectRules.FRAME_TRAP_DAMAGE_TAKEN);
            }
            int damageDealt = Math.min(rawDamage, defender.remainingDefense());
            int reflectedDamage = defender.has(EffectType.PUNISH)
                    ? EffectRules.share(damageDealt, EffectRules.PUNISH_REFLECTED_SHARE)
                    : 0;

            List<EffectType> usedEffects = new ArrayList<>();
            if (comboType != null) {
                usedEffects.add(comboType);
            }
            if (isPerfectInput) {
                usedEffects.add(EffectType.PERFECT_INPUT);
            }
            return new StrikeResult(effectiveAttack, rawDamage, damageDealt, dodgedHits == combo.hits(), criticalHit,
                    combo.hits(), reflectedDamage, directHealthDamage, usedEffects);
        }

        private static EffectType comboOf(FighterInPlay attacker) {
            return attacker.effects().stream()
                    .map(EffectCard::type)
                    .filter(EffectRules.COMBOS::containsKey)
                    .findFirst()
                    .orElse(null);
        }

        private static FighterInPlay withDefense(FighterInPlay fighter, int defense) {
            return new FighterInPlay(fighter.card(), defense, fighter.effects(), fighter.roundsInPlay());
        }

        private int effectiveAttack(FighterInPlay attacker, FighterInPlay defender) {
            int attack = attacker.card().attack();
            if (attacker.has(EffectType.SUPER_METER)) {
                double bonus = Math.min(EffectRules.SUPER_METER_MAX_BONUS,
                        attacker.roundsInPlay() * EffectRules.SUPER_METER_ATTACK_PER_ROUND);
                attack = (int) Math.round(attack * (1 + bonus));
            }
            if (!factionBonus || !hasAdvantage(attacker, defender)) {
                return attack;
            }
            return (attack * (PERCENT + factionBonusPercent) + PERCENT / 2) / PERCENT;
        }

        private static boolean hasAdvantage(FighterInPlay attacker, FighterInPlay defender) {
            return attacker.card().faction().hasAdvantageOver(defender.card().faction());
        }

        private FighterRound round(FighterInPlay fighter, FighterInPlay opponent, StrikeResult ownStrike,
                StrikeResult incomingStrike, boolean struckFirst, int defenseAfter) {
            boolean hasStruck = ownStrike != null;
            return new FighterRound(fighter.card(), hasAdvantage(fighter, opponent),
                    hasStruck ? ownStrike.effectiveAttack() : effectiveAttack(fighter, opponent),
                    hasStruck ? ownStrike.damageDealt() : 0,
                    fighter.remainingDefense(), Math.max(0, defenseAfter), struckFirst,
                    incomingStrike != null && incomingStrike.dodged(),
                    hasStruck && ownStrike.criticalHit(),
                    hasStruck ? ownStrike.hits() : 0,
                    incomingStrike == null ? 0 : incomingStrike.reflectedDamage(),
                    hasStruck ? ownStrike.directHealthDamage() : 0,
                    hasStruck ? ownStrike.usedEffects() : List.of());
        }

        private void rememberKnockout(FighterCard loser, int rawDamage) {
            lastKnockoutLoser = loser;
            lastKnockoutRawDamage = rawDamage;
        }
    }

    private record StrikeResult(int effectiveAttack, int rawDamage, int damageDealt, boolean dodged,
            boolean criticalHit, int hits, int reflectedDamage, int directHealthDamage, List<EffectType> usedEffects) {
    }
}
