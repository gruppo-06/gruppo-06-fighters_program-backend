package it.fightersprogram.progression.domain;

import java.io.Serializable;

public record BattlePassClaimId(Long userId, String seasonCode, Short level) implements Serializable {
}
