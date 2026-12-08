package it.fightersprogram.progression;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import it.fightersprogram.common.error.NotFoundException;
import it.fightersprogram.cosmetics.SkinService;
import lombok.RequiredArgsConstructor;

/**
 * Fails the application startup when a configured skin reward does not exist. Runs after the cosmetic catalog
 * import, so the skins are already available.
 */
@Component
@Order(2)
@RequiredArgsConstructor
public class BattlePassRewardValidator implements ApplicationRunner {

    private final BattlePassProperties properties;
    private final SkinService skinService;

    @Override
    public void run(ApplicationArguments arguments) {
        for (BattlePassReward reward : properties.rewards()) {
            if (reward.type() != BattlePassRewardType.SKIN) {
                continue;
            }
            try {
                skinService.findByCode(reward.skinCode());
            } catch (NotFoundException exception) {
                throw new IllegalStateException("Invalid battle pass configuration: level " + reward.level()
                        + " references unknown skin code '" + reward.skinCode() + "'", exception);
            }
        }
    }
}
