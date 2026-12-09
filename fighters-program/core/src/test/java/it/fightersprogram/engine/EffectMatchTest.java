package it.fightersprogram.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class EffectMatchTest {

    private static final int MAX_SEEDS = 3000;

    private final MatchEngine engine = new MatchEngine();

    @Test
    void aOneShotEffectIsGoneAfterItsStrike() {
        PlayerDeck one = deck("A", 1, 100, 600, effect(EffectType.HIT_COMBO_3));
        PlayerDeck two = deck("B", 1, 100, 600);

        MatchResult result = firstMatch(one, two, rules(1, 1000), effectOnTop(EffectType.HIT_COMBO_3));

        TurnLog first = round(result, 0);
        TurnLog second = round(result, 1);
        assertEquals(3, first.fighterOne().hits());
        assertEquals(List.of("EF-HIT_COMBO_3"), first.fighterOne().activeEffects());
        assertEquals(1, second.fighterOne().hits());
        assertEquals(List.of(), second.fighterOne().activeEffects());
    }

    @Test
    void finalMoveDrainsTheOpposingPlayerEveryRound() {
        PlayerDeck one = deck("A", 1, 100, 600, effect(EffectType.FINAL_MOVE));
        PlayerDeck two = deck("B", 1, 100, 600);

        MatchResult result = firstMatch(one, two, rules(1, 1000), effectOnTop(EffectType.FINAL_MOVE));

        TurnLog first = round(result, 0);
        assertEquals(1000 - first.fighterOne().directHealthDamage(), first.healthTwoAfter());
        assertEquals(600, first.fighterTwo().defenseAfter());
    }

    @Test
    void finalMoveCanFinishAPlayerWhoseHealthIsAlreadyLow() {
        PlayerDeck one = deck("A", 1, 300, 5000, effect(EffectType.FINAL_MOVE));
        PlayerDeck two = deck("B", 1, 100, 600);

        MatchResult result = firstMatch(one, two, rules(1, 100), effectOnTop(EffectType.FINAL_MOVE));

        assertEquals(MatchOutcome.PLAYER_ONE_WINS, result.outcome());
        assertEquals(MatchEndReason.HEALTH_DEPLETED, result.endReason());
    }

    @Test
    void arcadeChallengeRestoresDefenseOnEveryKnockout() {
        PlayerDeck one = deck("A", 3, 400, 1000, effect(EffectType.ARCADE_CHALLENGE));
        PlayerDeck two = deck("B", 3, 150, 300);

        MatchResult result = firstMatch(one, two, rules(3, 5000), effectOnTop(EffectType.ARCADE_CHALLENGE)
                .and(match -> healedRound(match) >= 0));

        int index = healedRound(result);
        TurnLog healed = round(result, index);
        EffectEvent event = event(healed, EffectEventKind.ARCADE_HEALED);
        int expected = Math.min(400, 1000 - healed.fighterOne().defenseAfter());
        assertEquals(expected, event.amount());
        int defenseNextRound = round(result, index + 1).fighterOne().defenseBefore();
        assertEquals(healed.fighterOne().defenseAfter() + expected, defenseNextRound);
    }

    @Test
    void rematchBringsTheFighterBackOnceWithReducedDefense() {
        PlayerDeck one = deck("A", 2, 10, 100, effect(EffectType.REMATCH));
        PlayerDeck two = deck("B", 2, 500, 5000);

        MatchResult result = firstMatch(one, two, rules(2, 5000), effectOnTop(EffectType.REMATCH)
                .and(match -> round(match, 0).outcome() == RoundOutcome.FIRST_KNOCKED_OUT)
                .and(match -> round(match, 1).outcome() == RoundOutcome.FIRST_KNOCKED_OUT));

        TurnLog knockedOut = round(result, 0);
        TurnLog back = round(result, 1);
        TurnLog replaced = round(result, 2);
        assertEquals(RoundOutcome.FIRST_KNOCKED_OUT, knockedOut.outcome());
        event(knockedOut, EffectEventKind.REMATCH);
        assertEquals(0, knockedOut.healthDamage());
        assertEquals(5000, knockedOut.healthOneAfter());
        assertEquals(knockedOut.fighterOne().deckPosition(), back.fighterOne().deckPosition());
        assertEquals(50, back.fighterOne().defenseBefore());
        assertNotEquals(back.fighterOne().deckPosition(), replaced.fighterOne().deckPosition());
    }

    @Test
    void continueSometimesSendsTheKnockedOutFighterBackIntoTheDeckOnce() {
        PlayerDeck one = deck("A", 3, 10, 100, effect(EffectType.CONTINUE));
        PlayerDeck two = deck("B", 3, 500, 5000);
        int matches = 0;
        int continued = 0;
        for (long seed = 0; seed < MAX_SEEDS && matches < 400; seed++) {
            MatchResult result = engine.play(one, two, seed, advanced(rules(3, 5000)));
            if (!effectOnTop(EffectType.CONTINUE).test(result)) {
                continue;
            }
            matches++;
            long events = events(result).stream().filter(e -> e.kind() == EffectEventKind.CONTINUED).count();
            assertTrue(events <= 1);
            if (events == 1) {
                continued++;
                int position = round(result, 0).fighterOne().deckPosition();
                long entries = result.log().turns().stream()
                        .filter(turn -> turn.roundNumber() == 1 && turn.fighterOne().deckPosition() == position)
                        .count();
                assertEquals(2, entries, "seed " + seed);
            }
        }

        double rate = (double) continued / matches;
        assertTrue(rate > 0.15 && rate < 0.35, "continue rate " + rate);
    }

    @Test
    void timeUpKnocksOutTheWeakerCardInPlay() {
        PlayerDeck one = deck("A", 2, 100, 600, effect(EffectType.TIME_UP));
        PlayerDeck two = deck("B", 2, 100, 600);

        MatchResult result = firstMatch(one, two, rules(2, 5000),
                match -> match.log().deckOneOrder().indexOf("EF-TIME_UP") == 1
                        && match.log().turns().stream().anyMatch(EffectMatchTest::isTimeUpAfterAKnockout));

        int index = IntStream.range(0, result.log().turns().size())
                .filter(i -> round(result, i).effects().stream()
                        .anyMatch(e -> e.kind() == EffectEventKind.TIME_UP_KNOCKOUT))
                .findFirst().orElseThrow();
        TurnLog played = round(result, index);
        EffectEvent knockout = event(played, EffectEventKind.TIME_UP_KNOCKOUT);
        assertEquals(played.fighterTwo().cardName(), knockout.cardName());
        assertEquals(100, knockout.amount());
        assertEquals(5000 - healthLostByTwoBefore(result, index) - 100, played.healthTwoAfter());
        assertNotEquals(played.fighterTwo().deckPosition(), round(result, index + 1).fighterTwo().deckPosition());
    }

    @Test
    void timeUpBetweenTwoEqualCardsKnocksOutNobody() {
        PlayerDeck one = deck("A", 1, 100, 600, effect(EffectType.TIME_UP));
        PlayerDeck two = deck("B", 1, 100, 600);

        MatchResult result = firstMatch(one, two, rules(1, 1000), effectOnTop(EffectType.TIME_UP));

        assertTrue(events(result).stream().noneMatch(e -> e.kind() == EffectEventKind.TIME_UP_KNOCKOUT));
        assertEquals(600, round(result, 0).fighterTwo().defenseBefore());
    }

    @Test
    void randomCharacterSwapsTheFighterWithARandomOneStillInTheDeck() {
        PlayerDeck one = deck("A", 3, 100, 600, effect(EffectType.RANDOM_CHARACTER));
        PlayerDeck two = deck("B", 3, 100, 600);
        boolean swappedWithALaterCard = false;
        for (long seed = 0; seed < MAX_SEEDS; seed++) {
            MatchResult result = engine.play(one, two, seed, advanced(rules(3, 5000)));
            if (!effectOnTop(EffectType.RANDOM_CHARACTER).test(result)) {
                continue;
            }
            EffectEvent swap = event(round(result, 0), EffectEventKind.CHARACTER_SWAPPED);
            assertEquals(round(result, 0).fighterOne().cardName(), swap.cardName());
            swappedWithALaterCard |= !swap.cardName().equals("Fighter " + result.log().deckOneOrder().get(1));
        }

        assertTrue(swappedWithALaterCard);
    }

    @Test
    void matchUpSwapsTheCardsStillToDraw() {
        PlayerDeck one = deck("A", 3, 10, 100, effect(EffectType.MATCH_UP));
        PlayerDeck two = deck("B", 3, 500, 5000);

        MatchResult result = firstMatch(one, two, rules(3, 5000), effectOnTop(EffectType.MATCH_UP)
                .and(match -> round(match, 0).outcome() == RoundOutcome.FIRST_KNOCKED_OUT));

        event(round(result, 0), EffectEventKind.DECKS_SWAPPED);
        assertTrue(round(result, 0).fighterOne().cardCode().startsWith("A"));
        assertTrue(round(result, 0).replacementOne().code().startsWith("B"));
    }

    @Test
    void comboBreakerCancelsTheEffectsOfTheOpposingCard() {
        PlayerDeck one = deck("A", 1, 100, 600, effect(EffectType.COMBO_BREAKER));
        PlayerDeck two = deck("B", 1, 100, 600, effect(EffectType.FRAME_TRAP));

        MatchResult result = firstMatch(one, two, rules(1, 1000), effectOnTop(EffectType.COMBO_BREAKER)
                .and(match -> match.log().deckTwoOrder().getFirst().equals("EF-FRAME_TRAP")));

        TurnLog first = round(result, 0);
        assertEquals(first.fighterTwo().cardName(), event(first, EffectEventKind.EFFECTS_CANCELLED).cardName());
        assertEquals(List.of(), first.fighterTwo().activeEffects());
        assertEquals(List.of(), first.fighterOne().activeEffects());
    }

    private MatchResult firstMatch(PlayerDeck one, PlayerDeck two, BaseRules rules, Predicate<MatchResult> wanted) {
        for (long seed = 0; seed < MAX_SEEDS; seed++) {
            MatchResult result = engine.play(one, two, seed, advanced(rules));
            if (wanted.test(result)) {
                return result;
            }
        }
        return fail("No seed gives the wanted match");
    }

    private static int healthLostByTwoBefore(MatchResult result, int index) {
        return index == 0 ? 0 : 5000 - round(result, index - 1).healthTwoAfter();
    }

    private static boolean isTimeUpAfterAKnockout(TurnLog turn) {
        return turn.outcome() == RoundOutcome.FIRST_KNOCKED_OUT
                && turn.effects().stream().anyMatch(e -> e.kind() == EffectEventKind.TIME_UP_KNOCKOUT);
    }

    private static int healedRound(MatchResult result) {
        List<TurnLog> turns = result.log().turns();
        for (int index = 0; index < turns.size() - 1; index++) {
            boolean healed = turns.get(index).effects().stream()
                    .anyMatch(e -> e.kind() == EffectEventKind.ARCADE_HEALED);
            if (healed && turns.get(index).fighterOne().defenseAfter() < 1000) {
                return index;
            }
        }
        return -1;
    }

    private static Predicate<MatchResult> effectOnTop(EffectType type) {
        return result -> result.log().deckOneOrder().getFirst().equals("EF-" + type.name());
    }

    private static TurnLog round(MatchResult result, int index) {
        return result.log().turns().get(index);
    }

    private static EffectEvent event(TurnLog turn, EffectEventKind kind) {
        return turn.effects().stream().filter(e -> e.kind() == kind).findFirst()
                .orElseThrow(() -> new AssertionError("No " + kind + " in " + turn.effects()));
    }

    private static List<EffectEvent> events(MatchResult result) {
        return result.log().turns().stream().flatMap(turn -> turn.effects().stream()).toList();
    }

    private static RuleSet advanced(BaseRules rules) {
        return new AdvancedRuleSet(rules, false);
    }

    private static BaseRules rules(int deckSize, int startingHealth) {
        return new BaseRules(1, startingHealth, deckSize, 5, 20);
    }

    private static List<EffectCard> effect(EffectType type) {
        return List.of(new EffectCard("EF-" + type.name(), type.name(), type));
    }

    private static PlayerDeck deck(String prefix, int size, int attack, int defense) {
        return deck(prefix, size, attack, defense, List.of());
    }

    private static PlayerDeck deck(String prefix, int size, int attack, int defense, List<EffectCard> effects) {
        List<FighterCard> fighters = IntStream.rangeClosed(1, size)
                .mapToObj(index -> new FighterCard(prefix + "0" + index, "Fighter " + prefix + "0" + index,
                        Faction.AFRICAN, attack, defense, 500, 250))
                .toList();
        return new PlayerDeck(fighters, effects);
    }
}
