package it.fightersprogram.progression;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import it.fightersprogram.common.error.NotFoundException;
import it.fightersprogram.cosmetics.SkinService;

class BattlePassRewardValidatorTest {

    private final SkinService skinService = mock(SkinService.class);

    @Test
    void acceptsSkinCodesThatExistInTheCatalog() {
        BattlePassProperties properties = properties(List.of(
                new BattlePassReward(1, BattlePassRewardType.CREDITS, 50, null),
                new BattlePassReward(2, BattlePassRewardType.SKIN, null, "SK_AV_001"),
                new BattlePassReward(3, BattlePassRewardType.SKIN, null, "SK_AV_002")));

        new BattlePassRewardValidator(properties, skinService).run(null);

        verify(skinService).findByCode("SK_AV_001");
        verify(skinService).findByCode("SK_AV_002");
    }

    @Test
    void failsWhenASkinCodeDoesNotExist() {
        BattlePassProperties properties = properties(List.of(
                new BattlePassReward(1, BattlePassRewardType.CREDITS, 50, null),
                new BattlePassReward(2, BattlePassRewardType.SKIN, null, "SK_MISSING"),
                new BattlePassReward(3, BattlePassRewardType.CREDITS, 50, null)));
        when(skinService.findByCode("SK_MISSING")).thenThrow(new NotFoundException("Skin not found: SK_MISSING"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new BattlePassRewardValidator(properties, skinService).run(null));

        assertTrue(ex.getMessage().contains("level 2"));
        assertTrue(ex.getMessage().contains("SK_MISSING"));
    }

    private static BattlePassProperties properties(List<BattlePassReward> rewards) {
        List<Integer> levels = new ArrayList<>();
        for (int level = 1; level <= rewards.size(); level++) {
            levels.add(level * 100);
        }
        return new BattlePassProperties("S1", LocalDate.of(2026, 12, 1), LocalDate.of(2027, 2, 28), 50, 50, levels, 7,
                rewards);
    }
}
