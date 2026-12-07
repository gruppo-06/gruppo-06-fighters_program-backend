package it.fightersprogram.progression;

public record TrophyDefinition(
        String code,
        String name,
        String description,
        TrophyType type,
        int target,
        int rewardCredits) {
}