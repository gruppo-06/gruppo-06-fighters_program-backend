package it.fightersprogram.progression;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class TrophyCatalog {

    private final List<TrophyDefinition> trophies;
    private final Map<String, TrophyDefinition> byCode;

    @Autowired
    public TrophyCatalog(
            @Value("${game.trophies.location:classpath:progression/trophies.json}") Resource resource,
            JsonMapper jsonMapper) {
        List<RawTrophy> rawEntries = readRawEntries(resource, jsonMapper);
        if (rawEntries.isEmpty()) {
            throw new IllegalStateException("Trophy catalog at " + resource + " must contain at least one trophy");
        }

        List<TrophyDefinition> validated = new ArrayList<>(rawEntries.size());
        Map<String, TrophyDefinition> indexed = new LinkedHashMap<>(rawEntries.size());

        for (int i = 0; i < rawEntries.size(); i++) {
            TrophyDefinition definition = validateEntry(rawEntries.get(i), i);
            if (indexed.putIfAbsent(definition.code(), definition) != null) {
                throw new IllegalStateException(
                        "Invalid trophy catalog: duplicate trophy code '" + definition.code() + "'");
            }
            validated.add(definition);
        }

        this.trophies = Collections.unmodifiableList(validated);
        this.byCode = Collections.unmodifiableMap(indexed);
    }

    public List<TrophyDefinition> all() {
        return trophies;
    }

    public Optional<TrophyDefinition> findByCode(String code) {
        return Optional.ofNullable(byCode.get(code));
    }

    private static List<RawTrophy> readRawEntries(Resource resource, JsonMapper jsonMapper) {
        if (resource == null || !resource.exists()) {
            throw new IllegalStateException("Trophy catalog resource not found: " + resource);
        }
        try (InputStream in = resource.getInputStream()) {
            RawTrophy[] array = jsonMapper.readValue(in, RawTrophy[].class);
            return array == null ? List.of() : List.of(array);
        } catch (JacksonException | IOException ex) {
            throw new IllegalStateException(
                    "Failed to parse trophy catalog from " + resource + ": " + ex.getMessage(), ex);
        }
    }

    private static TrophyDefinition validateEntry(RawTrophy raw, int index) {
        if (raw == null) {
            throw new IllegalStateException("Invalid trophy catalog: null entry at index " + index);
        }
        if (raw.code() == null || raw.code().isBlank()) {
            throw new IllegalStateException("Invalid trophy catalog: missing or blank 'code' at index " + index);
        }
        String code = raw.code().trim();

        if (raw.name() == null || raw.name().isBlank()) {
            throw new IllegalStateException("Invalid trophy '" + code + "': missing or blank 'name'");
        }
        if (raw.description() == null || raw.description().isBlank()) {
            throw new IllegalStateException("Invalid trophy '" + code + "': missing or blank 'description'");
        }
        if (raw.type() == null || raw.type().isBlank()) {
            throw new IllegalStateException("Invalid trophy '" + code + "': missing or blank 'type'");
        }

        TrophyType type;
        try {
            type = TrophyType.valueOf(raw.type().trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "Invalid trophy '" + code + "': unknown type '" + raw.type() + "'", ex);
        }

        if (raw.target() < 1) {
            throw new IllegalStateException(
                    "Invalid trophy '" + code + "': target must be >= 1, got " + raw.target());
        }
        if (raw.rewardCredits() < 0) {
            throw new IllegalStateException(
                    "Invalid trophy '" + code + "': rewardCredits must be >= 0, got " + raw.rewardCredits());
        }

        return new TrophyDefinition(
                code,
                raw.name().trim(),
                raw.description().trim(),
                type,
                raw.target(),
                raw.rewardCredits());
    }

    private record RawTrophy(
            String code,
            String name,
            String description,
            String type,
            int target,
            int rewardCredits) {
    }
}