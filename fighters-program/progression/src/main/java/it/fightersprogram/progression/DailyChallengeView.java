package it.fightersprogram.progression;

public record DailyChallengeView(
        String code,
        String description,
        int progress,
        int target,
        boolean completed,
        boolean claimed,
        int rewardCredits) {
}
