package it.fightersprogram.engine;

import java.util.Objects;

public record EffectCard(String code, String name, EffectType type) {

    public EffectCard {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Effect code must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Effect " + code + " must have a name");
        }
        Objects.requireNonNull(type, "type");
    }
}
