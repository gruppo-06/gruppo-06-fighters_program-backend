package it.fightersprogram.progression;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DailyChallengeAssigner {

    private final DailyChallengeCatalog catalog;

    public List<DailyChallengeTemplate> challengesFor(long userId, LocalDate date) {
        Objects.requireNonNull(date, "date");

        List<DailyChallengeTemplate> pool = new ArrayList<>(catalog.all());
        Collections.shuffle(pool, new Random(Objects.hash(userId, date.toEpochDay())));
        return List.copyOf(pool.subList(0, catalog.perDay()));
    }
}
