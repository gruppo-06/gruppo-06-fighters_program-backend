package it.fightersprogram;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
class TrophyServiceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetProgression() {
        jdbcTemplate.update("DELETE FROM user_trophy");
        jdbcTemplate.update("DELETE FROM player_stats");
        jdbcTemplate.update("DELETE FROM processed_match");
    }

    @Test
    void aFirstWinCompletesItsTrophyAndTheRewardCanBeClaimedOnce() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "tr_alice_" + suffix;
        String bobNick = "tr_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);

        long winnerId = playUntilSomeoneWins(alice, bobNick, bob);
        String winner = winnerId == userIdOf(aliceNick) ? alice : bob;

        mockMvc.perform(get("/api/me/trophies").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code", is("FIRST_WIN")))
                .andExpect(jsonPath("$[0].completed", is(true)))
                .andExpect(jsonPath("$[0].claimed", is(false)))
                .andExpect(jsonPath("$[0].progress", is(1)))
                .andExpect(jsonPath("$[0].target", is(1)))
                .andExpect(jsonPath("$[0].rewardCredits", is(50)))
                .andExpect(jsonPath("$[1].code", is("WIN_5_MATCHES")))
                .andExpect(jsonPath("$[1].completed", is(false)));

        long trophyMovementsBefore = trophyMovementCount(winnerId);
        long balanceBefore = balanceOf(winnerId);

        mockMvc.perform(post("/api/me/trophies/FIRST_WIN/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is("FIRST_WIN")))
                .andExpect(jsonPath("$.completed", is(true)))
                .andExpect(jsonPath("$.claimed", is(true)))
                .andExpect(jsonPath("$.claimedAt").isNotEmpty())
                .andExpect(jsonPath("$.rewardCredits", is(50)));

        mockMvc.perform(get("/api/me/credits").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance", is((int) (balanceBefore + 50))))
                .andExpect(jsonPath("$.movements[0].type", is("TROPHY")))
                .andExpect(jsonPath("$.movements[0].amount", is(50)))
                .andExpect(jsonPath("$.movements[0].reference", is("Prima vittoria")));

        mockMvc.perform(get("/api/me/trophies").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].claimed", is(true)));

        assertEquals(trophyMovementsBefore + 1, trophyMovementCount(winnerId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_trophy WHERE user_id = ?", Integer.class, winnerId));
    }

    @Test
    void aTrophyCannotBeClaimedTwiceBeforeCompletionOrWithAnUnknownCode() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceNick = "tr2_alice_" + suffix;
        String bobNick = "tr2_bob_" + suffix;
        String alice = TestUsers.registerAndLogin(mockMvc, aliceNick);
        String bob = TestUsers.registerAndLogin(mockMvc, bobNick);

        long winnerId = playUntilSomeoneWins(alice, bobNick, bob);
        String winner = winnerId == userIdOf(aliceNick) ? alice : bob;

        mockMvc.perform(post("/api/me/trophies/FIRST_WIN/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/me/trophies/FIRST_WIN/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/me/trophies/WIN_5_MATCHES/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/me/trophies/UNKNOWN_CODE/claim").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isNotFound());

        assertEquals(1, trophyMovementCount(winnerId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_trophy WHERE user_id = ?", Integer.class, winnerId));

        mockMvc.perform(get("/api/me/trophies").header(HttpHeaders.AUTHORIZATION, winner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].claimed", hasItem(true)))
                .andExpect(jsonPath("$[*].claimed").value(hasSize(4)));
    }

    @Test
    void trophiesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/me/trophies")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/me/trophies/FIRST_WIN/claim")).andExpect(status().isUnauthorized());
    }

    private long playUntilSomeoneWins(String challengerToken, String opponentNick, String opponentToken)
            throws Exception {
        long challengerDeck = createDeck(challengerToken);
        long opponentDeck = createDeck(opponentToken);
        for (int attempt = 0; attempt < 5; attempt++) {
            long matchId = playMatch(challengerToken, opponentNick, challengerDeck, opponentToken, opponentDeck);
            Long winnerId = jdbcTemplate.queryForObject(
                    "SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);
            if (winnerId != null) {
                return winnerId;
            }
        }
        throw new AssertionError("No finished match had a winner after 5 attempts");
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

    private int trophyMovementCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_transaction WHERE user_id = ? AND type = 'TROPHY'", Integer.class,
                userId);
    }

    private long balanceOf(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM credit_transaction WHERE user_id = ?", Long.class, userId);
    }
}
