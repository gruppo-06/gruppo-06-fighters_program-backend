package it.fightersprogram.progression;

import java.time.OffsetDateTime;

public record TrophyView(
        String code,
        String name,
        String description,
        int progress,
        int target,
        boolean completed,
        boolean claimed,
        OffsetDateTime claimedAt,
        int rewardCredits) {
}
