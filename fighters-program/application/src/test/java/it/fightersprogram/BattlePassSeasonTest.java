package it.fightersprogram;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import it.fightersprogram.config.ClockConfig;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.progression.BattlePassProperties;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
@Import(BattlePassSeasonTest.SharedClockConfig.class)
class BattlePassSeasonTest {

    private static final String BATTLE_PASS = "/api/me/battle-pass";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BattlePassProperties properties;

    @Autowired
    private CreditService creditService;

    private final MutableClock clock = SharedClockConfig.CLOCK;

    @BeforeEach
    void startInsideTheSeason() {
        clock.setInstant(noonOf(midSeasonDate()));
    }

    @Test
    void realMatchesEarnXpAndReachedLevelsGrantTheirCreditsAndSkinRewards() throws Exception {
        Player alice = player("bpsr_");
        Player bob = player("bpsro_");
        playMatches(alice, bob, 9);

        Map<String, Object> view = battlePass(alice.token());
        assertTrue(xp(view) >= properties.levels().get(2), "nine matches must reach the skin level: " + view);
        assertTrue(level(view) >= 3, view.toString());

        long balanceBefore = creditService.balance(alice.id());
        Map<String, Object> afterCredits = claim(alice.token(), 1);
        assertTrue((Boolean) levelOf(afterCredits, 1).get("claimed"));
        assertEquals(balanceBefore + properties.rewardFor(1).amount(), creditService.balance(alice.id()));
        assertEquals(1, battlePassMovementCount(alice.id()));

        mockMvc.perform(post(BATTLE_PASS + "/levels/1/claim")
                        .header(HttpHeaders.AUTHORIZATION, alice.token()))
                .andExpect(status().isConflict());
        assertEquals(1, battlePassMovementCount(alice.id()), "a double claim must not pay twice");

        mockMvc.perform(post(BATTLE_PASS + "/levels/" + properties.levels().size() + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, alice.token()))
                .andExpect(status().isConflict());

        Map<String, Object> afterSkin = claim(alice.token(), 3);
        assertTrue((Boolean) levelOf(afterSkin, 3).get("claimed"));
        String skinCode = properties.rewardFor(3).skinCode();
        mockMvc.perform(get("/api/me/skins").header(HttpHeaders.AUTHORIZATION, alice.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.skin.code == '" + skinCode + "')]", hasSize(1)));
        assertEquals(1, battlePassMovementCount(alice.id()), "a skin reward must not add a credit movement");
        assertEquals(2, claimRowCount(alice.id()));
    }

    @Test
    void reachedLevelsCanBeClaimedDuringTheGracePeriodButNotAfter() throws Exception {
        Player alice = player("bpsg_");
        Player bob = player("bpsgo_");
        playMatches(alice, bob, 5);

        assertTrue(level(battlePass(alice.token())) >= 2, "five matches must reach the second level");

        clock.setInstant(noonOf(properties.endsOn().plusDays(properties.claimGraceDays())));

        assertFalse((Boolean) battlePass(alice.token()).get("active"));
        claim(alice.token(), 1);

        clock.setInstant(noonOf(properties.endsOn().plusDays(properties.claimGraceDays() + 1)));

        mockMvc.perform(post(BATTLE_PASS + "/levels/2/claim")
                        .header(HttpHeaders.AUTHORIZATION, alice.token()))
                .andExpect(status().isConflict());
        assertEquals(1, claimRowCount(alice.id()), "the closed claim window must not store a claim");
    }

    @Test
    void matchesAfterTheSeasonEarnNoMoreXp() throws Exception {
        Player alice = player("bpsn_");
        Player bob = player("bpsno_");

        playMatch(alice, bob);
        int aliceXp = xpOf(alice.id());
        int bobXp = xpOf(bob.id());
        assertTrue(aliceXp > 0, "a match inside the season must earn xp");
        assertTrue(bobXp > 0, "a match inside the season must earn xp");

        clock.setInstant(noonOf(properties.endsOn().plusDays(1)));
        playMatch(alice, bob);

        assertEquals(aliceXp, xpOf(alice.id()), "a match after the season must not add xp");
        assertEquals(bobXp, xpOf(bob.id()), "a match after the season must not add xp");
    }

    private Player player(String prefix) throws Exception {
        String nickname = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        long userId = userIdOf(nickname);
        return new Player(nickname, token, userId, createDeck(token));
    }

    private long userIdOf(String nickname) {
        return jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE nickname = ?", Long.class, nickname);
    }

    private void playMatches(Player challenger, Player opponent, int count) throws Exception {
        for (int match = 0; match < count; match++) {
            playMatch(challenger, opponent);
        }
    }

    private long playMatch(Player challenger, Player opponent) throws Exception {
        String challengeBody = mockMvc.perform(post("/api/matches")
                        .header(HttpHeaders.AUTHORIZATION, challenger.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opponentNickname\": \"%s\", \"deckId\": %d}"
                                .formatted(opponent.nickname(), challenger.deckId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long matchId = ((Number) JsonPath.read(challengeBody, "$.id")).longValue();

        mockMvc.perform(post("/api/matches/" + matchId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, opponent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\": %d}".formatted(opponent.deckId())))
                .andExpect(status().isOk());
        return matchId;
    }

    private long createDeck(String token) throws Exception {
        String body = mockMvc.perform(post("/api/me/decks")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestDecks.body(jdbcTemplate, token, "Main", TestDecks.starterDeck(jdbcTemplate))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private Map<String, Object> battlePass(String token) throws Exception {
        String body = mockMvc.perform(get(BATTLE_PASS).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$");
    }

    private Map<String, Object> claim(String token, int level) throws Exception {
        String body = mockMvc.perform(post(BATTLE_PASS + "/levels/" + level + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$");
    }

    private int xpOf(long userId) {
        List<Integer> xp = jdbcTemplate.queryForList("""
                SELECT xp FROM battle_pass_progress WHERE user_id = ? AND season_code = ?
                """, Integer.class, userId, properties.seasonCode());
        return xp.isEmpty() ? 0 : xp.getFirst();
    }

    private int claimRowCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM battle_pass_claim WHERE user_id = ?", Integer.class, userId);
    }

    private int battlePassMovementCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_transaction WHERE user_id = ? AND type = 'BATTLE_PASS'",
                Integer.class, userId);
    }

    private static int xp(Map<String, Object> view) {
        return ((Number) view.get("xp")).intValue();
    }

    private static int level(Map<String, Object> view) {
        return ((Number) view.get("level")).intValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> levelOf(Map<String, Object> view, int level) {
        return ((List<Map<String, Object>>) view.get("levels")).stream()
                .filter(entry -> ((Number) entry.get("level")).intValue() == level)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Battle pass level " + level + " not found in " + view));
    }

    private LocalDate midSeasonDate() {
        long seasonDays = ChronoUnit.DAYS.between(properties.startsOn(), properties.endsOn());
        return properties.startsOn().plusDays(seasonDays / 2);
    }

    private static Instant noonOf(LocalDate date) {
        return ZonedDateTime.of(date, LocalTime.NOON, ClockConfig.GAME_ZONE).toInstant();
    }

    private record Player(String nickname, String token, long id, long deckId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SharedClockConfig {

        static final MutableClock CLOCK = new MutableClock(
                ZonedDateTime.of(LocalDate.of(2026, 12, 15), LocalTime.NOON, ClockConfig.GAME_ZONE).toInstant(),
                ClockConfig.GAME_ZONE);

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}
