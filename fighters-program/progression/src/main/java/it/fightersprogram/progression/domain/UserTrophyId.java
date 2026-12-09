package it.fightersprogram.progression.domain;

import java.io.Serializable;

public record UserTrophyId(Long userId, String trophyCode) implements Serializable {
}
