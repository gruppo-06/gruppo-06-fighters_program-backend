package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.BeforeEach;

import com.jayway.jsonpath.JsonPath;

import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.PlayerStatsService;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
class PlayerStatsProgressionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoSpyBean
    private PlayerStatsService playerStatsService;

    @BeforeEach
    void resetStats() {
        jdbcTemplate.update("DELETE FROM player_stats");
        jdbcTemplate.update("DELETE FROM processed_match");
    }

    @Test
    void updatesStatsAfterMatchAndHandlesDraws() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "ps_alice_" + suffix;
        String bobNick = "ps_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);
        long aliceDeck = createDeck(alice);
        long bobDeck = createDeck(bob);

        long matchId = playMatch(alice, bobNick, aliceDeck, bob, bobDeck);

        long aliceId = userIdOf(aliceNick);
        long bobId = userIdOf(bobNick);
        Long winnerId = jdbcTemplate.queryForObject("SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);

        Map<String, Object> aliceStats = jdbcTemplate.queryForMap(
                "SELECT matches_played, matches_won, updated_at FROM player_stats WHERE user_id = ?", aliceId);
        Map<String, Object> bobStats = jdbcTemplate.queryForMap(
                "SELECT matches_played, matches_won, updated_at FROM player_stats WHERE user_id = ?", bobId);

        assertEquals(1, aliceStats.get("matches_played"));
        assertEquals(1, bobStats.get("matches_played"));
        assertEquals(winnerId != null && winnerId == aliceId ? 1 : 0, aliceStats.get("matches_won"));
        assertEquals(winnerId != null && winnerId == bobId ? 1 : 0, bobStats.get("matches_won"));
        assertNotNull(aliceStats.get("updated_at"));
        assertNotNull(bobStats.get("updated_at"));

        // Verifica anche il caso esplicito di pareggio (winnerId = null) su una seconda partita
        long drawMatchId = playMatch(alice, bobNick, aliceDeck, bob, bobDeck);
        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = 'player-stats' AND match_id = ?", drawMatchId);
        int aliceWinsBeforeDraw = jdbcTemplate.queryForObject(
                "SELECT matches_won FROM player_stats WHERE user_id = ?", Integer.class, aliceId);
        int bobWinsBeforeDraw = jdbcTemplate.queryForObject(
                "SELECT matches_won FROM player_stats WHERE user_id = ?", Integer.class, bobId);

        transactionTemplate.executeWithoutResult(
                status -> eventPublisher.publishEvent(new MatchFinished(drawMatchId, aliceId, bobId, null)));

        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT matches_played FROM player_stats WHERE user_id = ?", Integer.class, aliceId));
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT matches_played FROM player_stats WHERE user_id = ?", Integer.class, bobId));
        assertEquals(aliceWinsBeforeDraw, jdbcTemplate.queryForObject(
                "SELECT matches_won FROM player_stats WHERE user_id = ?", Integer.class, aliceId));
        assertEquals(bobWinsBeforeDraw, jdbcTemplate.queryForObject(
                "SELECT matches_won FROM player_stats WHERE user_id = ?", Integer.class, bobId));
    }

    @Test
    void duplicateMatchFinishedEventIsCountedOnlyOnce() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "dup_alice_" + suffix;
        String bobNick = "dup_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);
        long aliceDeck = createDeck(alice);
        long bobDeck = createDeck(bob);

        long matchId = playMatch(alice, bobNick, aliceDeck, bob, bobDeck);
        long aliceId = userIdOf(aliceNick);
        long bobId = userIdOf(bobNick);
        Long winnerId = jdbcTemplate.queryForObject("SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);

        transactionTemplate.executeWithoutResult(
                status -> eventPublisher.publishEvent(new MatchFinished(matchId, aliceId, bobId, winnerId)));

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT matches_played FROM player_stats WHERE user_id = ?", Integer.class, aliceId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT matches_played FROM player_stats WHERE user_id = ?", Integer.class, bobId));
    }

    @Test
    void matchRemainsFinishedIfListenerThrows() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "err_alice_" + suffix;
        String bobNick = "err_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);
        long aliceDeck = createDeck(alice);
        long bobDeck = createDeck(bob);

        doThrow(new RuntimeException("Simulated progression failure"))
                .when(playerStatsService).recordMatchFinished(any());

        long matchId = playMatch(alice, bobNick, aliceDeck, bob, bobDeck);

        mockMvc.perform(get("/api/matches/" + matchId).header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINISHED"));
    }

    private long playMatch(String alice, String bobNick, long aliceDeck, String bob, long bobDeck) throws Exception {
        String challengeBody = mockMvc.perform(post("/api/matches")
                        .header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opponentNickname\": \"%s\", \"deckId\": %d}".formatted(bobNick, aliceDeck)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long matchId = ((Number) JsonPath.read(challengeBody, "$.id")).longValue();

        mockMvc.perform(post("/api/matches/" + matchId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bob)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\": %d}".formatted(bobDeck)))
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
}