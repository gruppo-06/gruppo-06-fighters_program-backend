package it.fightersprogram.engine;

import java.util.Map;

/**
 * The provisional values of the effect cards, tuned with simulated matches until the DSG confirm them (#21).
 */
public final class EffectRules {

    /** Hits of each combo and the share of the attack every hit carries. */
    public static final Map<EffectType, Combo> COMBOS = Map.of(
            EffectType.HIT_COMBO_3, new Combo(3, 0.70),
            EffectType.HIT_COMBO_6, new Combo(6, 0.37),
            EffectType.HIT_COMBO_10, new Combo(10, 0.24));

    public static final double FRAME_TRAP_DAMAGE_TAKEN = 0.5;
    public static final double PUNISH_REFLECTED_SHARE = 0.3;
    public static final double FINAL_MOVE_HEALTH_SHARE = 0.5;
    public static final double SUPER_METER_ATTACK_PER_ROUND = 0.15;
    public static final double SUPER_METER_MAX_BONUS = 0.75;
    public static final double ARCADE_CHALLENGE_HEALED_SHARE = 0.40;
    public static final double REMATCH_DEFENSE_SHARE = 0.5;
    public static final double CONTINUE_CHANCE = 0.25;

    private EffectRules() {
    }

    public record Combo(int hits, double attackShare) {
    }

    static int share(int value, double share) {
        return value == 0 ? 0 : Math.max(1, (int) Math.round(value * share));
    }
}
