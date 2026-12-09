package it.fightersprogram.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class EffectDeckTest {

    private static final BaseRules RULES = new BaseRules(1, 1000, 3, 5, 20);
    private static final EffectCard FRAME_TRAP = new EffectCard("EF07", "Frame Trap", EffectType.FRAME_TRAP);
    private static final EffectCard PUNISH = new EffectCard("EF13", "Punish", EffectType.PUNISH);

    private final MatchEngine engine = new MatchEngine();

    @Test
    void effectCardsAreShuffledAmongTheFighters() {
        Set<Integer> positions = new HashSet<>();
        for (long seed = 0; seed < 40; seed++) {
            MatchResult result = play(seed, List.of(FRAME_TRAP), List.of());
            List<String> order = result.log().deckOneOrder();
            assertEquals(4, order.size());
            positions.add(order.indexOf(FRAME_TRAP.code()));
        }

        assertEquals(Set.of(0, 1, 2, 3), positions);
    }

    @Test
    void addingEffectsKeepsTheOrderOfTheFighters() {
        for (long seed = 0; seed < 20; seed++) {
            List<String> withoutEffects = play(seed, List.of(), List.of()).log().deckOneOrder();
            List<String> withEffects = play(seed, List.of(FRAME_TRAP, PUNISH), List.of()).log().deckOneOrder();

            assertEquals(withoutEffects, withEffects.stream().filter(code -> code.startsWith("A")).toList());
        }
    }

    @Test
    void aDrawnEffectIsPlayedOnTheFighterThatEntersWithIt() {
        for (long seed = 0; seed < 40; seed++) {
            MatchResult result = play(seed, List.of(FRAME_TRAP), List.of());
            List<String> order = result.log().deckOneOrder();
            int effectPosition = order.indexOf(FRAME_TRAP.code());
            List<EffectEvent> played = events(result).stream()
                    .filter(event -> event.kind() == EffectEventKind.PLAYED)
                    .toList();
            boolean fighterFollows = effectPosition < order.size() - 1;
            boolean fighterWasDrawn = fighterFollows && result.log().turns().stream()
                    .anyMatch(turn -> turn.fighterOne().deckPosition() == effectPosition + 1);
            if (fighterWasDrawn) {
                assertEquals(1, played.size(), "seed " + seed);
                assertEquals(PlayerSide.ONE, played.getFirst().player());
                assertEquals(FRAME_TRAP.code(), played.getFirst().effectCode());
                assertEquals(fighterName(order.get(effectPosition + 1)), played.getFirst().cardName());
            } else {
                assertTrue(played.isEmpty(), "seed " + seed);
            }
        }
    }

    @Test
    void anEffectPlayedAtTheStartIsLoggedInTheFirstRound() {
        for (long seed = 0; seed < 40; seed++) {
            MatchResult result = play(seed, List.of(FRAME_TRAP), List.of());
            if (result.log().deckOneOrder().getFirst().equals(FRAME_TRAP.code())) {
                TurnLog first = result.log().turns().getFirst();
                assertEquals(EffectEventKind.PLAYED, first.effects().getFirst().kind());
                assertTrue(first.narration().startsWith("Il giocatore 1 gioca Frame Trap su "), first.narration());
                return;
            }
        }
        throw new AssertionError("No seed puts the effect on top of the deck");
    }

    private MatchResult play(long seed, List<EffectCard> effectsOne, List<EffectCard> effectsTwo) {
        return engine.play(new PlayerDeck(fighters("A"), effectsOne), new PlayerDeck(fighters("B"), effectsTwo), seed,
                new AdvancedRuleSet(RULES, false));
    }

    private static List<EffectEvent> events(MatchResult result) {
        return result.log().turns().stream().flatMap(turn -> turn.effects().stream()).toList();
    }

    private static String fighterName(String code) {
        return "Fighter " + code;
    }

    private static List<FighterCard> fighters(String prefix) {
        return List.of(fighter(prefix + "01"), fighter(prefix + "02"), fighter(prefix + "03"));
    }

    private static FighterCard fighter(String code) {
        return new FighterCard(code, fighterName(code), Faction.AFRICAN, 250, 600, 500, 250);
    }
}
