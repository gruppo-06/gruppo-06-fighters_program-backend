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
public class DailyChallengeCatalog {

    private final List<DailyChallengeTemplate> templates;
    private final Map<String, DailyChallengeTemplate> byCode;
    private final int perDay;

    @Autowired
    public DailyChallengeCatalog(
            @Value("${game.daily-challenges.location:classpath:progression/daily-challenges.json}") Resource resource,
            JsonMapper jsonMapper,
            @Value("${game.daily-challenges.per-day:3}") int perDay) {
        if (perDay < 1) {
            throw new IllegalStateException(
                    "Invalid daily challenge configuration: game.daily-challenges.per-day must be >= 1, got " + perDay);
        }

        List<RawChallenge> rawEntries = readRawEntries(resource, jsonMapper);
        if (rawEntries.isEmpty()) {
            throw new IllegalStateException(
                    "Daily challenge catalog at " + resource + " must contain at least one template");
        }
        if (perDay > rawEntries.size()) {
            throw new IllegalStateException(
                    "Invalid daily challenge configuration: game.daily-challenges.per-day=" + perDay
                            + " exceeds the number of templates (" + rawEntries.size() + ")");
        }

        List<DailyChallengeTemplate> validated = new ArrayList<>(rawEntries.size());
        Map<String, DailyChallengeTemplate> indexed = new LinkedHashMap<>(rawEntries.size());

        for (int i = 0; i < rawEntries.size(); i++) {
            DailyChallengeTemplate template = validateEntry(rawEntries.get(i), i);
            if (indexed.putIfAbsent(template.code(), template) != null) {
                throw new IllegalStateException(
                        "Invalid daily challenge catalog: duplicate template code '" + template.code() + "'");
            }
            validated.add(template);
        }

        this.templates = Collections.unmodifiableList(validated);
        this.byCode = Collections.unmodifiableMap(indexed);
        this.perDay = perDay;
    }

    public List<DailyChallengeTemplate> all() {
        return templates;
    }

    public Optional<DailyChallengeTemplate> findByCode(String code) {
        return Optional.ofNullable(byCode.get(code));
    }

    public int perDay() {
        return perDay;
    }

    private static List<RawChallenge> readRawEntries(Resource resource, JsonMapper jsonMapper) {
        if (resource == null || !resource.exists()) {
            throw new IllegalStateException("Daily challenge catalog resource not found: " + resource);
        }
        try (InputStream in = resource.getInputStream()) {
            RawChallenge[] array = jsonMapper.readValue(in, RawChallenge[].class);
            return array == null ? List.of() : List.of(array);
        } catch (JacksonException | IOException ex) {
            throw new IllegalStateException(
                    "Failed to parse daily challenge catalog from " + resource + ": " + ex.getMessage(), ex);
        }
    }

    private static DailyChallengeTemplate validateEntry(RawChallenge raw, int index) {
        if (raw == null) {
            throw new IllegalStateException("Invalid daily challenge catalog: null entry at index " + index);
        }
        if (raw.code() == null || raw.code().isBlank()) {
            throw new IllegalStateException(
                    "Invalid daily challenge catalog: missing or blank 'code' at index " + index);
        }
        String code = raw.code().trim();

        if (raw.description() == null || raw.description().isBlank()) {
            throw new IllegalStateException(
                    "Invalid daily challenge '" + code + "': missing or blank 'description'");
        }
        if (raw.type() == null || raw.type().isBlank()) {
            throw new IllegalStateException("Invalid daily challenge '" + code + "': missing or blank 'type'");
        }

        DailyChallengeType type;
        try {
            type = DailyChallengeType.valueOf(raw.type().trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "Invalid daily challenge '" + code + "': unknown type '" + raw.type() + "'", ex);
        }

        if (raw.target() < 1) {
            throw new IllegalStateException(
                    "Invalid daily challenge '" + code + "': target must be >= 1, got " + raw.target());
        }
        if (raw.rewardCredits() < 1) {
            throw new IllegalStateException(
                    "Invalid daily challenge '" + code + "': rewardCredits must be >= 1, got "
                            + raw.rewardCredits());
        }

        return new DailyChallengeTemplate(
                code,
                raw.description().trim(),
                type,
                raw.target(),
                raw.rewardCredits());
    }

    private record RawChallenge(
            String code,
            String description,
            String type,
            int target,
            int rewardCredits) {
    }
}
