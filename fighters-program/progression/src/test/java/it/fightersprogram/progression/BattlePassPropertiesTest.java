package it.fightersprogram.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class BattlePassPropertiesTest {

    private static final List<Integer> PROVISIONAL_LEVELS =
            List.of(100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200, 4000);

    @Test
    void holdsTheSeasonConfiguration() {
        BattlePassProperties properties = properties(PROVISIONAL_LEVELS);

        assertEquals("S1", properties.seasonCode());
        assertEquals(LocalDate.of(2026, 12, 1), properties.startsOn());
        assertEquals(LocalDate.of(2027, 2, 28), properties.endsOn());
        assertEquals(50, properties.xpPerMatch());
        assertEquals(50, properties.xpPerWin());
        assertEquals(PROVISIONAL_LEVELS, properties.levels());
        assertEquals(7, properties.claimGraceDays());
        assertEquals(credits(1, 50), properties.rewardFor(1));
        assertEquals(credits(10, 50), properties.rewardFor(10));
    }

    @Test
    void theSeasonWindowIsInclusiveOnBothEnds() {
        BattlePassProperties properties = properties(PROVISIONAL_LEVELS);

        assertFalse(properties.isActiveOn(LocalDate.of(2026, 11, 30)));
        assertTrue(properties.isActiveOn(LocalDate.of(2026, 12, 1)));
        assertTrue(properties.isActiveOn(LocalDate.of(2027, 2, 28)));
        assertFalse(properties.isActiveOn(LocalDate.of(2027, 3, 1)));
    }

    @Test
    void aSingleDaySeasonIsValid() {
        BattlePassProperties properties = new BattlePassProperties("S1", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 1), 50, 50, PROVISIONAL_LEVELS, 7, rewards(PROVISIONAL_LEVELS.size()));

        assertTrue(properties.isActiveOn(LocalDate.of(2026, 12, 1)));
        assertFalse(properties.isActiveOn(LocalDate.of(2026, 12, 2)));
    }

    @Test
    void failsFastOnMissingLevels() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> properties(null));

        assertTrue(ex.getMessage().contains("levels"));
    }

    @Test
    void failsFastOnEmptyLevels() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> properties(List.of()));

        assertTrue(ex.getMessage().contains("levels"));
    }

    @Test
    void failsFastOnNonIncreasingLevels() {
        assertThrows(IllegalStateException.class, () -> properties(List.of(100, 100)));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> properties(List.of(250, 100)));

        assertTrue(ex.getMessage().contains("strictly increasing"));
    }

    @Test
    void failsFastOnNegativeLevelThreshold() {
        IllegalStateException ex =
                assertThrows(IllegalStateException.class, () -> properties(List.of(100, -50, 450)));

        assertTrue(ex.getMessage().contains("level 2"));
        assertTrue(ex.getMessage().contains("-50"));
    }

    @Test
    void failsFastOnNegativeXpPerMatch() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        -50, 50, PROVISIONAL_LEVELS, 7, rewards(PROVISIONAL_LEVELS.size())));

        assertTrue(ex.getMessage().contains("xp-per-match"));
        assertTrue(ex.getMessage().contains("-50"));
    }

    @Test
    void failsFastOnNegativeXpPerWin() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        50, -50, PROVISIONAL_LEVELS, 7, rewards(PROVISIONAL_LEVELS.size())));

        assertTrue(ex.getMessage().contains("xp-per-win"));
        assertTrue(ex.getMessage().contains("-50"));
    }

    @Test
    void failsFastWhenEndsOnIsBeforeStartsOn() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2027, 2, 28), LocalDate.of(2026, 12, 1),
                        50, 50, PROVISIONAL_LEVELS, 7, rewards(PROVISIONAL_LEVELS.size())));

        assertTrue(ex.getMessage().contains("ends-on"));
        assertTrue(ex.getMessage().contains("starts-on"));
    }

    @Test
    void failsFastOnMissingRewards() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        50, 50, PROVISIONAL_LEVELS, 7, null));
        assertTrue(ex.getMessage().contains("rewards"));

        IllegalStateException empty = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        50, 50, PROVISIONAL_LEVELS, 7, List.of()));
        assertTrue(empty.getMessage().contains("rewards"));
    }

    @Test
    void failsFastWhenALevelHasNoReward() {
        List<BattlePassReward> rewards = new ArrayList<>(rewards(PROVISIONAL_LEVELS.size()));
        rewards.removeIf(reward -> reward.level() == 5);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        50, 50, PROVISIONAL_LEVELS, 7, rewards));

        assertTrue(ex.getMessage().contains("level 5"));
        assertTrue(ex.getMessage().contains("no reward"));
    }

    @Test
    void failsFastOnARewardForAnUnknownLevel() {
        List<BattlePassReward> rewards = new ArrayList<>(rewards(PROVISIONAL_LEVELS.size()));
        rewards.set(0, credits(11, 50));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        50, 50, PROVISIONAL_LEVELS, 7, rewards));

        assertTrue(ex.getMessage().contains("level 11"));
        assertTrue(ex.getMessage().contains("1..10"));
    }

    @Test
    void failsFastOnDuplicateRewards() {
        List<BattlePassReward> rewards = new ArrayList<>(rewards(PROVISIONAL_LEVELS.size()));
        rewards.set(1, credits(1, 50));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28),
                        50, 50, PROVISIONAL_LEVELS, 7, rewards));

        assertTrue(ex.getMessage().contains("level 1"));
        assertTrue(ex.getMessage().contains("more than one reward"));
    }

    @Test
    void creditsRewardRequiresAPositiveAmount() {
        assertThrows(IllegalStateException.class, () -> new BattlePassReward(1, BattlePassRewardType.CREDITS, null,
                null));
        assertThrows(IllegalStateException.class, () -> new BattlePassReward(1, BattlePassRewardType.CREDITS, 0,
                null));
    }

    @Test
    void skinRewardRequiresASkinCode() {
        assertThrows(IllegalStateException.class, () -> new BattlePassReward(3, BattlePassRewardType.SKIN, null,
                null));
        assertThrows(IllegalStateException.class, () -> new BattlePassReward(3, BattlePassRewardType.SKIN, null,
                "  "));
    }

    @Test
    void bindingDefaultsClaimGraceDaysToSeven() {
        applicationContext()
                .withPropertyValues(seasonProperties())
                .run(context -> assertEquals(7, context.getBean(BattlePassProperties.class).claimGraceDays()));
    }

    @Test
    void bindingReadsTheSeasonProperties() {
        String[] values = seasonProperties();
        String[] withGrace = java.util.Arrays.copyOf(values, values.length + 1);
        withGrace[values.length] = "game.battle-pass.claim-grace-days=7";

        applicationContext()
                .withPropertyValues(withGrace)
                .run(context -> {
                    BattlePassProperties properties = context.getBean(BattlePassProperties.class);
                    assertEquals("S1", properties.seasonCode());
                    assertEquals(LocalDate.of(2026, 12, 1), properties.startsOn());
                    assertEquals(LocalDate.of(2027, 2, 28), properties.endsOn());
                    assertEquals(50, properties.xpPerMatch());
                    assertEquals(50, properties.xpPerWin());
                    assertEquals(PROVISIONAL_LEVELS, properties.levels());
                    assertEquals(7, properties.claimGraceDays());
                    assertEquals(10, properties.rewards().size());
                    assertEquals(BattlePassRewardType.SKIN, properties.rewardFor(3).type());
                    assertEquals("SK_AV_001", properties.rewardFor(3).skinCode());
                });
    }

    private ApplicationContextRunner applicationContext() {
        return new ApplicationContextRunner().withUserConfiguration(EnableBattlePassProperties.class);
    }

    private static BattlePassProperties properties(List<Integer> levels) {
        int levelCount = levels == null ? 0 : levels.size();
        return new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28), 50, 50, levels, 7,
                rewards(levelCount));
    }

    private static List<BattlePassReward> rewards(int levelCount) {
        List<BattlePassReward> rewards = new ArrayList<>(levelCount);
        for (int level = 1; level <= levelCount; level++) {
            rewards.add(credits(level, 50));
        }
        return rewards;
    }

    private static BattlePassReward credits(int level, int amount) {
        return new BattlePassReward(level, BattlePassRewardType.CREDITS, amount, null);
    }

    private static String[] seasonProperties() {
        List<String> values = new ArrayList<>(List.of(
                "game.battle-pass.season-code=S1",
                "game.battle-pass.starts-on=2026-12-01",
                "game.battle-pass.ends-on=2027-02-28",
                "game.battle-pass.xp-per-match=50",
                "game.battle-pass.xp-per-win=50",
                "game.battle-pass.levels=100,250,450,700,1000,1400,1900,2500,3200,4000"));
        for (int level = 1; level <= PROVISIONAL_LEVELS.size(); level++) {
            values.add("game.battle-pass.rewards[" + (level - 1) + "].level=" + level);
            if (level == 3) {
                values.add("game.battle-pass.rewards[" + (level - 1) + "].type=SKIN");
                values.add("game.battle-pass.rewards[" + (level - 1) + "].skin-code=SK_AV_001");
            } else {
                values.add("game.battle-pass.rewards[" + (level - 1) + "].type=CREDITS");
                values.add("game.battle-pass.rewards[" + (level - 1) + "].amount=50");
            }
        }
        return values.toArray(String[]::new);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(BattlePassProperties.class)
    static class EnableBattlePassProperties {
    }
}
