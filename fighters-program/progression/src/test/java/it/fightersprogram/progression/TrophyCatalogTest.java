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

class TrophyCatalogTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void loadsValidTrophiesFromJson() {
        String json = """
                [
                  {
                    "code": "FIRST_WIN",
                    "name": "Prima vittoria",
                    "description": "Vinci la tua prima partita.",
                    "type": "WIN_MATCHES",
                    "target": 1,
                    "rewardCredits": 50
                  },
                  {
                    "code": "VETERAN",
                    "name": "Veterano",
                    "description": "Gioca 20 partite.",
                    "type": "PLAY_MATCHES",
                    "target": 20,
                    "rewardCredits": 0
                  },
                  {
                    "code": "COLLECTOR",
                    "name": "Collezionista",
                    "description": "Possiedi 40 carte diverse.",
                    "type": "COLLECT_CARDS",
                    "target": 40,
                    "rewardCredits": 200
                  }
                ]
                """;

        TrophyCatalog catalog = new TrophyCatalog(
                new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)), jsonMapper);

        assertEquals(3, catalog.all().size());
        TrophyDefinition first = catalog.findByCode("FIRST_WIN").orElseThrow();
        assertEquals("Prima vittoria", first.name());
        assertEquals(TrophyType.WIN_MATCHES, first.type());
        assertEquals(1, first.target());
        assertEquals(50, first.rewardCredits());
    }

    @Test
    void failsFastOnDuplicateCodes() {
        String json = """
                [
                  { "code": "FIRST_WIN", "name": "A", "description": "D", "type": "WIN_MATCHES", "target": 1, "rewardCredits": 10 },
                  { "code": "FIRST_WIN", "name": "B", "description": "D", "type": "PLAY_MATCHES", "target": 2, "rewardCredits": 20 }
                ]
                """;

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TrophyCatalog(new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)), jsonMapper));

        assertTrue(ex.getMessage().contains("FIRST_WIN"));
    }

    @Test
    void failsFastOnUnknownType() {
        String json = """
                [
                  { "code": "BAD_TYPE", "name": "A", "description": "D", "type": "DEFEAT_BOSS", "target": 1, "rewardCredits": 10 }
                ]
                """;

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TrophyCatalog(new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)), jsonMapper));

        assertTrue(ex.getMessage().contains("DEFEAT_BOSS") || ex.getMessage().contains("type"));
    }

    @Test
    void failsFastOnTargetLessThanOne() {
        String json = """
                [
                  { "code": "ZERO_TARGET", "name": "A", "description": "D", "type": "WIN_MATCHES", "target": 0, "rewardCredits": 10 }
                ]
                """;

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TrophyCatalog(new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)), jsonMapper));

        assertTrue(ex.getMessage().contains("ZERO_TARGET"));
        assertTrue(ex.getMessage().contains("target"));
    }

    @Test
    void failsFastWhenResourceDoesNotExist() {
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TrophyCatalog(new ClassPathResource("progression/does-not-exist.json"), jsonMapper));

        assertNotNull(ex.getMessage());
    }
}