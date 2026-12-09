package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
import it.fightersprogram.progression.DailyChallengeAssigner;
import it.fightersprogram.progression.DailyChallengeTemplate;
import it.fightersprogram.progression.DailyChallengeType;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
@Import(DailyChallengeDayChangeTest.SharedClockConfig.class)
class DailyChallengeDayChangeTest {

    private static final String CHALLENGES = "/api/me/daily-challenges";
    private static final String MATCHES = "/api/matches";
    // 2026-11-22 at 23:50 in Rome: ten minutes before the game day changes.
    private static final Instant BEFORE_MIDNIGHT = Instant.parse("2026-11-22T22:50:00Z");
    private static final LocalDate EVENING_DAY = LocalDate.of(2026, 11, 22);
    private static final LocalDate NEXT_DAY = LocalDate.of(2026, 11, 23);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DailyChallengeAssigner dailyChallengeAssigner;

    private final MutableClock clock = SharedClockConfig.CLOCK;

    @BeforeEach
    void startTenMinutesBeforeMidnight() {
        clock.setInstant(BEFORE_MIDNIGHT);
    }

    @BeforeEach
    void resetDailyChallengeState() {
        jdbcTemplate.update("DELETE FROM daily_challenge_progress");
        jdbcTemplate.update("DELETE FROM processed_match");
    }

    @Test
    void atMidnightTheListBecomesTheNewDaysOneAndYesterdaysChallengeCannotBeClaimed() throws Exception {
        Player player = registerPlayerWithAChallengeOnlyOnTheEveningDay("dcc_evening_");
        DailyChallengeTemplate eveningChallenge = eveningOnlyChallengeOf(player);
        complete(player.id(), eveningChallenge, EVENING_DAY);
        assertTrue((Boolean) challengeOf(challenges(player.token()), eveningChallenge.code()).get("completed"));

        clock.advance(Duration.ofMinutes(20)); // 00:10 in Rome: the game day has changed

        Map<String, Object> newDay = challenges(player.token());
        assertEquals(NEXT_DAY.toString(), newDay.get("date"));
        assertEquals(OffsetDateTime.parse("2026-11-24T00:00:00+01:00"),
                OffsetDateTime.parse((String) newDay.get("resetsAt")));
        assertEquals(templateCodes(dailyChallengeAssigner.challengesFor(player.id(), NEXT_DAY)), viewCodes(newDay));
        for (Map<String, Object> challenge : challengesList(newDay)) {
            assertEquals(0, ((Number) challenge.get("progress")).intValue(),
                    "the new day starts without the progress of the evening day");
            assertFalse((Boolean) challenge.get("completed"));
            assertFalse((Boolean) challenge.get("claimed"));
        }

        mockMvc.perform(post(CHALLENGES + "/" + eveningChallenge.code() + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isNotFound());
        assertEquals(0, dailyChallengeMovementCount(player.id()), "a refused claim pays nothing");
        assertEquals(0, claimedRowCount(player.id(), EVENING_DAY, eveningChallenge.code()),
                "the refused claim does not mark the challenge of the evening day as claimed");
    }

    @Test
    void tenMinutesBeforeMidnightTheChallengeOfTheRunningDayIsStillClaimable() throws Exception {
        Player player = registerPlayer("dcc_last_");
        DailyChallengeTemplate challenge = assigned(player.id(), EVENING_DAY).get(0);
        complete(player.id(), challenge, EVENING_DAY);

        Map<String, Object> updated = claim(player.token(), challenge.code());

        assertTrue((Boolean) challengeOf(updated, challenge.code()).get("claimed"));
        assertEquals(1, dailyChallengeMovementCount(player.id()));
    }

    @Test
    void aMatchFinishedAfterMidnightCountsForTheNewDayAndNotForTheEveningDay() throws Exception {
        Player alice = registerPlayerWithPlayChallengesOnBothDays("dcc_alice_");
        Player bob = registerPlayerWithPlayChallengesOnBothDays("dcc_bob_");

        long eveningMatch = challenge(alice, bob);
        long lateMatch = challenge(alice, bob);
        accept(bob, eveningMatch); // finishes at 23:50 on the evening day

        assertMatchCountedForDay(eveningMatch, EVENING_DAY, alice, bob);
        assertPlayProgressShown(alice, EVENING_DAY);
        assertPlayProgressShown(bob, EVENING_DAY);

        clock.advance(Duration.ofMinutes(20)); // 00:10 in Rome: the game day has changed
        accept(bob, lateMatch); // the challenge of the evening day finishes on the new day

        assertMatchCountedForDay(lateMatch, NEXT_DAY, alice, bob);
        assertMatchCountedForDay(eveningMatch, EVENING_DAY, alice, bob); // the evening day keeps only its own match
        assertPlayProgressShown(alice, NEXT_DAY);
        assertPlayProgressShown(bob, NEXT_DAY);

        clock.setInstant(BEFORE_MIDNIGHT);
        assertPlayProgressShown(alice, EVENING_DAY);
        assertPlayProgressShown(bob, EVENING_DAY);
    }

    private void assertMatchCountedForDay(long matchId, LocalDate day, Player alice, Player bob) {
        Long winnerId = jdbcTemplate.queryForObject("SELECT winner_id FROM match WHERE id = ?", Long.class, matchId);
        assertDayProgress(alice, day, Objects.equals(winnerId, alice.id()));
        assertDayProgress(bob, day, Objects.equals(winnerId, bob.id()));
    }

    private void assertDayProgress(Player player, LocalDate day, boolean wonThatDaysMatch) {
        for (DailyChallengeTemplate challenge : assigned(player.id(), day)) {
            Integer progress = progressRow(player.id(), day, challenge.code());
            int expected = switch (challenge.type()) {
                case PLAY_MATCHES -> 1;
                case WIN_MATCHES -> wonThatDaysMatch ? 1 : 0;
            };
            if (expected == 0) {
                assertNull(progress, "the challenge " + challenge.code() + " of " + player.nickname()
                        + " must not advance on " + day);
            } else {
                assertEquals(expected, progress, "the challenge " + challenge.code() + " of " + player.nickname()
                        + " on " + day);
            }
        }
    }

    private void assertPlayProgressShown(Player player, LocalDate day) throws Exception {
        Map<String, Object> view = challenges(player.token());
        assertFalse(playChallenges(player.id(), day).isEmpty(), "the player needs a play challenge on " + day);
        assertEquals(day.toString(), view.get("date"));
        for (DailyChallengeTemplate playChallenge : playChallenges(player.id(), day)) {
            assertEquals(1, ((Number) challengeOf(view, playChallenge.code()).get("progress")).intValue(),
                    "the play challenge " + playChallenge.code() + " shows the match of " + day);
        }
    }

    private Player registerPlayer(String prefix) throws Exception {
        String nickname = prefix + UUID.randomUUID().toString().substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        return new Player(nickname, token, userIdOf(nickname), createDeck(token));
    }

    private Player registerPlayerWithAChallengeOnlyOnTheEveningDay(String prefix) throws Exception {
        for (int attempt = 1; attempt <= 10; attempt++) {
            String nickname = prefix + UUID.randomUUID().toString().substring(0, 8);
            String token = TestUsers.registerAndLogin(mockMvc, nickname);
            long id = userIdOf(nickname);
            Set<String> nextDayCodes = Set.copyOf(templateCodes(assigned(id, NEXT_DAY)));
            boolean hasEveningOnlyChallenge = assigned(id, EVENING_DAY).stream()
                    .anyMatch(challenge -> !nextDayCodes.contains(challenge.code()));
            if (hasEveningOnlyChallenge) {
                return new Player(nickname, token, id, createDeck(token));
            }
        }
        throw new AssertionError("No player was assigned an evening challenge that the new day does not have");
    }

    private Player registerPlayerWithPlayChallengesOnBothDays(String prefix) throws Exception {
        for (int attempt = 1; attempt <= 10; attempt++) {
            String nickname = prefix + UUID.randomUUID().toString().substring(0, 8);
            String token = TestUsers.registerAndLogin(mockMvc, nickname);
            long id = userIdOf(nickname);
            if (!playChallenges(id, EVENING_DAY).isEmpty() && !playChallenges(id, NEXT_DAY).isEmpty()) {
                return new Player(nickname, token, id, createDeck(token));
            }
        }
        throw new AssertionError("No player was assigned a play challenge on both the evening and the next day");
    }

    private DailyChallengeTemplate eveningOnlyChallengeOf(Player player) {
        Set<String> nextDayCodes = Set.copyOf(templateCodes(assigned(player.id(), NEXT_DAY)));
        return assigned(player.id(), EVENING_DAY).stream()
                .filter(challenge -> !nextDayCodes.contains(challenge.code()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected an evening challenge that the new day does not have"));
    }

    private List<DailyChallengeTemplate> assigned(long userId, LocalDate day) {
        return dailyChallengeAssigner.challengesFor(userId, day);
    }

    private List<DailyChallengeTemplate> playChallenges(long userId, LocalDate day) {
        return assigned(userId, day).stream()
                .filter(challenge -> challenge.type() == DailyChallengeType.PLAY_MATCHES)
                .toList();
    }

    private void complete(long userId, DailyChallengeTemplate challenge, LocalDate day) {
        jdbcTemplate.update("""
                INSERT INTO daily_challenge_progress (user_id, challenge_date, template_code, progress)
                VALUES (?, ?, ?, ?)
                """, userId, day, challenge.code(), challenge.target());
    }

    private Map<String, Object> challenges(String token) throws Exception {
        String body = mockMvc.perform(get(CHALLENGES).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$");
    }

    private Map<String, Object> claim(String token, String code) throws Exception {
        String body = mockMvc.perform(post(CHALLENGES + "/" + code + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$");
    }

    private long challenge(Player challenger, Player opponent) throws Exception {
        String body = mockMvc.perform(post(MATCHES)
                        .header(HttpHeaders.AUTHORIZATION, challenger.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opponentNickname\": \"%s\", \"deckId\": %d}"
                                .formatted(opponent.nickname(), challenger.deckId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void accept(Player opponent, long matchId) throws Exception {
        mockMvc.perform(post(MATCHES + "/" + matchId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, opponent.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deckId\": %d}".formatted(opponent.deckId())))
                .andExpect(status().isOk());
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

    private Integer progressRow(long userId, LocalDate day, String code) {
        List<Integer> rows = jdbcTemplate.queryForList("""
                SELECT progress FROM daily_challenge_progress
                WHERE user_id = ? AND challenge_date = ? AND template_code = ?
                """, Integer.class, userId, day, code);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private int claimedRowCount(long userId, LocalDate day, String code) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM daily_challenge_progress
                WHERE user_id = ? AND challenge_date = ? AND template_code = ? AND claimed_at IS NOT NULL
                """, Integer.class, userId, day, code);
    }

    private int dailyChallengeMovementCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_transaction WHERE user_id = ? AND type = 'DAILY_CHALLENGE'",
                Integer.class, userId);
    }

    private static List<String> templateCodes(List<DailyChallengeTemplate> templates) {
        return templates.stream().map(DailyChallengeTemplate::code).toList();
    }

    private static List<String> viewCodes(Map<String, Object> view) {
        return challengesList(view).stream().map(challenge -> (String) challenge.get("code")).toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> challengesList(Map<String, Object> view) {
        return (List<Map<String, Object>>) view.get("challenges");
    }

    private static Map<String, Object> challengeOf(Map<String, Object> view, String code) {
        return challengesList(view).stream()
                .filter(challenge -> code.equals(challenge.get("code")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Daily challenge " + code + " not found in " + view));
    }

    private record Player(String nickname, String token, long id, long deckId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SharedClockConfig {

        static final MutableClock CLOCK = new MutableClock(BEFORE_MIDNIGHT, ClockConfig.GAME_ZONE);

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}
