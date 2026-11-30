package it.fightersprogram.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.Stream;

/**
 * Plays a match and records it round by round. End rules still provisional until SWD_EN01 (#11): a player who must
 * replace a knocked-out card with an empty deck loses (both at once: decided by health); at the turn limit the
 * healthier player wins, equal health is a draw.
 *
 * <p>Effect cards are shuffled among the fighters: a drawn effect card is played on the fighter drawn right after it.
 */
public final class MatchEngine {

    private static final long EFFECT_PLACEMENT_STREAM = 0x94D049BB133111EBL;

    private final TurnNarrator narrator = new TurnNarrator();

    public MatchResult play(List<FighterCard> deckOne, List<FighterCard> deckTwo, long seed, BaseRules rules) {
        return play(deckOne, deckTwo, seed, new BaseRuleSet(rules));
    }

    public MatchResult play(List<FighterCard> deckOne, List<FighterCard> deckTwo, long seed, RuleSet ruleSet) {
        return play(PlayerDeck.fightersOnly(deckOne), PlayerDeck.fightersOnly(deckTwo), seed, ruleSet);
    }

    public MatchResult play(PlayerDeck deckOne, PlayerDeck deckTwo, long seed, RuleSet ruleSet) {
        BaseRules rules = ruleSet.rules();
        requireDeckSize(deckOne.fighters(), rules, "one");
        requireDeckSize(deckTwo.fighters(), rules, "two");
        DeckShuffler shuffler = new DeckShuffler(seed);
        List<FighterCard> fightersOne = shuffler.shuffle(deckOne.fighters());
        List<FighterCard> fightersTwo = shuffler.shuffle(deckTwo.fighters());
        SplittableRandom placement = new SplittableRandom(seed ^ EFFECT_PLACEMENT_STREAM);
        PlayerState one = new PlayerState(PlayerSide.ONE, slots(fightersOne, deckOne.effects(), placement),
                rules.startingHealth());
        PlayerState two = new PlayerState(PlayerSide.TWO, slots(fightersTwo, deckTwo.effects(), placement),
                rules.startingHealth());
        return new Match(seed, ruleSet, one, two).play();
    }

    private static void requireDeckSize(List<FighterCard> deck, BaseRules rules, String player) {
        if (deck.size() != rules.deckSize()) {
            throw new IllegalArgumentException("Deck of player " + player + " must have " + rules.deckSize()
                    + " cards, got " + deck.size());
        }
    }

    private static List<Slot> slots(List<FighterCard> shuffledFighters, List<EffectCard> effects,
            SplittableRandom placement) {
        List<Object> cards = new ArrayList<>(shuffledFighters);
        for (EffectCard effect : effects) {
            cards.add(placement.nextInt(cards.size() + 1), effect);
        }
        List<Slot> slots = new ArrayList<>();
        for (int position = 0; position < cards.size(); position++) {
            Object card = cards.get(position);
            slots.add(card instanceof EffectCard effect
                    ? new Slot(position, null, effect)
                    : new Slot(position, (FighterCard) card, null));
        }
        return slots;
    }

    private record Slot(int position, FighterCard fighter, EffectCard effect) {

        boolean isEffect() {
            return effect != null;
        }

        String code() {
            return isEffect() ? effect.code() : fighter.code();
        }
    }

    private final class Match {

        private final long seed;
        private final RuleSet ruleSet;
        private final BaseRules rules;
        private final PlayerState one;
        private final PlayerState two;
        private final RuleSet.Duel duel;
        private final List<TurnLog> turns = new ArrayList<>();
        private final List<EffectEvent> pendingEvents = new ArrayList<>();

        Match(long seed, RuleSet ruleSet, PlayerState one, PlayerState two) {
            this.seed = seed;
            this.ruleSet = ruleSet;
            this.rules = ruleSet.rules();
            this.one = one;
            this.two = two;
            this.duel = ruleSet.startMatch(seed);
        }

        MatchResult play() {
            pendingEvents.addAll(one.drawFighter(true));
            pendingEvents.addAll(two.drawFighter(true));
            if (!one.hasCardInPlay() || !two.hasCardInPlay()) {
                return finish(exhaustedDeckOutcome(), MatchEndReason.DECK_EXHAUSTED, 0);
            }
            for (int turn = 1; turn <= rules.maxTurns(); turn++) {
                playTurn(turn);
                if (one.isDefeated() || two.isDefeated()) {
                    MatchOutcome winner = one.isDefeated() ? MatchOutcome.PLAYER_TWO_WINS : MatchOutcome.PLAYER_ONE_WINS;
                    return finish(winner, MatchEndReason.HEALTH_DEPLETED, turn);
                }
                if (!one.hasCardInPlay() || !two.hasCardInPlay()) {
                    return finish(exhaustedDeckOutcome(), MatchEndReason.DECK_EXHAUSTED, turn);
                }
            }
            return finish(healthierPlayer(), MatchEndReason.TURN_LIMIT, rules.maxTurns());
        }

        private void playTurn(int turn) {
            int roundNumber = 0;
            RoundResult round;
            do {
                roundNumber++;
                round = duel.resolve(one.inPlay(), two.inPlay());
                FighterLog fighterOne = one.recordRound(round.first(), round.second(), turn);
                FighterLog fighterTwo = two.recordRound(round.second(), round.first(), turn);
                int healthDamage = applyHealthDamage(round);
                boolean isMatchOver = one.isDefeated() || two.isDefeated();
                CardRef replacementOne = isMatchOver ? null : one.replaceIfKnockedOut(pendingEvents);
                CardRef replacementTwo = isMatchOver ? null : two.replaceIfKnockedOut(pendingEvents);
                TurnLog turnLog = new TurnLog(turn, roundNumber, fighterOne, fighterTwo, round.outcome(),
                        healthDamage, one.health(), two.health(), replacementOne, replacementTwo,
                        List.copyOf(pendingEvents), "");
                pendingEvents.clear();
                turns.add(turnLog.withNarration(narrator.narrate(turnLog)));
            } while (round.outcome() == RoundOutcome.NO_KNOCKOUT);
        }

        private int applyHealthDamage(RoundResult round) {
            return switch (round.outcome()) {
                case FIRST_KNOCKED_OUT -> one.takeDamage(duel.healthDamage(round.second(), round.first()));
                case SECOND_KNOCKED_OUT -> two.takeDamage(duel.healthDamage(round.first(), round.second()));
                case DOUBLE_KNOCKOUT, NO_KNOCKOUT -> 0;
            };
        }

        private MatchOutcome exhaustedDeckOutcome() {
            if (one.hasCardInPlay()) {
                return MatchOutcome.PLAYER_ONE_WINS;
            }
            if (two.hasCardInPlay()) {
                return MatchOutcome.PLAYER_TWO_WINS;
            }
            return healthierPlayer();
        }

        private MatchOutcome healthierPlayer() {
            if (one.health() == two.health()) {
                return MatchOutcome.DRAW;
            }
            return one.health() > two.health() ? MatchOutcome.PLAYER_ONE_WINS : MatchOutcome.PLAYER_TWO_WINS;
        }

        private MatchResult finish(MatchOutcome outcome, MatchEndReason reason, int turnsPlayed) {
            List<CardSummary> cards = Stream.concat(one.cardSummaries(), two.cardSummaries()).toList();
            MatchSummary summary = new MatchSummary(outcome, reason, turnsPlayed, cards);
            MatchLog log = new MatchLog(seed, ruleSet.mode(), rules.rulesVersion(), one.deckOrder(), two.deckOrder(),
                    turns, summary);
            return new MatchResult(outcome, reason, turnsPlayed, one.health(), two.health(), log);
        }
    }

    private static final class PlayerState {

        private final PlayerSide side;
        private final List<String> deckOrder;
        private final Deque<Slot> drawPile;
        private final Map<Slot, CardStatistics> statistics = new LinkedHashMap<>();
        private Slot inPlaySlot;
        private FighterInPlay inPlay;
        private int health;

        PlayerState(PlayerSide side, List<Slot> slots, int startingHealth) {
            this.side = side;
            this.deckOrder = slots.stream().map(Slot::code).toList();
            this.drawPile = new ArrayDeque<>(slots);
            this.health = startingHealth;
        }

        FighterInPlay inPlay() {
            return inPlay;
        }

        int health() {
            return health;
        }

        boolean isDefeated() {
            return health == 0;
        }

        boolean hasCardInPlay() {
            return inPlay != null;
        }

        List<EffectEvent> drawFighter(boolean beforeStrikes) {
            List<EffectCard> effects = new ArrayList<>();
            while (!drawPile.isEmpty()) {
                Slot slot = drawPile.poll();
                if (slot.isEffect()) {
                    effects.add(slot.effect());
                    continue;
                }
                inPlaySlot = slot;
                inPlay = FighterInPlay.enter(slot.fighter(), effects);
                return effects.stream()
                        .map(effect -> new EffectEvent(side, effect.code(), effect.name(), EffectEventKind.PLAYED,
                                slot.fighter().name(), 0, beforeStrikes))
                        .toList();
            }
            inPlaySlot = null;
            inPlay = null;
            return List.of();
        }

        FighterLog recordRound(FighterRound own, FighterRound opponent, int turn) {
            statistics.computeIfAbsent(inPlaySlot, slot -> new CardStatistics(turn)).record(own, opponent);
            inPlay = new FighterInPlay(own.card(), own.defenseAfter(), inPlay.effects(), inPlay.roundsInPlay() + 1);
            FighterCard card = own.card();
            return new FighterLog(inPlaySlot.position(), card.code(), card.name(), card.faction(),
                    own.hasFactionAdvantage(), card.attack(), own.effectiveAttack(), own.damageDealt(),
                    own.defenseBefore(), own.defenseAfter(), own.struckFirst(), own.dodged(), own.criticalHit());
        }

        int takeDamage(int damage) {
            int applied = Math.min(damage, health);
            health -= applied;
            return applied;
        }

        CardRef replaceIfKnockedOut(List<EffectEvent> events) {
            if (inPlay.remainingDefense() > 0) {
                return null;
            }
            events.addAll(drawFighter(false));
            if (inPlay == null) {
                return null;
            }
            return new CardRef(inPlaySlot.position(), inPlay.card().code(), inPlay.card().name());
        }

        List<String> deckOrder() {
            return deckOrder;
        }

        Stream<CardSummary> cardSummaries() {
            return statistics.entrySet().stream()
                    .map(entry -> entry.getValue().summarise(side, entry.getKey().position(), entry.getKey().code()));
        }
    }

    private static final class CardStatistics {

        private final int enteredOnTurn;
        private int roundsPlayed;
        private int damageDealt;
        private int damageTaken;
        private int knockouts;

        CardStatistics(int enteredOnTurn) {
            this.enteredOnTurn = enteredOnTurn;
        }

        void record(FighterRound own, FighterRound opponent) {
            roundsPlayed++;
            damageDealt += own.damageDealt();
            damageTaken += own.defenseBefore() - own.defenseAfter();
            if (opponent.isKnockedOut()) {
                knockouts++;
            }
        }

        CardSummary summarise(PlayerSide side, int position, String code) {
            return new CardSummary(side, position, code, enteredOnTurn, roundsPlayed,
                    damageDealt, damageTaken, knockouts);
        }
    }
}
