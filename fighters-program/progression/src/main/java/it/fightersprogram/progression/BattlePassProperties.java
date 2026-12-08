package it.fightersprogram.progression;

import java.time.LocalDate;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Battle pass season configuration (game.battle-pass.*): the season window over Europe/Rome game days, the XP
 * a finished match awards and the total XP each level needs, plus exactly one reward per level and the days after
 * the season in which reached levels can still be claimed. The application refuses to start on an inconsistent
 * season: missing or empty levels, levels that are negative or not strictly increasing, negative XP values, a
 * negative claim grace or an end date before the start date, missing rewards, rewards for unknown levels or
 * duplicate rewards.
 */
@ConfigurationProperties("game.battle-pass")
public record BattlePassProperties(String seasonCode, LocalDate startsOn, LocalDate endsOn, int xpPerMatch,
        int xpPerWin, List<Integer> levels, @DefaultValue("7") int claimGraceDays,
        List<BattlePassReward> rewards) {

    public BattlePassProperties {
        if (levels == null || levels.isEmpty()) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.levels must contain at least one level");
        }
        for (int index = 0; index < levels.size(); index++) {
            int requiredXp = levels.get(index);
            if (requiredXp < 0) {
                throw new IllegalStateException("Invalid battle pass configuration: the threshold of level "
                        + (index + 1) + " must be >= 0, got " + requiredXp);
            }
            if (index > 0 && requiredXp <= levels.get(index - 1)) {
                throw new IllegalStateException(
                        "Invalid battle pass configuration: game.battle-pass.levels must be strictly increasing, got "
                                + levels);
            }
        }
        if (xpPerMatch < 0) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.xp-per-match must be >= 0, got "
                            + xpPerMatch);
        }
        if (xpPerWin < 0) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.xp-per-win must be >= 0, got " + xpPerWin);
        }
        if (startsOn == null || endsOn == null) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.starts-on and game.battle-pass.ends-on must be set");
        }
        if (endsOn.isBefore(startsOn)) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.ends-on must not be before game.battle-pass.starts-on");
        }
        if (claimGraceDays < 0) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.claim-grace-days must be >= 0, got "
                            + claimGraceDays);
        }
        validateRewards(levels, rewards);
    }

    /**
     * The reward of the given level, which must exist.
     */
    public BattlePassReward rewardFor(int level) {
        return rewards.stream()
                .filter(reward -> reward.level() == level)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Invalid battle pass configuration: level " + level + " has no reward"));
    }

    /**
     * Whether the season is running on the given game day: the first and the last day both count.
     */
    public boolean isActiveOn(LocalDate date) {
        return !date.isBefore(startsOn) && !date.isAfter(endsOn);
    }

    /**
     * The last game day on which a reached level can still be claimed: the season's last day plus the claim
     * grace days. A claim after it is refused.
     */
    public LocalDate claimsCloseOn() {
        return endsOn.plusDays(claimGraceDays);
    }

    /**
     * Whether reached levels can be claimed on the given game day: inside the season or within its claim grace.
     */
    public boolean isClaimWindowOpenOn(LocalDate date) {
        return !date.isBefore(startsOn) && !date.isAfter(claimsCloseOn());
    }

    private static void validateRewards(List<Integer> levels, List<BattlePassReward> rewards) {
        if (rewards == null || rewards.isEmpty()) {
            throw new IllegalStateException(
                    "Invalid battle pass configuration: game.battle-pass.rewards must define one reward per level");
        }
        boolean[] rewardedLevels = new boolean[levels.size() + 1];
        for (BattlePassReward reward : rewards) {
            if (reward == null) {
                throw new IllegalStateException(
                        "Invalid battle pass configuration: game.battle-pass.rewards contains a null entry");
            }
            int rewardLevel = reward.level();
            if (rewardLevel < 1 || rewardLevel > levels.size()) {
                throw new IllegalStateException("Invalid battle pass configuration: a reward names level "
                        + rewardLevel + " but the season has levels 1.." + levels.size());
            }
            if (rewardedLevels[rewardLevel]) {
                throw new IllegalStateException(
                        "Invalid battle pass configuration: level " + rewardLevel + " has more than one reward");
            }
            rewardedLevels[rewardLevel] = true;
        }
        for (int level = 1; level <= levels.size(); level++) {
            if (!rewardedLevels[level]) {
                throw new IllegalStateException(
                        "Invalid battle pass configuration: level " + level + " has no reward");
            }
        }
    }
}
