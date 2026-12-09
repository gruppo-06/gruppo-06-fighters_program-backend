package it.fightersprogram.progression;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record DailyChallengesView(
        LocalDate date,
        OffsetDateTime resetsAt,
        List<DailyChallengeView> challenges) {
}
