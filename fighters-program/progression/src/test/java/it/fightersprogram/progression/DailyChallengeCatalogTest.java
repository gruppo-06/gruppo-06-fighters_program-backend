package it.fightersprogram.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import tools.jackson.databind.json.JsonMapper;

class DailyChallengeCatalogTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void loadsValidTemplatesFromJson() {
        DailyChallengeCatalog catalog = catalog("""
                [
                  { "code": "PLAY_3", "description": "Gioca 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 20 },
                  { "code": "WIN_1", "description": "Vinci 1 partita", "type": "WIN_MATCHES", "target": 1, "rewardCredits": 15 },
                  { "code": "WIN_2", "description": "Vinci 2 partite", "type": "WIN_MATCHES", "target": 2, "rewardCredits": 30 }
                ]
                """, 2);

        assertEquals(3, catalog.all().size());
        assertEquals(2, catalog.perDay());
        DailyChallengeTemplate template = catalog.findByCode("PLAY_3").orElseThrow();
        assertEquals("Gioca 3 partite", template.description());
        assertEquals(DailyChallengeType.PLAY_MATCHES, template.type());
        assertEquals(3, template.target());
        assertEquals(20, template.rewardCredits());
    }

    @Test
    void failsFastOnDuplicateCodes() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> catalog("""
                [
                  { "code": "PLAY_3", "description": "Gioca 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 20 },
                  { "code": "PLAY_3", "description": "Gioca ancora 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 20 }
                ]
                """, 1));

        assertTrue(ex.getMessage().contains("PLAY_3"));
    }

    @Test
    void failsFastWhenPerDayExceedsTheNumberOfTemplates() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> catalog("""
                [
                  { "code": "PLAY_3", "description": "Gioca 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 20 }
                ]
                """, 2));

        assertTrue(ex.getMessage().contains("per-day"));
    }

    @Test
    void failsFastWhenPerDayIsNotPositive() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> catalog("""
                [
                  { "code": "PLAY_3", "description": "Gioca 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 20 }
                ]
                """, 0));

        assertTrue(ex.getMessage().contains("per-day"));
    }

    @Test
    void failsFastOnNonPositiveTarget() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> catalog("""
                [
                  { "code": "ZERO_TARGET", "description": "Gioca 0 partite", "type": "PLAY_MATCHES", "target": 0, "rewardCredits": 20 }
                ]
                """, 1));

        assertTrue(ex.getMessage().contains("ZERO_TARGET"));
        assertTrue(ex.getMessage().contains("target"));
    }

    @Test
    void failsFastOnNonPositiveReward() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> catalog("""
                [
                  { "code": "NO_REWARD", "description": "Gioca 3 partite", "type": "PLAY_MATCHES", "target": 3, "rewardCredits": 0 }
                ]
                """, 1));

        assertTrue(ex.getMessage().contains("NO_REWARD"));
        assertTrue(ex.getMessage().contains("rewardCredits"));
    }

    @Test
    void failsFastOnUnknownType() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> catalog("""
                [
                  { "code": "BAD_TYPE", "description": "Fai qualcosa", "type": "DEFEAT_BOSS", "target": 1, "rewardCredits": 10 }
                ]
                """, 1));

        assertTrue(ex.getMessage().contains("BAD_TYPE"));
        assertTrue(ex.getMessage().contains("DEFEAT_BOSS"));
    }

    @Test
    void failsFastWhenResourceDoesNotExist() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new DailyChallengeCatalog(
                new ClassPathResource("progression/does-not-exist.json"), jsonMapper, 1));

        assertNotNull(ex.getMessage());
    }

    private DailyChallengeCatalog catalog(String json, int perDay) {
        return new DailyChallengeCatalog(
                new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)), jsonMapper, perDay);
    }
}
