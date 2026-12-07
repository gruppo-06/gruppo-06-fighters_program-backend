package it.fightersprogram;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import jakarta.persistence.EntityManager;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
@Transactional
class FriendProfileApiTest {

    private static final String ALICE = "fp_alice";
    private static final String BOB = "fp_bob";
    private static final String CAROL = "fp_carol";
    private static final OffsetDateTime FIRST_DAY = OffsetDateTime.parse("2026-01-01T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private String alice;
    private String bob;
    private String carol;

    @BeforeEach
    void threePlayers() throws Exception {
        alice = TestUsers.registerAndLogin(mockMvc, ALICE);
        bob = TestUsers.registerAndLogin(mockMvc, BOB);
        carol = TestUsers.registerAndLogin(mockMvc, CAROL);
    }

    @Test
    void aFriendsProfileShowsTheirRecordTheirRecentMatchesAndTheDecksTheyUse() throws Exception {
        becomeFriends(alice, bob, BOB);
        long aliceDeck = createDeck(alice, "Alice main");
        long carolDeck = createDeck(carol, "Carol main");
        long bobMain = createDeck(bob, "Bob main");
        long bobSpare = createDeck(bob, "Bob spare");
        long bobBeatsAlice = playedMatch(bob, bobMain, alice, ALICE, aliceDeck);
        long carolBeatsBob = playedMatch(carol, carolDeck, bob, BOB, bobMain);
        long bobDrawsCarol = playedMatch(bob, bobSpare, carol, CAROL, carolDeck);
        settle(bobBeatsAlice, BOB, 0);
        settle(carolBeatsBob, CAROL, 1);
        settle(bobDrawsCarol, null, 2);

        profile(alice, BOB)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname", is(BOB)))
                .andExpect(jsonPath("$.friendsSince").isNotEmpty())
                .andExpect(jsonPath("$.stats.played", is(3)))
                .andExpect(jsonPath("$.stats.wins", is(1)))
                .andExpect(jsonPath("$.stats.losses", is(1)))
                .andExpect(jsonPath("$.stats.draws", is(1)))
                .andExpect(jsonPath("$.stats.winRate", is(33)))
                .andExpect(jsonPath("$.stats.winStreak", is(0)))
                .andExpect(jsonPath("$.headToHead.played", is(1)))
                .andExpect(jsonPath("$.headToHead.wins", is(0)))
                .andExpect(jsonPath("$.headToHead.losses", is(1)))
                .andExpect(jsonPath("$.recentMatches[*].opponentNickname", contains(CAROL, CAROL, ALICE)))
                .andExpect(jsonPath("$.recentMatches[*].result", contains("DRAW", "LOSS", "WIN")))
                .andExpect(jsonPath("$.recentMatches[0].finishedAt").isNotEmpty())
                .andExpect(jsonPath("$.decks[*].name", contains("Bob main", "Bob spare")))
                .andExpect(jsonPath("$.decks[0].id", is((int) bobMain)))
                .andExpect(jsonPath("$.decks[0].matchesPlayed", is(2)))
                .andExpect(jsonPath("$.decks[0].wins", is(1)))
                .andExpect(jsonPath("$.decks[0].cardCount", is(10)))
                .andExpect(jsonPath("$.decks[0].cards", hasSize(10)))
                .andExpect(jsonPath("$.decks[0].cards[0].name").isNotEmpty())
                .andExpect(jsonPath("$.decks[0].cards[0].vel").isNumber())
                .andExpect(jsonPath("$.decks[0].cards[0].crt").isNumber())
                .andExpect(jsonPath("$.decks[1].matchesPlayed", is(1)))
                .andExpect(jsonPath("$.decks[1].wins", is(0)));
    }

    @Test
    void theMostPlayedDecksComeFirst() throws Exception {
        becomeFriends(alice, bob, BOB);
        long carolDeck = createDeck(carol, "Carol main");
        createDeck(bob, "Bob unused");
        long bobFavourite = createDeck(bob, "Bob favourite");
        playedMatch(bob, bobFavourite, carol, CAROL, carolDeck);

        profile(alice, BOB)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decks[*].name", contains("Bob favourite", "Bob unused")));
    }

    @Test
    void aFriendWithoutMatchesHasAnEmptyRecord() throws Exception {
        becomeFriends(alice, bob, BOB);

        profile(bob, ALICE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname", is(ALICE)))
                .andExpect(jsonPath("$.stats.played", is(0)))
                .andExpect(jsonPath("$.stats.winRate", is(0)))
                .andExpect(jsonPath("$.headToHead.played", is(0)))
                .andExpect(jsonPath("$.recentMatches", empty()))
                .andExpect(jsonPath("$.decks", empty()));
    }

    @Test
    void onlyTheLatestFiveMatchesAreListed() throws Exception {
        becomeFriends(alice, bob, BOB);
        long bobDeck = createDeck(bob, "Bob main");
        long carolDeck = createDeck(carol, "Carol main");
        for (int i = 0; i < 6; i++) {
            playedMatch(bob, bobDeck, carol, CAROL, carolDeck);
        }

        profile(alice, BOB)
                .andExpect(jsonPath("$.stats.played", is(6)))
                .andExpect(jsonPath("$.recentMatches", hasSize(5)))
                .andExpect(jsonPath("$.decks[0].matchesPlayed", is(6)));
    }

    @Test
    void aStrangersProfileIsNotFound() throws Exception {
        profile(alice, CAROL)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code", is("NOT_FOUND")));
    }

    @Test
    void aPendingRequestDoesNotOpenTheProfile() throws Exception {
        sendRequest(alice, BOB);

        profile(alice, BOB).andExpect(status().isNotFound());
        profile(bob, ALICE).andExpect(status().isNotFound());
    }

    @Test
    void anUnknownNicknameIsNotFound() throws Exception {
        profile(alice, "fp_nobody").andExpect(status().isNotFound());
    }

    @Test
    void theProfileNeedsAToken() throws Exception {
        mockMvc.perform(get("/api/me/friends/" + BOB + "/profile"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions profile(String token, String nickname) throws Exception {
        return mockMvc.perform(get("/api/me/friends/" + nickname + "/profile")
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private void becomeFriends(String requester, String addressee, String addresseeNickname) throws Exception {
        long requestId = idOf(sendRequest(requester, addresseeNickname).andReturn().getResponse()
                .getContentAsString());
        mockMvc.perform(post("/api/me/friends/requests/" + requestId + "/accept")
                .header(HttpHeaders.AUTHORIZATION, addressee)).andExpect(status().isOk());
    }

    private ResultActions sendRequest(String token, String nickname) throws Exception {
        return mockMvc.perform(post("/api/me/friends/requests").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\": \"%s\"}".formatted(nickname)))
                .andExpect(status().isCreated());
    }

    private long createDeck(String token, String name) throws Exception {
        return idOf(mockMvc.perform(post("/api/me/decks").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestDecks.body(jdbcTemplate, token, name, TestDecks.starterDeck(jdbcTemplate))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private long playedMatch(String challenger, long challengerDeck, String opponent, String opponentNickname,
            long opponentDeck) throws Exception {
        long matchId = idOf(mockMvc.perform(post("/api/matches").header(HttpHeaders.AUTHORIZATION, challenger)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opponentNickname\": \"%s\", \"deckId\": %d}"
                                .formatted(opponentNickname, challengerDeck)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        mockMvc.perform(post("/api/matches/" + matchId + "/accept").header(HttpHeaders.AUTHORIZATION, opponent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\": %d}".formatted(opponentDeck)))
                .andExpect(status().isOk());
        return matchId;
    }

    private void settle(long matchId, String winnerNickname, int dayOffset) {
        entityManager.flush();
        jdbcTemplate.update("""
                UPDATE match SET finished_at = ?,
                    winner_id = (SELECT id FROM app_user WHERE nickname = ?)
                WHERE id = ?
                """, FIRST_DAY.plusDays(dayOffset), winnerNickname, matchId);
        entityManager.clear();
    }

    private static long idOf(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
