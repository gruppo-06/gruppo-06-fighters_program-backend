package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import it.fightersprogram.common.error.ConflictException;
import it.fightersprogram.common.error.NotFoundException;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.progression.BattlePassProperties;
import it.fightersprogram.progression.BattlePassService;

@SpringBootTest
@AutoConfigureMockMvc
class BattlePassClaimTest {

    private static final int TIMEOUT_SECONDS = 10;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BattlePassService battlePassService;

    @Autowired
    private BattlePassProperties properties;

    @MockitoSpyBean
    private CreditService creditService;

    @Test
    void aLevelOutsideTheSeasonIsNotFound() throws Exception {
        long userId = registerUser("bpo");

        assertThrows(NotFoundException.class, () -> battlePassService.claim(userId, 0));
        assertThrows(NotFoundException.class, () -> battlePassService.claim(userId, -1));
        assertThrows(NotFoundException.class,
                () -> battlePassService.claim(userId, properties.levels().size() + 1));

        assertEquals(0, claimCount(userId));
        assertEquals(0, battlePassMovementCount(userId));
    }

    @Test
    void aLevelNotReachedYetCannotBeClaimed() throws Exception {
        long userId = registerUser("bpn");
        setXp(userId, properties.levels().getFirst() - 1);

        ConflictException ex = assertThrows(ConflictException.class, () -> battlePassService.claim(userId, 1));

        assertTrue(ex.getMessage().contains("not been reached"));
        assertEquals(0, claimCount(userId));
        assertEquals(0, battlePassMovementCount(userId));
    }

    @Test
    void claimingACreditsLevelStoresTheClaimAndPaysOnce() throws Exception {
        long userId = registerUser("bpc");
        setXp(userId, properties.levels().getFirst());
        long balanceBefore = creditService.balance(userId);

        battlePassService.claim(userId, 1);

        assertEquals(1, claimCount(userId));
        assertEquals(balanceBefore + 50, creditService.balance(userId));
        Map<String, Object> movement = jdbcTemplate.queryForMap("""
                SELECT amount, type, reference, idempotency_key
                FROM credit_transaction WHERE user_id = ? AND type = 'BATTLE_PASS'
                """, userId);
        assertEquals(50, movement.get("amount"));
        assertEquals("BATTLE_PASS", movement.get("type"));
        assertEquals("Pass battaglia livello 1", movement.get("reference"));
        assertEquals("battle-pass:" + userId + ":" + properties.seasonCode() + ":1",
                movement.get("idempotency_key"));

        ConflictException ex = assertThrows(ConflictException.class, () -> battlePassService.claim(userId, 1));

        assertTrue(ex.getMessage().contains("already been claimed"));
        assertEquals(1, claimCount(userId));
        assertEquals(1, battlePassMovementCount(userId));
        assertEquals(balanceBefore + 50, creditService.balance(userId));
    }

    @Test
    void claimingASkinLevelGrantsTheConfiguredSkin() throws Exception {
        long userId = registerUser("bps");
        setXp(userId, properties.levels().get(2));
        long skinId = skinId("SK_AV_001");

        battlePassService.claim(userId, 3);

        assertEquals(1, claimCount(userId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_skin WHERE user_id = ? AND skin_id = ?", Integer.class, userId, skinId));
        assertEquals(0, battlePassMovementCount(userId));
    }

    @Test
    void anAlreadyOwnedSkinStillMarksTheLevelClaimed() throws Exception {
        long userId = registerUser("bpa");
        setXp(userId, properties.levels().get(2));
        long skinId = skinId("SK_AV_001");
        jdbcTemplate.update("INSERT INTO user_skin (user_id, skin_id) VALUES (?, ?)", userId, skinId);

        battlePassService.claim(userId, 3);

        assertEquals(1, claimCount(userId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_skin WHERE user_id = ? AND skin_id = ?", Integer.class, userId, skinId));
    }

    @Test
    void aFailedGrantRollsBackTheClaimAndLeavesTheLevelClaimable() throws Exception {
        long userId = registerUser("bpr");
        setXp(userId, properties.levels().getFirst());
        long balanceBefore = creditService.balance(userId);
        doThrow(new RuntimeException("Simulated reward failure"))
                .doCallRealMethod()
                .when(creditService)
                .credit(anyLong(), anyInt(), any(), anyString(), anyString());

        assertThrows(RuntimeException.class, () -> battlePassService.claim(userId, 1));

        assertEquals(0, claimCount(userId));
        assertEquals(0, battlePassMovementCount(userId));

        battlePassService.claim(userId, 1);

        assertEquals(1, claimCount(userId));
        assertEquals(1, battlePassMovementCount(userId));
        assertEquals(balanceBefore + 50, creditService.balance(userId));
    }

    @Test
    void concurrentDoubleClaimsOfTheSameLevelPayOnce() throws Exception {
        long userId = registerUser("bpcc");
        setXp(userId, properties.levels().getFirst());
        long balanceBefore = creditService.balance(userId);

        List<Boolean> results = runTogether(
                () -> claimSucceeds(userId, 1),
                () -> claimSucceeds(userId, 1));

        assertEquals(1, results.stream().filter(Boolean::booleanValue).count(), results.toString());
        assertTrue(results.contains(false), results.toString());
        assertEquals(1, claimCount(userId));
        assertEquals(1, battlePassMovementCount(userId));
        assertEquals(balanceBefore + 50, creditService.balance(userId));
    }

    private boolean claimSucceeds(long userId, int level) {
        try {
            battlePassService.claim(userId, level);
            return true;
        } catch (ConflictException exception) {
            return false;
        }
    }

    private List<Boolean> runTogether(Callable<Boolean> first, Callable<Boolean> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (Callable<Boolean> task : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Boolean> results = new ArrayList<>();
            for (Future<Boolean> future : futures) {
                results.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        }
    }

    private long registerUser(String prefix) throws Exception {
        String nickname = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        TestUsers.registerAndLogin(mockMvc, nickname);
        return jdbcTemplate.queryForObject("SELECT id FROM app_user WHERE nickname = ?", Long.class, nickname);
    }

    private void setXp(long userId, int xp) {
        jdbcTemplate.update("""
                INSERT INTO battle_pass_progress (user_id, season_code, xp) VALUES (?, ?, ?)
                """, userId, properties.seasonCode(), xp);
    }

    private int claimCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM battle_pass_claim WHERE user_id = ?", Integer.class, userId);
    }

    private int battlePassMovementCount(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM credit_transaction WHERE user_id = ? AND type = 'BATTLE_PASS'",
                Integer.class, userId);
    }

    private long skinId(String code) {
        return jdbcTemplate.queryForObject("SELECT id FROM skin WHERE code = ?", Long.class, code);
    }
}
