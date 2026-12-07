package it.fightersprogram;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import it.fightersprogram.matches.MatchFinished;
import it.fightersprogram.progression.TrophyCatalog;
import it.fightersprogram.progression.TrophyDefinition;
import it.fightersprogram.progression.TrophyType;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
class TrophyApiTest {

    private static final String TROPHIES = "/api/me/trophies";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private TrophyCatalog trophyCatalog;

    @BeforeEach
    void resetProgression() {
        jdbcTemplate.update("DELETE FROM user_trophy");
        jdbcTemplate.update("DELETE FROM player_stats");
        jdbcTemplate.update("DELETE FROM processed_match");
    }

    @Test
    void progressAfterMatchesCountsTheWinForTheWinnerAndTheMatchForBothPlayers() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "ta_alice_" + suffix;
        String bobNick = "ta_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);
        long aliceDeck = createDeck(alice);
        long bobDeck = createDeck(bob);

        PlayedMatch match = playUntilSomeoneWins(alice, bobNick, aliceDeck, bob, bobDeck);
        boolean aliceWon = match.winnerId() == userIdOf(aliceNick);
        String winner = aliceWon ? alice : bob;
        String loser = aliceWon ? bob : alice;

        Map<String, Object> winnerFirstWin = trophy(winner, "FIRST_WIN");
        assertEquals(1, progressOf(winnerFirstWin));
        assertTrue((Boolean) winnerFirstWin.get("completed"));
        assertFalse((Boolean) winnerFirstWin.get("claimed"));

        Map<String, Object> winnerFiveWins = trophy(winner, "WIN_5_MATCHES");
        assertEquals(1, progressOf(winnerFiveWins));
        assertFalse((Boolean) winnerFiveWins.get("completed"));

        Map<String, Object> loserFirstWin = trophy(loser, "FIRST_WIN");
        assertEquals(0, progressOf(loserFirstWin));
        assertFalse((Boolean) loserFirstWin.get("completed"));

        assertEquals(match.attempts(), progressOf(trophy(winner, "VETERAN")));
        assertEquals(match.attempts(), progressOf(trophy(loser, "VETERAN")));
    }

    @Test
    void aDrawCountsAsPlayedButNotAsWon() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "ta_d_alice_" + suffix;
        String bobNick = "ta_d_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);
        long aliceDeck = createDeck(alice);
        long bobDeck = createDeck(bob);

        PlayedMatch played = playUntilSomeoneWins(alice, bobNick, aliceDeck, bob, bobDeck);
        long aliceId = userIdOf(aliceNick);
        long bobId = userIdOf(bobNick);

        int alicePlayedBefore = progressOf(trophy(alice, "VETERAN"));
        int bobPlayedBefore = progressOf(trophy(bob, "VETERAN"));
        int aliceWinsBefore = progressOf(trophy(alice, "FIRST_WIN"));
        int bobWinsBefore = progressOf(trophy(bob, "FIRST_WIN"));

        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = 'player-stats' AND match_id = ?",
                played.matchId());
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(
                new MatchFinished(played.matchId(), aliceId, bobId, null)));

        assertEquals(alicePlayedBefore + 1, progressOf(trophy(alice, "VETERAN")));
        assertEquals(bobPlayedBefore + 1, progressOf(trophy(bob, "VETERAN")));
        assertEquals(aliceWinsBefore, progressOf(trophy(alice, "FIRST_WIN")));
        assertEquals(bobWinsBefore, progressOf(trophy(bob, "FIRST_WIN")));
    }

    @Test
    void aCompletedTrophyCanBeClaimedOnlyOnce() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "ta_c_alice_" + suffix;
        String bobNick = "ta_c_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);
        long aliceDeck = createDeck(alice);
        long bobDeck = createDeck(bob);

        PlayedMatch match = playUntilSomeoneWins(alice, bobNick, aliceDeck, bob, bobDeck);
        String winner = match.winnerId() == userIdOf(aliceNick) ? alice : bob;

        mockMvc.perform(post(TROPHIES + "/FIRST_WIN/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is("FIRST_WIN")))
                .andExpect(jsonPath("$.completed", is(true)))
                .andExpect(jsonPath("$.claimed", is(true)))
                .andExpect(jsonPath("$.claimedAt").isNotEmpty());

        mockMvc.perform(post(TROPHIES + "/FIRST_WIN/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isConflict());

        mockMvc.perform(get(TROPHIES).header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(jsonPath("$[0].code", is("FIRST_WIN")))
                .andExpect(jsonPath("$[0].claimed", is(true)));
    }

    @Test
    void aTrophyThatIsNotCompletedCannotBeClaimed() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, "ta_early_" + suffix);

        mockMvc.perform(post(TROPHIES + "/FIRST_WIN/claim").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict());
        mockMvc.perform(post(TROPHIES + "/WIN_5_MATCHES/claim").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict());
        mockMvc.perform(post(TROPHIES + "/VETERAN/claim").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isConflict());
    }

    @Test
    void anUnknownTrophyIsNotFound() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, "ta_unknown_" + suffix);

        mockMvc.perform(post(TROPHIES + "/UNKNOWN_TROPHY/claim").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNotFound());
    }

    @Test
    void trophiesRequireAuthentication() throws Exception {
        mockMvc.perform(get(TROPHIES)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(TROPHIES + "/FIRST_WIN/claim")).andExpect(status().isUnauthorized());
    }

    @Test
    void collectCardsProgressEqualsTheDistinctOwnedCards() throws Exception {
        // The card-collection trophy is the one of type COLLECT_CARDS, whatever its catalog code is.
        TrophyDefinition collectCards = theOnlyTrophyOfType(TrophyType.COLLECT_CARDS);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String nickname = "ta_coll_" + suffix;
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        long userId = userIdOf(nickname);

        jdbcTemplate.update("""
                DELETE FROM user_card
                WHERE user_id = ? AND card_id NOT IN (
                    SELECT card_id FROM user_card WHERE user_id = ? ORDER BY card_id LIMIT 5
                )
                """, userId, userId);
        // The fixture keeps cards owned in several copies: the starter collection grants
        // two copies of every common card, and we add even more copies of one card, so the
        // total number of copies exceeds the number of distinct cards.
        jdbcTemplate.update("""
                UPDATE user_card SET quantity = quantity + 3
                WHERE user_id = ? AND card_id = (
                    SELECT card_id FROM user_card WHERE user_id = ? ORDER BY card_id LIMIT 1
                )
                """, userId, userId);

        int distinctOwned = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT card_id) FROM user_card WHERE user_id = ?", Integer.class, userId);
        int totalCopies = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM user_card WHERE user_id = ?", Integer.class, userId);
        assertEquals(5, distinctOwned);
        assertTrue(totalCopies > distinctOwned, "fixture must own more copies than distinct cards");

        Map<String, Object> view = trophy(token, collectCards.code());
        assertEquals(distinctOwned, progressOf(view));
        assertEquals(collectCards.target(), ((Number) view.get("target")).intValue());
        assertFalse((Boolean) view.get("completed"));
    }

    private TrophyDefinition theOnlyTrophyOfType(TrophyType type) {
        List<TrophyDefinition> matches = trophyCatalog.all().stream()
                .filter(trophy -> trophy.type() == type)
                .toList();
        if (matches.size() != 1) {
            throw new AssertionError(
                    "Expected exactly one trophy of type " + type + " in the catalog, found " + matches.size());
        }
        return matches.get(0);
    }

    private Map<String, Object> trophy(String token, String code) throws Exception {
        String body = mockMvc.perform(get(TROPHIES).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> trophies = JsonPath.read(body, "$");
        return trophies.stream()
                .filter(trophy -> code.equals(trophy.get("code")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Trophy " + code + " not found in " + body));
    }

    private static int progressOf(Map<String, Object> trophy) {
        return ((Number) trophy.get("progress")).intValue();
    }

    private PlayedMatch playUntilSomeoneWins(String challengerToken, String opponentNick, long challengerDeck,
            String opponentToken, long opponentDeck) throws Exception {
        for (int attempt = 1; attempt <= 5; attempt++) {
            long matchId = playMatch(challengerToken, opponentNick, challengerDeck, opponentToken, opponentDeck);
            Long winnerId = jdbcTemplate.queryForObject(
                    "SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);
            if (winnerId != null) {
                return new PlayedMatch(matchId, winnerId, attempt);
            }
        }
        throw new AssertionError("No finished match had a winner after 5 attempts");
    }

    private long playMatch(String challengerToken, String opponentNick, long challengerDeck,
            String opponentToken, long opponentDeck) throws Exception {
        String challengeBody = mockMvc.perform(post("/api/matches")
                        .header(HttpHeaders.AUTHORIZATION, challengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opponentNickname\": \"%s\", \"deckId\": %d}".formatted(opponentNick, challengerDeck)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long matchId = ((Number) JsonPath.read(challengeBody, "$.id")).longValue();

        mockMvc.perform(post("/api/matches/" + matchId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, opponentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\": %d}".formatted(opponentDeck)))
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

    private record PlayedMatch(long matchId, long winnerId, int attempts) {
    }
}
