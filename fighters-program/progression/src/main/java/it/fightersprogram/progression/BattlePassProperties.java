package it.fightersprogram.progression;

import java.time.LocalDate;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Battle pass season configuration (game.battle-pass.*): the season window over Europe/Rome game days, the XP
 * a finished match awards and the total XP each level needs. The application refuses to start on an
 * inconsistent season: missing or empty levels, levels that are negative or not strictly increasing, negative
 * XP values or an end date before the start date.
 */
@ConfigurationProperties("game.battle-pass")
public record BattlePassProperties(String seasonCode, LocalDate startsOn, LocalDate endsOn, int xpPerMatch,
        int xpPerWin, List<Integer> levels, @DefaultValue("7") int claimGraceDays) {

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
    }

    /**
     * Whether the season is running on the given game day: the first and the last day both count.
     */
    public boolean isActiveOn(LocalDate date) {
        return !date.isBefore(startsOn) && !date.isAfter(endsOn);
    }
}
