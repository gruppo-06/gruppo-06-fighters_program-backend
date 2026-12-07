package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
import it.fightersprogram.progression.DailyChallengeAssigner;
import it.fightersprogram.progression.DailyChallengeTemplate;
import it.fightersprogram.progression.DailyChallengeType;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
class DailyChallengeProgressTest {

    private static final String DAILY_CHALLENGES_CONSUMER = "daily-challenges";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private DailyChallengeAssigner dailyChallengeAssigner;

    @Autowired
    private Clock clock;

    @BeforeEach
    void resetDailyChallengeState() {
        jdbcTemplate.update("DELETE FROM daily_challenge_progress");
        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = ?", DAILY_CHALLENGES_CONSUMER);
    }

    @Test
    void aFinishedMatchAdvancesThePlayChallengesOfBothPlayersAndTheWinChallengesOfTheWinner() throws Exception {
        Player alice = registerPlayerWithPlayAndWinChallenges("dca");
        Player bob = registerPlayerWithPlayAndWinChallenges("dcb");

        long matchId = playMatch(alice, bob);

        Long winnerId = winnerOf(matchId);
        if (winnerId == null) {
            assertOnlyPlayChallengesAdvanced(alice, progressRows(alice.id()));
            assertOnlyPlayChallengesAdvanced(bob, progressRows(bob.id()));
        } else {
            Player winner = winnerId == alice.id() ? alice : bob;
            Player loser = winnerId == alice.id() ? bob : alice;
            assertEveryChallengeAdvanced(winner, progressRows(winner.id()));
            assertOnlyPlayChallengesAdvanced(loser, progressRows(loser.id()));
        }
    }

    @Test
    void aDecidedMatchAdvancesTheWinChallengesOfTheWinnerOnly() throws Exception {
        Player alice = registerPlayerWithPlayAndWinChallenges("dcd");
        Player bob = registerPlayerWithPlayAndWinChallenges("dcc");

        long matchId = playMatch(alice, bob);
        // The simulated winner is random: the event is replayed with a decided winner to check the win branch.
        replayMatchFinished(matchId, alice.id(), bob.id(), alice.id());

        assertEveryChallengeAdvanced(alice, progressRows(alice.id()));
        assertOnlyPlayChallengesAdvanced(bob, progressRows(bob.id()));
    }

    @Test
    void aDrawAdvancesOnlyThePlayChallenges() throws Exception {
        Player alice = registerPlayerWithPlayAndWinChallenges("dcf");
        Player bob = registerPlayerWithPlayAndWinChallenges("dce");

        long matchId = playMatch(alice, bob);
        replayMatchFinished(matchId, alice.id(), bob.id(), null);

        assertOnlyPlayChallengesAdvanced(alice, progressRows(alice.id()));
        assertOnlyPlayChallengesAdvanced(bob, progressRows(bob.id()));
    }

    @Test
    void progressNeverExceedsTheTarget() throws Exception {
        Player alice = registerPlayerWithPlayAndWinChallenges("dcg");
        Player bob = registerPlayerWithPlayAndWinChallenges("dch");

        // More matches than the highest target of the catalog, so every played challenge reaches its cap.
        int matches = 6;
        for (int played = 0; played < matches; played++) {
            playMatch(alice, bob);
        }

        boolean capped = false;
        for (Player player : List.of(alice, bob)) {
            int played = playedMatches(player.id());
            int won = wonMatches(player.id());
            Map<String, Integer> rows = progressRows(player.id());
            for (DailyChallengeTemplate challenge : assignedChallenges(player.id())) {
                int reached = challenge.type() == DailyChallengeType.PLAY_MATCHES ? played : won;
                int expected = Math.min(challenge.target(), reached);
                if (expected == 0) {
                    assertFalse(rows.containsKey(challenge.code()),
                            "challenge " + challenge.code() + " must not advance without wins");
                } else {
                    assertEquals(expected, rows.get(challenge.code()),
                            "challenge " + challenge.code() + " is capped at its target");
                }
                assertTrue(rows.get(challenge.code()) == null || rows.get(challenge.code()) <= challenge.target(),
                        "challenge " + challenge.code() + " never goes beyond its target");
                capped = capped || reached > challenge.target();
            }
        }
        assertTrue(capped, "the played matches go beyond the target of a challenge");
    }

    @Test
    void theSameMatchFinishedEventCountsOnlyOnce() throws Exception {
        Player alice = registerPlayerWithPlayAndWinChallenges("dci");
        Player bob = registerPlayerWithPlayAndWinChallenges("dcj");

        long matchId = playMatch(alice, bob);
        // The claim of the listener is released to replay the event: only the first one may count.
        jdbcTemplate.update("DELETE FROM daily_challenge_progress WHERE user_id IN (?, ?)", alice.id(), bob.id());
        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = ? AND match_id = ?",
                DAILY_CHALLENGES_CONSUMER, matchId);

        publishMatchFinished(new MatchFinished(matchId, alice.id(), bob.id(), alice.id()));
        Map<String, Integer> aliceAfterFirst = progressRows(alice.id());
        Map<String, Integer> bobAfterFirst = progressRows(bob.id());

        publishMatchFinished(new MatchFinished(matchId, alice.id(), bob.id(), alice.id()));

        assertEquals(aliceAfterFirst, progressRows(alice.id()));
        assertEquals(bobAfterFirst, progressRows(bob.id()));
        assertFalse(aliceAfterFirst.isEmpty());
        assertTrue(aliceAfterFirst.values().stream().allMatch(progress -> progress == 1),
                "a repeated event does not advance the challenges twice");
        assertTrue(assignedChallenges(alice.id()).stream().anyMatch(challenge -> challenge.target() > 1),
                "a challenge with a target above one makes a repeated count visible");
    }

    private void assertEveryChallengeAdvanced(Player player, Map<String, Integer> rows) {
        List<DailyChallengeTemplate> challenges = assignedChallenges(player.id());
        assertEquals(challenges.size(), rows.size(), "every assigned challenge of " + player.nickname() + " advances");
        for (DailyChallengeTemplate challenge : challenges) {
            assertEquals(1, rows.get(challenge.code()),
                    "the winner advances " + challenge.type() + " challenge " + challenge.code());
        }
    }

    private void assertOnlyPlayChallengesAdvanced(Player player, Map<String, Integer> rows) {
        Set<String> playCodes = assignedChallenges(player.id()).stream()
                .filter(challenge -> challenge.type() == DailyChallengeType.PLAY_MATCHES)
                .map(DailyChallengeTemplate::code)
                .collect(Collectors.toSet());
        assertEquals(playCodes, rows.keySet(),
                "only the play challenges of " + player.nickname() + " advance");
        for (String code : playCodes) {
            assertEquals(1, rows.get(code), "the play challenge " + code + " advances");
        }
    }

    private void replayMatchFinished(long matchId, long challengerId, long opponentId, Long winnerId) {
        jdbcTemplate.update("DELETE FROM daily_challenge_progress WHERE user_id IN (?, ?)", challengerId, opponentId);
        jdbcTemplate.update("DELETE FROM processed_match WHERE consumer = ? AND match_id = ?",
                DAILY_CHALLENGES_CONSUMER, matchId);
        publishMatchFinished(new MatchFinished(matchId, challengerId, opponentId, winnerId));
    }

    private void publishMatchFinished(MatchFinished event) {
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));
    }

    private Player registerPlayerWithPlayAndWinChallenges(String prefix) throws Exception {
        for (int attempt = 1; attempt <= 10; attempt++) {
            String nickname = prefix + attempt + "_" + UUID.randomUUID().toString().substring(0, 8);
            String token = TestUsers.registerAndLogin(mockMvc, nickname);
            long id = userIdOf(nickname);
            List<DailyChallengeTemplate> challenges = assignedChallenges(id);
            boolean hasPlayChallenge = challenges.stream()
                    .anyMatch(challenge -> challenge.type() == DailyChallengeType.PLAY_MATCHES);
            boolean hasWinChallenge = challenges.stream()
                    .anyMatch(challenge -> challenge.type() == DailyChallengeType.WIN_MATCHES);
            if (hasPlayChallenge && hasWinChallenge) {
                return new Player(nickname, token, id, createDeck(token));
            }
        }
        throw new AssertionError("No player was assigned both a play and a win daily challenge");
    }

    private List<DailyChallengeTemplate> assignedChallenges(long userId) {
        return dailyChallengeAssigner.challengesFor(userId, LocalDate.now(clock));
    }

    private Map<String, Integer> progressRows(long userId) {
        return jdbcTemplate.query("""
                SELECT template_code, progress FROM daily_challenge_progress
                WHERE user_id = ? AND challenge_date = ?
                """, rs -> {
            Map<String, Integer> rows = new LinkedHashMap<>();
            while (rs.next()) {
                rows.put(rs.getString("template_code"), rs.getInt("progress"));
            }
            return rows;
        }, userId, LocalDate.now(clock));
    }

    private int playedMatches(long userId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM match
                WHERE (challenger_id = ? OR opponent_id = ?) AND status = 'FINISHED'
                """, Integer.class, userId, userId);
    }

    private int wonMatches(long userId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM match WHERE winner_id = ?", Integer.class, userId);
    }

    private Long winnerOf(long matchId) {
        return jdbcTemplate.queryForObject("SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);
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
}
