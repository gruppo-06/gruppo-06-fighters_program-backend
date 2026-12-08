package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import it.fightersprogram.config.ClockConfig;
import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.BattlePassProperties;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
@Import(BattlePassProgressTest.SharedClockConfig.class)
class BattlePassProgressTest {

    private static final String BATTLE_PASS_CONSUMER = "battle-pass";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private BattlePassProperties battlePassProperties;

    private final MutableClock clock = SharedClockConfig.CLOCK;

    @BeforeEach
    void resetBattlePassState() {
        clock.setInstant(noonOf(midSeasonDate()));
        jdbcTemplate.update("DELETE FROM battle_pass_progress");
        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = ?", BATTLE_PASS_CONSUMER);
    }

    @Test
    void aMatchInsideTheSeasonGivesXpToBothPlayersAndMoreToTheWinner() throws Exception {
        Player alice = player("bpa_alice_");
        Player bob = player("bpa_bob_");

        long matchId = playMatch(alice, bob);

        assertEquals(battlePassProperties.seasonCode(), seasonCodeOf(alice.id()));
        assertEquals(1, progressRowCount(alice.id()));
        assertEquals(1, progressRowCount(bob.id()));
        assertEquals(awardOf(alice.id(), matchId), xpOf(alice.id()));
        assertEquals(awardOf(bob.id(), matchId), xpOf(bob.id()));
    }

    @Test
    void aMatchOutsideTheSeasonGivesNoXp() throws Exception {
        clock.setInstant(noonOf(battlePassProperties.startsOn().minusDays(1)));
        Player alice = player("bpb_alice_");
        Player bob = player("bpb_bob_");

        playMatch(alice, bob);
        assertEquals(0, progressRowCount(alice.id()));
        assertEquals(0, progressRowCount(bob.id()));

        clock.setInstant(noonOf(battlePassProperties.endsOn().plusDays(1)));
        playMatch(alice, bob);
        assertEquals(0, progressRowCount(alice.id()));
        assertEquals(0, progressRowCount(bob.id()));
    }

    @Test
    void theFirstAndTheLastSeasonDayAreInsideTheSeason() throws Exception {
        clock.setInstant(noonOf(battlePassProperties.startsOn()));
        Player alice = player("bpc_alice_");
        Player bob = player("bpc_bob_");

        long firstMatch = playMatch(alice, bob);
        int aliceXp = awardOf(alice.id(), firstMatch);
        int bobXp = awardOf(bob.id(), firstMatch);
        assertEquals(aliceXp, xpOf(alice.id()));
        assertEquals(bobXp, xpOf(bob.id()));

        clock.setInstant(noonOf(battlePassProperties.endsOn()));
        long lastMatch = playMatch(alice, bob);
        assertEquals(aliceXp + awardOf(alice.id(), lastMatch), xpOf(alice.id()));
        assertEquals(bobXp + awardOf(bob.id(), lastMatch), xpOf(bob.id()));
    }

    @Test
    void theSameMatchFinishedEventCountsOnlyOnce() throws Exception {
        Player alice = player("bpd_alice_");
        Player bob = player("bpd_bob_");
        long matchId = playMatch(alice, bob);

        // the battle pass claim of the real match is released to replay the event: only the first one counts
        jdbcTemplate.update("DELETE FROM battle_pass_progress");
        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = ? AND match_id = ?",
                BATTLE_PASS_CONSUMER, matchId);

        publishMatchFinished(new MatchFinished(matchId, alice.id(), bob.id(), alice.id()));
        int aliceXpAfterFirst = xpOf(alice.id());
        int bobXpAfterFirst = xpOf(bob.id());
        assertEquals(battlePassProperties.xpPerMatch() + battlePassProperties.xpPerWin(), aliceXpAfterFirst);
        assertEquals(battlePassProperties.xpPerMatch(), bobXpAfterFirst);

        publishMatchFinished(new MatchFinished(matchId, alice.id(), bob.id(), alice.id()));
        assertEquals(aliceXpAfterFirst, xpOf(alice.id()));
        assertEquals(bobXpAfterFirst, xpOf(bob.id()));
    }

    private LocalDate midSeasonDate() {
        long seasonDays = ChronoUnit.DAYS.between(battlePassProperties.startsOn(), battlePassProperties.endsOn());
        return battlePassProperties.startsOn().plusDays(seasonDays / 2);
    }

    private static Instant noonOf(LocalDate date) {
        return ZonedDateTime.of(date, LocalTime.NOON, ClockConfig.GAME_ZONE).toInstant();
    }

    private int awardOf(long userId, long matchId) {
        int xp = battlePassProperties.xpPerMatch();
        if (Objects.equals(winnerOf(matchId), userId)) {
            xp += battlePassProperties.xpPerWin();
        }
        return xp;
    }

    private int xpOf(long userId) {
        return jdbcTemplate.queryForObject("""
                SELECT xp FROM battle_pass_progress
                WHERE user_id = ? AND season_code = ?
                """, Integer.class, userId, battlePassProperties.seasonCode());
    }

    private int progressRowCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM battle_pass_progress WHERE user_id = ?", Integer.class, userId);
    }

    private String seasonCodeOf(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT season_code FROM battle_pass_progress WHERE user_id = ?", String.class, userId);
    }

    private Long winnerOf(long matchId) {
        return jdbcTemplate.queryForObject("SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);
    }

    private void publishMatchFinished(MatchFinished event) {
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    private Player player(String prefix) throws Exception {
        String nickname = prefix + UUID.randomUUID().toString().substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        return new Player(nickname, token, userIdOf(nickname), createDeck(token));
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

    private long userIdOf(String nickname) {
        return jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE nickname = ?", Long.class, nickname);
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
