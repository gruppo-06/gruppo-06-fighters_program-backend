package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import it.fightersprogram.catalog.importer.CardEntry;
import it.fightersprogram.catalog.importer.CardStats;
import it.fightersprogram.catalog.importer.CatalogFile;
import it.fightersprogram.catalog.importer.CatalogReader;
import tools.jackson.databind.json.JsonMapper;

class CardClassBalanceTest {

    private static final double MIN_GAP_BETWEEN_TIERS = 1.15;
    private static final double MAX_SPREAD_WITHIN_CLASS_AND_RARITY = 1.15;

    private enum Tier {
        LOW, MEDIUM, HIGH
    }

    private enum Stat {
        HEALTH(CardStats::def), ATTACK(CardStats::atk), SPEED(CardStats::vel), CRITICAL(CardStats::crt);

        private final ToIntFunction<CardStats> value;

        Stat(ToIntFunction<CardStats> value) {
            this.value = value;
        }

        int of(CardEntry card) {
            return value.applyAsInt(card.stats());
        }
    }

    private static final Map<String, Map<Stat, Tier>> PROFILES = Map.of(
            "Combattenti", profile(Tier.MEDIUM, Tier.MEDIUM, Tier.MEDIUM, Tier.MEDIUM),
            "Assassini", profile(Tier.LOW, Tier.MEDIUM, Tier.HIGH, Tier.MEDIUM),
            "Colossi", profile(Tier.MEDIUM, Tier.HIGH, Tier.LOW, Tier.MEDIUM),
            "Specialisti", profile(Tier.MEDIUM, Tier.LOW, Tier.MEDIUM, Tier.HIGH),
            "Sentinelle", profile(Tier.HIGH, Tier.MEDIUM, Tier.LOW, Tier.MEDIUM));

    private final List<CardEntry> cards = new CatalogReader(JsonMapper.builder().build())
            .readAll("classpath*:catalog/*.json").stream()
            .map(CatalogFile::cards)
            .flatMap(List::stream)
            .toList();

    @Test
    void everyCardBelongsToAClassWithAProfile() {
        assertEquals(PROFILES.keySet(), cards.stream().map(CardEntry::fighterClass).collect(Collectors.toSet()));
    }

    @ParameterizedTest
    @EnumSource(Stat.class)
    void aHigherTierIsClearlyAboveALowerOneWithinEveryRarity(Stat stat) {
        cards.stream().collect(Collectors.groupingBy(CardEntry::rarity)).forEach((rarity, sameRarity) -> {
            List<Tier> tiers = Arrays.stream(Tier.values())
                    .filter(tier -> !cardsIn(sameRarity, stat, tier).isEmpty())
                    .toList();
            for (int index = 1; index < tiers.size(); index++) {
                CardEntry strongestBelow = strongest(stat, cardsIn(sameRarity, stat, tiers.get(index - 1)));
                CardEntry weakestAbove = weakest(stat, cardsIn(sameRarity, stat, tiers.get(index)));
                assertTrue(stat.of(weakestAbove) >= stat.of(strongestBelow) * MIN_GAP_BETWEEN_TIERS,
                        "%s %s: %s %s (%d) is too close to %s %s (%d)".formatted(rarity, stat, tiers.get(index),
                                weakestAbove.id(), stat.of(weakestAbove), tiers.get(index - 1),
                                strongestBelow.id(), stat.of(strongestBelow)));
            }
        });
    }

    @ParameterizedTest
    @EnumSource(Stat.class)
    void cardsOfTheSameClassAndRarityStayClose(Stat stat) {
        Map<String, List<CardEntry>> groups = cards.stream()
                .collect(Collectors.groupingBy(card -> card.fighterClass() + " " + card.rarity()));
        groups.forEach((group, members) -> {
            int lowest = stat.of(weakest(stat, members));
            int highest = stat.of(strongest(stat, members));
            assertTrue(highest <= lowest * MAX_SPREAD_WITHIN_CLASS_AND_RARITY,
                    "%s of %s ranges from %d to %d".formatted(stat, group, lowest, highest));
        });
    }

    @Test
    void noTwoCardsOfTheSameClassHaveTheSameStats() {
        Map<String, List<CardEntry>> byClass = cards.stream().collect(Collectors.groupingBy(CardEntry::fighterClass));
        byClass.forEach((fighterClass, members) -> {
            Set<CardStats> distinct = members.stream().map(CardEntry::stats).collect(Collectors.toSet());
            assertEquals(members.size(), distinct.size(), fighterClass + " has cards with identical stats");
        });
    }

    private static List<CardEntry> cardsIn(List<CardEntry> group, Stat stat, Tier tier) {
        return group.stream().filter(card -> PROFILES.get(card.fighterClass()).get(stat) == tier).toList();
    }

    private static CardEntry strongest(Stat stat, List<CardEntry> group) {
        return group.stream().max((first, second) -> Integer.compare(stat.of(first), stat.of(second))).orElseThrow();
    }

    private static CardEntry weakest(Stat stat, List<CardEntry> group) {
        return group.stream().min((first, second) -> Integer.compare(stat.of(first), stat.of(second))).orElseThrow();
    }

    private static Map<Stat, Tier> profile(Tier health, Tier attack, Tier speed, Tier critical) {
        return Map.of(Stat.HEALTH, health, Stat.ATTACK, attack, Stat.SPEED, speed, Stat.CRITICAL, critical);
    }
}
