package it.fightersprogram.collection.domain;

import java.io.Serializable;

public record UserEffectCardId(Long userId, Short effectCardId) implements Serializable {
}
