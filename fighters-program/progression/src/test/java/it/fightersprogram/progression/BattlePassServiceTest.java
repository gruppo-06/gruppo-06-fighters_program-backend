package it.fightersprogram.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import it.fightersprogram.cosmetics.SkinService;
import it.fightersprogram.economy.CreditService;
import it.fightersprogram.progression.domain.BattlePassClaimRepository;
import it.fightersprogram.progression.domain.BattlePassProgressRepository;

class BattlePassServiceTest {

    private final BattlePassService service = new BattlePassService(mock(MatchDeduplicator.class),
            mock(BattlePassProgressRepository.class), mock(BattlePassClaimRepository.class), properties(),
            mock(CreditService.class), mock(SkinService.class), Clock.systemUTC());

    @Test
    void xpBelowTheFirstThresholdIsLevelZero() {
        assertEquals(0, service.levelOf(0));
        assertEquals(0, service.levelOf(99));
    }

    @Test
    void exactlyTheFirstThresholdIsLevelOne() {
        assertEquals(1, service.levelOf(100));
    }

    @Test
    void xpJustBelowTheSecondThresholdStaysOnTheFirstLevel() {
        assertEquals(1, service.levelOf(249));
    }

    @Test
    void exactlyTheSecondThresholdIsTheSecondLevel() {
        assertEquals(2, service.levelOf(250));
    }

    @Test
    void xpBeyondTheLastThresholdStaysOnTheLastLevel() {
        assertEquals(10, service.levelOf(4000));
        assertEquals(10, service.levelOf(10_000));
    }

    private static BattlePassProperties properties() {
        List<Integer> levels = List.of(100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200, 4000);
        List<BattlePassReward> rewards = new ArrayList<>();
        for (int level = 1; level <= levels.size(); level++) {
            rewards.add(new BattlePassReward(level, BattlePassRewardType.CREDITS, 50, null));
        }
        return new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28), 50, 50, levels, 7,
                rewards);
    }
}
