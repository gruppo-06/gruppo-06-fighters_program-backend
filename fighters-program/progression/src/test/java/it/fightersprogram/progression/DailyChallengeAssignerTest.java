package it.fightersprogram.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import tools.jackson.databind.json.JsonMapper;

class DailyChallengeAssignerTest {

    private static final String JSON = """
            [
              { "code": "PLAY_1", "description": "Gioca 1 partita", "type": "PLAY_MATCHES", "target": 1, "rewardCredits": 10 },
              { "code": "PLAY_3", "description": "Gioca 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 20 },
              { "code": "PLAY_5", "description": "Gioca 5 partite", "type": "PLAY_MATCHES", "target": 5, "rewardCredits": 30 },
              { "code": "WIN_1", "description": "Vinci 1 partita", "type": "WIN_MATCHES", "target": 1, "rewardCredits": 15 },
              { "code": "WIN_2", "description": "Vinci 2 partite", "type": "WIN_MATCHES", "target": 2, "rewardCredits": 30 },
              { "code": "WIN_3", "description": "Vinci 3 partite", "type": "WIN_MATCHES", "target": 3, "rewardCredits": 45 }
            ]
            """;

    private final DailyChallengeAssigner assigner = assigner(3);

    @Test
    void sameUserAndDateAlwaysYieldTheSameChallengesInTheSameOrder() {
        LocalDate date = LocalDate.of(2026, 12, 7);

        List<DailyChallengeTemplate> first = assigner.challengesFor(42L, date);
        List<DailyChallengeTemplate> second = assigner.challengesFor(42L, date);
        List<DailyChallengeTemplate> afterRestart = assigner(3).challengesFor(42L, date);

        assertEquals(first, second);
        assertEquals(first, afterRestart);
    }

    @Test
    void aDayNeverContainsTwoEqualTemplates() {
        LocalDate start = LocalDate.of(2026, 1, 1);

        for (int day = 0; day < 30; day++) {
            List<DailyChallengeTemplate> challenges = assigner.challengesFor(7L, start.plusDays(day));
            assertEquals(3, challenges.size());
            assertEquals(3, new HashSet<>(challenges).size());
        }
    }

    @Test
    void overThirtyConsecutiveDaysThereAreAtLeastTwoDifferentSets() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        Set<List<String>> distinctSets = new HashSet<>();

        for (int day = 0; day < 30; day++) {
            List<String> codes = assigner.challengesFor(7L, start.plusDays(day)).stream()
                    .map(DailyChallengeTemplate::code)
                    .toList();
            distinctSets.add(codes);
        }

        assertTrue(distinctSets.size() >= 2);
    }

    @Test
    void differentUsersUsuallyGetDifferentChallengesOnTheSameDay() {
        LocalDate date = LocalDate.of(2026, 12, 7);

        List<DailyChallengeTemplate> firstUser = assigner.challengesFor(1L, date);
        List<DailyChallengeTemplate> secondUser = assigner.challengesFor(2L, date);

        assertTrue(!firstUser.equals(secondUser));
    }

    private static DailyChallengeAssigner assigner(int perDay) {
        JsonMapper jsonMapper = JsonMapper.builder().build();
        DailyChallengeCatalog catalog = new DailyChallengeCatalog(
                new ByteArrayResource(JSON.getBytes(StandardCharsets.UTF_8)), jsonMapper, perDay);
        return new DailyChallengeAssigner(catalog);
    }
}
