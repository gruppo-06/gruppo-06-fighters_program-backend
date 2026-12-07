package it.fightersprogram.progression;

public record DailyChallengeTemplate(
        String code,
        String description,
        DailyChallengeType type,
        int target,
        int rewardCredits) {
}
