package it.fightersprogram;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import it.fightersprogram.config.ClockConfig;
import it.fightersprogram.progression.DailyChallengeAssigner;
import it.fightersprogram.progression.DailyChallengeCatalog;
import it.fightersprogram.progression.DailyChallengeTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(DailyChallengeApiTest.SharedClockConfig.class)
class DailyChallengeApiTest {

    private static final String CHALLENGES = "/api/me/daily-challenges";
    private static final String CREDITS = "/api/me/credits";
    // Fixed instant in the middle of a Rome day: 2026-11-22, 11:00 CET, far from midnight.
    static final Instant START = Instant.parse("2026-11-22T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DailyChallengeAssigner dailyChallengeAssigner;

    @Autowired
    private DailyChallengeCatalog dailyChallengeCatalog;

    private final MutableClock clock = SharedClockConfig.CLOCK;

    @BeforeEach
    void startOnAFixedRomeDay() {
        clock.setInstant(START);
    }

    @Test
    void theChallengesStayTheSameWithinTheDayAndReadingHasNoSideEffects() throws Exception {
        Player player = registerPlayer("dca_stable_");
        LocalDate today = LocalDate.now(clock);

        Map<String, Object> first = challenges(player.token());
        clock.advance(Duration.ofHours(12)); // 23:00 in Rome: still the same game day
        Map<String, Object> second = challenges(player.token());

        assertEquals(first, second);
        assertEquals("2026-11-22", first.get("date"));
        assertEquals(OffsetDateTime.parse("2026-11-23T00:00:00+01:00"),
                OffsetDateTime.parse((String) first.get("resetsAt")));
        assertEquals(dailyChallengeAssigner.challengesFor(player.id(), today).size(), challengesList(first).size());
        for (Map<String, Object> challenge : challengesList(first)) {
            assertEquals(Set.of("code", "description", "progress", "target", "completed", "claimed", "rewardCredits"),
                    challenge.keySet());
            assertEquals(0, ((Number) challenge.get("progress")).intValue());
            assertFalse((Boolean) challenge.get("completed"));
            assertFalse((Boolean) challenge.get("claimed"));
        }
        assertEquals(0, progressRowCount(player.id(), today), "reading the list must not create progress rows");
        assertEquals(0, dailyChallengeMovementCount(player.id()), "reading the list must not pay credits");
    }

    @Test
    void aCompletedChallengePaysTheRewardOnceAndTheCreditShowsUp() throws Exception {
        Player player = registerPlayer("dca_claim_");
        DailyChallengeTemplate target = assigned(player.id()).get(0);
        complete(player.id(), target, target.target());
        long balanceBefore = balanceOf(player.token());

        Map<String, Object> updated = claim(player.token(), target.code());

        Map<String, Object> claimed = challengeOf(updated, target.code());
        assertEquals(target.target(), ((Number) claimed.get("progress")).intValue());
        assertTrue((Boolean) claimed.get("completed"));
        assertTrue((Boolean) claimed.get("claimed"));
        for (Map<String, Object> other : challengesList(updated)) {
            if (!target.code().equals(other.get("code"))) {
                assertFalse((Boolean) other.get("claimed"), "only the claimed challenge is marked as claimed");
            }
        }

        mockMvc.perform(get(CREDITS).header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance", is((int) (balanceBefore + target.rewardCredits()))))
                .andExpect(jsonPath("$.movements[0].type", is("DAILY_CHALLENGE")))
                .andExpect(jsonPath("$.movements[0].amount", is(target.rewardCredits())))
                .andExpect(jsonPath("$.movements[0].reference", is(target.description())));
        assertEquals(1, dailyChallengeMovementCount(player.id()));
    }

    @Test
    void aChallengeNotAssignedTodayCannotBeClaimed() throws Exception {
        Player player = registerPlayer("dca_other_");
        Set<String> assigned = assigned(player.id()).stream()
                .map(DailyChallengeTemplate::code)
                .collect(Collectors.toSet());
        DailyChallengeTemplate notAssigned = dailyChallengeCatalog.all().stream()
                .filter(template -> !assigned.contains(template.code()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected a catalog challenge that is not assigned today"));

        mockMvc.perform(post(CHALLENGES + "/" + notAssigned.code() + "/claim")
                .header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(CHALLENGES + "/NO_SUCH_CHALLENGE/claim")
                .header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isNotFound());
        assertEquals(0, dailyChallengeMovementCount(player.id()));
    }

    @Test
    void anIncompleteChallengeCannotBeClaimed() throws Exception {
        Player player = registerPlayer("dca_early_");
        List<DailyChallengeTemplate> assigned = assigned(player.id());
        DailyChallengeTemplate started = assigned.stream()
                .filter(template -> template.target() > 1)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected an assigned challenge with a target above one"));
        complete(player.id(), started, started.target() - 1);

        mockMvc.perform(post(CHALLENGES + "/" + started.code() + "/claim")
                .header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isConflict());

        DailyChallengeTemplate untouched = assigned.stream()
                .filter(template -> !started.code().equals(template.code()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Expected another assigned challenge without progress"));
        mockMvc.perform(post(CHALLENGES + "/" + untouched.code() + "/claim")
                .header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isConflict());

        assertEquals(0, dailyChallengeMovementCount(player.id()));
    }

    @Test
    void aSecondClaimOnTheSameDayPaysNothing() throws Exception {
        Player player = registerPlayer("dca_twice_");
        DailyChallengeTemplate target = assigned(player.id()).get(0);
        complete(player.id(), target, target.target());
        claim(player.token(), target.code());

        mockMvc.perform(post(CHALLENGES + "/" + target.code() + "/claim")
                .header(HttpHeaders.AUTHORIZATION, player.token()))
                .andExpect(status().isConflict());

        assertTrue((Boolean) challengeOf(challenges(player.token()), target.code()).get("claimed"));
        assertEquals(1, dailyChallengeMovementCount(player.id()));
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get(CHALLENGES)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(CHALLENGES + "/PLAY_1/claim")).andExpect(status().isUnauthorized());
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

    private long balanceOf(String token) throws Exception {
        String body = mockMvc.perform(get(CREDITS).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.balance")).longValue();
    }

    private Player registerPlayer(String prefix) throws Exception {
        String nickname = prefix + UUID.randomUUID().toString().substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        return new Player(nickname, token, userIdOf(nickname));
    }

    private List<DailyChallengeTemplate> assigned(long userId) {
        return dailyChallengeAssigner.challengesFor(userId, LocalDate.now(clock));
    }

    private void complete(long userId, DailyChallengeTemplate challenge, int progress) {
        jdbcTemplate.update("""
                INSERT INTO daily_challenge_progress (user_id, challenge_date, template_code, progress)
                VALUES (?, ?, ?, ?)
                """, userId, LocalDate.now(clock), challenge.code(), progress);
    }

    private long userIdOf(String nickname) {
        return jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE nickname = ?", Long.class, nickname);
    }

    private int progressRowCount(long userId, LocalDate date) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM daily_challenge_progress WHERE user_id = ? AND challenge_date = ?
                """, Integer.class, userId, date);
    }

    private int dailyChallengeMovementCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_transaction WHERE user_id = ? AND type = 'DAILY_CHALLENGE'",
                Integer.class, userId);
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

    private record Player(String nickname, String token, long id) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SharedClockConfig {

        static final MutableClock CLOCK = new MutableClock(START, ClockConfig.GAME_ZONE);

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}

@SpringBootTest
@AutoConfigureMockMvc
@Import(DailyChallengeApiTest.SharedClockConfig.class)
class DailyChallengeClaimConcurrencyTest {

    private static final int TIMEOUT_SECONDS = 5;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DailyChallengeAssigner dailyChallengeAssigner;

    private final MutableClock clock = DailyChallengeApiTest.SharedClockConfig.CLOCK;

    @BeforeEach
    void startOnAFixedRomeDay() {
        clock.setInstant(DailyChallengeApiTest.START);
    }

    @RepeatedTest(10)
    void twoSimultaneousClaimsGiveOneSuccessAndOneConflictAndOneMovement() throws Exception {
        String nickname = "dcc" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        long userId = userIdOf(nickname);
        DailyChallengeTemplate target = dailyChallengeAssigner.challengesFor(userId, LocalDate.now(clock)).get(0);
        jdbcTemplate.update("""
                INSERT INTO daily_challenge_progress (user_id, challenge_date, template_code, progress)
                VALUES (?, ?, ?, ?)
                """, userId, LocalDate.now(clock), target.code(), target.target());

        List<Integer> statuses = runTogether(
                () -> claimStatus(token, target.code()),
                () -> claimStatus(token, target.code()));

        assertTrue(statuses.contains(200), statuses.toString());
        assertTrue(statuses.contains(409), statuses.toString());
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM daily_challenge_progress
                WHERE user_id = ? AND challenge_date = ? AND template_code = ? AND claimed_at IS NOT NULL
                """, Integer.class, userId, LocalDate.now(clock), target.code()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_transaction WHERE user_id = ? AND type = 'DAILY_CHALLENGE'",
                Integer.class, userId));
        assertEquals(target.rewardCredits(), jdbcTemplate.queryForObject(
                "SELECT amount FROM credit_transaction WHERE user_id = ? AND type = 'DAILY_CHALLENGE'",
                Integer.class, userId));
    }

    private int claimStatus(String token, String code) throws Exception {
        return mockMvc.perform(post("/api/me/daily-challenges/" + code + "/claim")
                .header(HttpHeaders.AUTHORIZATION, token)).andReturn().getResponse().getStatus();
    }

    private long userIdOf(String nickname) {
        return jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE nickname = ?", Long.class, nickname);
    }

    private List<Integer> runTogether(Callable<Integer> first, Callable<Integer> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        }
    }
}
