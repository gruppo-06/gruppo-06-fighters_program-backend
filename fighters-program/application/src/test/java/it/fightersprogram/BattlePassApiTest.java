package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import it.fightersprogram.config.ClockConfig;
import it.fightersprogram.cosmetics.SkinService;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.progression.BattlePassProperties;

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
@Import(BattlePassApiTest.SharedClockConfig.class)
class BattlePassApiTest {

    private static final String BATTLE_PASS = "/api/me/battle-pass";
    private static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BattlePassProperties properties;

    @Autowired
    private SkinService skinService;

    @Autowired
    private CreditService creditService;

    private final MutableClock clock = SharedClockConfig.CLOCK;

    @BeforeEach
    void resetBattlePassState() {
        clock.setInstant(noonOf(midSeasonDate()));
        jdbcTemplate.update("DELETE FROM battle_pass_progress");
        jdbcTemplate.update("DELETE FROM battle_pass_claim");
    }

    @Test
    void theResponseDescribesTheSeasonTheProgressAndEveryLevel() throws Exception {
        Player player = registerPlayer("bpv_");

        Map<String, Object> view = battlePass(player.token());

        assertEquals(Set.of("seasonCode", "startsOn", "endsOn", "active", "xp", "level", "nextLevelXp", "levels"),
                view.keySet());
        assertEquals(properties.seasonCode(), view.get("seasonCode"));
        assertEquals(properties.startsOn().toString(), view.get("startsOn"));
        assertEquals(properties.endsOn().toString(), view.get("endsOn"));
        assertEquals(true, view.get("active"));
        assertEquals(0, ((Number) view.get("xp")).intValue());
        assertEquals(0, ((Number) view.get("level")).intValue());
        assertEquals(properties.levels().getFirst(), ((Number) view.get("nextLevelXp")).intValue());

        List<Map<String, Object>> levels = levelsOf(view);
        assertEquals(properties.levels().size(), levels.size());
        for (int index = 0; index < levels.size(); index++) {
            Map<String, Object> level = levels.get(index);
            assertEquals(Set.of("level", "requiredXp", "reward", "reached", "claimed"), level.keySet());
            assertEquals(index + 1, ((Number) level.get("level")).intValue());
            assertEquals(properties.levels().get(index), ((Number) level.get("requiredXp")).intValue());
            assertFalse((Boolean) level.get("reached"));
            assertFalse((Boolean) level.get("claimed"));
        }

        Map<String, Object> creditsReward = rewardOf(levels.get(0));
        assertEquals(Set.of("type", "amount"), creditsReward.keySet());
        assertEquals("CREDITS", creditsReward.get("type"));
        assertEquals(properties.rewardFor(1).amount(), ((Number) creditsReward.get("amount")).intValue());

        Map<String, Object> skinReward = rewardOf(levels.get(2));
        assertEquals(Set.of("type", "skin"), skinReward.keySet());
        assertEquals("SKIN", skinReward.get("type"));
        @SuppressWarnings("unchecked")
        Map<String, Object> skin = (Map<String, Object>) skinReward.get("skin");
        assertEquals(Set.of("code", "name"), skin.keySet());
        assertEquals("SK_AV_001", skin.get("code"));
        assertEquals(skinService.findByCode("SK_AV_001").name(), skin.get("name"));

        assertEquals(0, progressRowCount(player.id()), "reading the battle pass must not create a progress row");
        assertEquals(0, claimRowCount(player.id()), "reading the battle pass must not create a claim");
        assertEquals(0, battlePassMovementCount(player.id()), "reading the battle pass must not pay credits");
    }

    @Test
    void theLastLevelHasNoNextLevelXp() throws Exception {
        Player player = registerPlayer("bpl_");
        setXp(player.id(), properties.levels().getLast());

        Map<String, Object> view = battlePass(player.token());

        assertEquals(properties.levels().getLast(), ((Number) view.get("xp")).intValue());
        assertEquals(properties.levels().size(), ((Number) view.get("level")).intValue());
        assertNull(view.get("nextLevelXp"));
        assertTrue(levelsOf(view).stream().allMatch(level -> (Boolean) level.get("reached")));
    }

    @Test
    void outsideTheSeasonTheBattlePassIsInactive() throws Exception {
        clock.setInstant(noonOf(properties.startsOn().minusDays(1)));
        Player player = registerPlayer("bpi_");

        assertEquals(false, battlePass(player.token()).get("active"));
    }

    @Test
    void claimingAReachedLevelMarksItClaimedAndReturnsTheUpdatedBattlePass() throws Exception {
        Player player = registerPlayer("bpc_");
        setXp(player.id(), properties.levels().getFirst());
        long balanceBefore = creditService.balance(player.id());

        Map<String, Object> claimed = claim(player.token(), 1);

        assertEquals(properties.levels().getFirst(), ((Number) claimed.get("xp")).intValue());
        assertEquals(1, ((Number) claimed.get("level")).intValue());
        assertEquals(properties.levels().get(1), ((Number) claimed.get("nextLevelXp")).intValue());
        assertTrue((Boolean) levelOf(claimed, 1).get("reached"));
        assertTrue((Boolean) levelOf(claimed, 1).get("claimed"));
        assertFalse((Boolean) levelOf(claimed, 2).get("reached"));
        assertFalse((Boolean) levelOf(claimed, 2).get("claimed"));
        assertEquals(balanceBefore + properties.rewardFor(1).amount(), creditService.balance(player.id()));
        assertEquals(1, battlePassMovementCount(player.id()));

        Map<String, Object> reread = battlePass(player.token());
        assertTrue((Boolean) levelOf(reread, 1).get("claimed"));
        assertEquals(1, claimRowCount(player.id()));
    }

    @Test
    void replayingTheClaimWithTheSameIdempotencyKeyReturnsTheSameResponseAndPaysOnce() throws Exception {
        Player player = registerPlayer("bpr_");
        setXp(player.id(), properties.levels().getFirst());
        long balanceBefore = creditService.balance(player.id());
        String key = "battle-pass-claim-once";

        String first = claimWithKey(player.token(), 1, key);
        String replay = claimWithKey(player.token(), 1, key);

        assertEquals(first, replay);
        assertEquals(balanceBefore + properties.rewardFor(1).amount(), creditService.balance(player.id()));
        assertEquals(1, battlePassMovementCount(player.id()));
        assertEquals(1, claimRowCount(player.id()));
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get(BATTLE_PASS)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BATTLE_PASS + "/levels/1/claim")).andExpect(status().isUnauthorized());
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

    private String claimWithKey(String token, int level, String key) throws Exception {
        return mockMvc.perform(post(BATTLE_PASS + "/levels/" + level + "/claim")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .header(IDEMPOTENCY_KEY, key))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private Player registerPlayer(String prefix) throws Exception {
        String nickname = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String token = TestUsers.registerAndLogin(mockMvc, nickname);
        return new Player(token, userIdOf(nickname));
    }

    private long userIdOf(String nickname) {
        return jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE nickname = ?", Long.class, nickname);
    }

    private void setXp(long userId, int xp) {
        jdbcTemplate.update("INSERT INTO battle_pass_progress (user_id, season_code, xp) VALUES (?, ?, ?)",
                userId, properties.seasonCode(), xp);
    }

    private int progressRowCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM battle_pass_progress WHERE user_id = ?", Integer.class, userId);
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

    private LocalDate midSeasonDate() {
        long seasonDays = ChronoUnit.DAYS.between(properties.startsOn(), properties.endsOn());
        return properties.startsOn().plusDays(seasonDays / 2);
    }

    private static Instant noonOf(LocalDate date) {
        return ZonedDateTime.of(date, LocalTime.NOON, ClockConfig.GAME_ZONE).toInstant();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> levelsOf(Map<String, Object> view) {
        return (List<Map<String, Object>>) view.get("levels");
    }

    private static Map<String, Object> levelOf(Map<String, Object> view, int level) {
        return levelsOf(view).stream()
                .filter(entry -> ((Number) entry.get("level")).intValue() == level)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Battle pass level " + level + " not found in " + view));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> rewardOf(Map<String, Object> level) {
        return (Map<String, Object>) level.get("reward");
    }

    private record Player(String token, long id) {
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
