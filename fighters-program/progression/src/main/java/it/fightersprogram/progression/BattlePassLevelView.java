package it.fightersprogram.progression;

/**
 * One level of the battle pass: the XP it requires, its reward and whether the player has reached and claimed
 * it.
 */
public record BattlePassLevelView(
        int level,
        int requiredXp,
        BattlePassRewardView reward,
        boolean reached,
        boolean claimed) {
}
