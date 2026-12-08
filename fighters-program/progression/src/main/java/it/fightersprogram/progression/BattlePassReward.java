package it.fightersprogram.progression;

/**
 * The reward of one battle pass level (game.battle-pass.rewards[N]): either credits or a skin identified by
 * its catalog code.
 */
public record BattlePassReward(Integer level, BattlePassRewardType type, Integer amount, String skinCode) {

    public BattlePassReward {
        if (level == null) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: every reward must define its level");
        }
        if (type == null) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: level " + level + " must define a reward type");
        }
        switch (type) {
            case CREDITS -> {
                if (amount == null || amount < 1) {
                    throw new IllegalStateException("Invalid battle pass configuration: level " + level
                            + " credits reward must define an amount >= 1");
                }
            }
            case SKIN -> {
                if (skinCode == null || skinCode.isBlank()) {
                    throw new IllegalStateException("Invalid battle pass configuration: level " + level
                            + " skin reward must define a skin-code");
                }
            }
        }
    }
}
