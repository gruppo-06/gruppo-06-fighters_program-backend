package it.fightersprogram.progression;

import java.time.LocalDate;
import java.util.List;

/**
 * The battle pass of a player in the configured season: the season window, the current XP and level, the XP
 * needed by the next level and every configured level with its reward and claim state.
 */
public record BattlePassView(
        String seasonCode,
        LocalDate startsOn,
        LocalDate endsOn,
        boolean active,
        int xp,
        int level,
        Integer nextLevelXp,
        List<BattlePassLevelView> levels) {
}
