package it.fightersprogram.progression;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The reward of a battle pass level: credits with their amount or a skin with its catalog code and name.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BattlePassRewardView(
        String type,
        Integer amount,
        BattlePassSkinView skin) {
}
