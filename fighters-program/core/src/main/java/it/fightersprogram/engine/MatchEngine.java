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
    private static final long EFFECT_RANDOM_STREAM = 0xBF58476D1CE4E5B9L;
    private static final int MAX_ROUNDS_PER_TURN = 200;
    private static final List<EffectType> INSTANT_EFFECTS = List.of(EffectType.RANDOM_CHARACTER, EffectType.MATCH_UP,
            EffectType.COMBO_BREAKER, EffectType.TIME_UP);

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
        private final SplittableRandom effectRandom;
        private final List<TurnLog> turns = new ArrayList<>();
        private final List<EffectEvent> pendingEvents = new ArrayList<>();

        Match(long seed, RuleSet ruleSet, PlayerState one, PlayerState two) {
            this.seed = seed;
            this.ruleSet = ruleSet;
            this.rules = ruleSet.rules();
            this.one = one;
            this.two = two;
            this.duel = ruleSet.startMatch(seed);
            this.effectRandom = new SplittableRandom(seed ^ EFFECT_RANDOM_STREAM);
        }

        MatchResult play() {
            List<EffectCard> playedByOne = draw(one, true);
            List<EffectCard> playedByTwo = draw(two, true);
            resolveInstantEffects(one, two, playedByOne, true);
            resolveInstantEffects(two, one, playedByTwo, true);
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
            boolean isTurnOver;
            do {
                roundNumber++;
                round = duel.resolve(one.inPlay(), two.inPlay());
                FighterLog fighterOne = one.recordRound(round.first(), round.second(), turn);
                FighterLog fighterTwo = two.recordRound(round.second(), round.first(), turn);
                two.takeDamage(round.first().directHealthDamage());
                one.takeDamage(round.second().directHealthDamage());
                int healthDamage = applyHealthDamage(round);
                healAfterKnockout(one, round.first(), round.second());
                healAfterKnockout(two, round.second(), round.first());
                boolean isMatchOver = one.isDefeated() || two.isDefeated();
                int entriesOne = one.entries();
                int entriesTwo = two.entries();
                if (!isMatchOver) {
                    List<EffectCard> playedByOne = replaceIfKnockedOut(one);
                    List<EffectCard> playedByTwo = replaceIfKnockedOut(two);
                    resolveInstantEffects(one, two, playedByOne, false);
                    resolveInstantEffects(two, one, playedByTwo, false);
                }
                CardRef replacementOne = one.entries() == entriesOne ? null : one.inPlayRef();
                CardRef replacementTwo = two.entries() == entriesTwo ? null : two.inPlayRef();
                TurnLog turnLog = new TurnLog(turn, roundNumber, fighterOne, fighterTwo, round.outcome(),
                        healthDamage, one.health(), two.health(), replacementOne, replacementTwo,
                        List.copyOf(pendingEvents), "");
                pendingEvents.clear();
                turns.add(turnLog.withNarration(narrator.narrate(turnLog)));
                isTurnOver = round.outcome() != RoundOutcome.NO_KNOCKOUT || isMatchOver
                        || replacementOne != null || replacementTwo != null
                        || !one.hasCardInPlay() || !two.hasCardInPlay() || roundNumber == MAX_ROUNDS_PER_TURN;
            } while (!isTurnOver);
        }

        private List<EffectCard> draw(PlayerState player, boolean beforeStrikes) {
            List<EffectCard> played = player.drawFighter();
            played.forEach(effect -> pendingEvents.add(event(player, effect, EffectEventKind.PLAYED,
                    player.inPlay().card().name(), 0, beforeStrikes)));
            return played;
        }

        private List<EffectCard> replaceIfKnockedOut(PlayerState player) {
            if (!player.hasCardInPlay() || player.inPlay().remainingDefense() > 0) {
                return List.of();
            }
            FighterInPlay knockedOut = player.inPlay();
            EffectCard rematch = knockedOut.effectOf(EffectType.REMATCH);
            if (rematch != null) {
                int defense = EffectRules.share(knockedOut.card().defense(), EffectRules.REMATCH_DEFENSE_SHARE);
                player.comeBack(defense, rematch);
                pendingEvents.add(event(player, rematch, EffectEventKind.REMATCH, knockedOut.card().name(), defense,
                        false));
                return List.of();
            }
            EffectCard continueCard = knockedOut.effectOf(EffectType.CONTINUE);
            if (continueCard != null && effectRandom.nextDouble() < EffectRules.CONTINUE_CHANCE) {
                player.returnToDeck(effectRandom);
                pendingEvents.add(event(player, continueCard, EffectEventKind.CONTINUED, knockedOut.card().name(), 0,
                        false));
            }
            return draw(player, false);
        }

        private void resolveInstantEffects(PlayerState owner, PlayerState opponent, List<EffectCard> played,
                boolean beforeStrikes) {
            for (EffectCard effect : played) {
                if (!owner.hasCardInPlay() || !INSTANT_EFFECTS.contains(effect.type())) {
                    continue;
                }
                owner.removeEffect(effect);
                switch (effect.type()) {
                    case RANDOM_CHARACTER -> {
                        if (owner.swapWithRandomFighter(effectRandom)) {
                            pendingEvents.add(event(owner, effect, EffectEventKind.CHARACTER_SWAPPED,
                                    owner.inPlay().card().name(), 0, beforeStrikes));
                        }
                    }
                    case MATCH_UP -> {
                        owner.swapDrawPiles(opponent);
                        pendingEvents.add(event(owner, effect, EffectEventKind.DECKS_SWAPPED,
                                owner.inPlay().card().name(), 0, beforeStrikes));
                    }
                    case COMBO_BREAKER -> {
                        if (opponent.hasCardInPlay() && !opponent.inPlay().effects().isEmpty()) {
                            opponent.clearEffects();
                            pendingEvents.add(event(owner, effect, EffectEventKind.EFFECTS_CANCELLED,
                                    opponent.inPlay().card().name(), 0, beforeStrikes));
                        }
                    }
                    case TIME_UP -> timeUp(owner, opponent, effect, beforeStrikes);
                    default -> throw new IllegalStateException("Not an instant effect: " + effect.type());
                }
            }
        }

        private void timeUp(PlayerState owner, PlayerState opponent, EffectCard effect, boolean beforeStrikes) {
            if (!opponent.hasCardInPlay()) {
                return;
            }
            int ownDefense = owner.inPlay().remainingDefense();
            int opponentDefense = opponent.inPlay().remainingDefense();
            if (ownDefense == opponentDefense) {
                return;
            }
            PlayerState loser = ownDefense < opponentDefense ? owner : opponent;
            PlayerState survivor = loser == owner ? opponent : owner;
            int healthLost = loser.takeDamage(survivor.inPlay().card().attack());
            pendingEvents.add(event(owner, effect, EffectEventKind.TIME_UP_KNOCKOUT, loser.inPlay().card().name(),
                    healthLost, beforeStrikes));
            loser.knockOut();
            List<EffectCard> played = replaceIfKnockedOut(loser);
            resolveInstantEffects(loser, survivor, played, beforeStrikes);
        }

        private void healAfterKnockout(PlayerState player, FighterRound own, FighterRound opponent) {
            if (own.isKnockedOut() || !opponent.isKnockedOut() || !player.inPlay().has(EffectType.ARCADE_CHALLENGE)) {
                return;
            }
            FighterInPlay fighter = player.inPlay();
            int maxDefense = fighter.card().defense();
            int healed = Math.min(EffectRules.share(maxDefense, EffectRules.ARCADE_CHALLENGE_HEALED_SHARE),
                    maxDefense - fighter.remainingDefense());
            if (healed > 0) {
                player.heal(healed);
                pendingEvents.add(event(player, fighter.effectOf(EffectType.ARCADE_CHALLENGE),
                        EffectEventKind.ARCADE_HEALED, fighter.card().name(), healed, false));
            }
        }

        private static EffectEvent event(PlayerState player, EffectCard effect, EffectEventKind kind, String cardName,
                int amount, boolean beforeStrikes) {
            return new EffectEvent(player.side(), effect.code(), effect.name(), kind, cardName, amount, beforeStrikes);
        }

        private int applyHealthDamage(RoundResult round) {
            return switch (round.outcome()) {
                case FIRST_KNOCKED_OUT -> knockoutDamage(one, duel.healthDamage(round.second(), round.first()));
                case SECOND_KNOCKED_OUT -> knockoutDamage(two, duel.healthDamage(round.first(), round.second()));
                case DOUBLE_KNOCKOUT, NO_KNOCKOUT -> 0;
            };
        }

        private static int knockoutDamage(PlayerState loser, int damage) {
            boolean comesBack = loser.inPlay().has(EffectType.REMATCH);
            return comesBack ? 0 : loser.takeDamage(damage);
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
            MatchLog log = new MatchLog(seed, ruleSet.mode(), rules.rulesVersion(), rules.startingHealth(),
                    one.deckOrder(), two.deckOrder(),
                    turns, summary);
            return new MatchResult(outcome, reason, turnsPlayed, one.health(), two.health(), log);
        }
    }

    private static final class PlayerState {

        private final PlayerSide side;
        private final List<String> deckOrder;
        private Deque<Slot> drawPile;
        private final Map<Slot, CardStatistics> statistics = new LinkedHashMap<>();
        private Slot inPlaySlot;
        private FighterInPlay inPlay;
        private int health;
        private int entries;

        PlayerState(PlayerSide side, List<Slot> slots, int startingHealth) {
            this.side = side;
            this.deckOrder = slots.stream().map(Slot::code).toList();
            this.drawPile = new ArrayDeque<>(slots);
            this.health = startingHealth;
        }

        PlayerSide side() {
            return side;
        }

        FighterInPlay inPlay() {
            return inPlay;
        }

        int health() {
            return health;
        }

        int entries() {
            return entries;
        }

        boolean isDefeated() {
            return health == 0;
        }

        boolean hasCardInPlay() {
            return inPlay != null;
        }

        CardRef inPlayRef() {
            if (inPlay == null) {
                return null;
            }
            return new CardRef(inPlaySlot.position(), inPlay.card().code(), inPlay.card().name());
        }

        List<EffectCard> drawFighter() {
            List<EffectCard> effects = new ArrayList<>();
            while (!drawPile.isEmpty()) {
                Slot slot = drawPile.poll();
                if (slot.isEffect()) {
                    effects.add(slot.effect());
                    continue;
                }
                enter(slot, FighterInPlay.enter(slot.fighter(), effects));
                return effects;
            }
            inPlaySlot = null;
            inPlay = null;
            return List.of();
        }

        private void enter(Slot slot, FighterInPlay fighter) {
            inPlaySlot = slot;
            inPlay = fighter;
            entries++;
        }

        void comeBack(int defense, EffectCard usedEffect) {
            enter(inPlaySlot, new FighterInPlay(inPlay.card(), defense, without(inPlay.effects(), usedEffect), 0));
        }

        void returnToDeck(SplittableRandom random) {
            List<Slot> pile = new ArrayList<>(drawPile);
            pile.add(random.nextInt(pile.size() + 1), inPlaySlot);
            drawPile = new ArrayDeque<>(pile);
        }

        boolean swapWithRandomFighter(SplittableRandom random) {
            List<Slot> pile = new ArrayList<>(drawPile);
            List<Integer> fighterIndexes = new ArrayList<>();
            for (int index = 0; index < pile.size(); index++) {
                if (!pile.get(index).isEffect()) {
                    fighterIndexes.add(index);
                }
            }
            if (fighterIndexes.isEmpty()) {
                return false;
            }
            int chosen = fighterIndexes.get(random.nextInt(fighterIndexes.size()));
            Slot incoming = pile.set(chosen, inPlaySlot);
            drawPile = new ArrayDeque<>(pile);
            enter(incoming, FighterInPlay.enter(incoming.fighter(), inPlay.effects()));
            return true;
        }

        void swapDrawPiles(PlayerState other) {
            Deque<Slot> own = drawPile;
            drawPile = other.drawPile;
            other.drawPile = own;
        }

        void removeEffect(EffectCard effect) {
            inPlay = new FighterInPlay(inPlay.card(), inPlay.remainingDefense(), without(inPlay.effects(), effect),
                    inPlay.roundsInPlay());
        }

        void clearEffects() {
            inPlay = new FighterInPlay(inPlay.card(), inPlay.remainingDefense(), List.of(), inPlay.roundsInPlay());
        }

        void knockOut() {
            inPlay = new FighterInPlay(inPlay.card(), 0, inPlay.effects(), inPlay.roundsInPlay());
        }

        void heal(int amount) {
            inPlay = new FighterInPlay(inPlay.card(), inPlay.remainingDefense() + amount, inPlay.effects(),
                    inPlay.roundsInPlay());
        }

        FighterLog recordRound(FighterRound own, FighterRound opponent, int turn) {
            statistics.computeIfAbsent(inPlaySlot, slot -> new CardStatistics(turn)).record(own, opponent);
            List<String> activeEffects = inPlay.effects().stream().map(EffectCard::code).toList();
            List<EffectCard> remainingEffects = inPlay.effects();
            for (EffectType used : own.usedEffects()) {
                remainingEffects = without(remainingEffects, inPlay.effectOf(used));
            }
            inPlay = new FighterInPlay(own.card(), own.defenseAfter(), remainingEffects, inPlay.roundsInPlay() + 1);
            FighterCard card = own.card();
            return new FighterLog(inPlaySlot.position(), card.code(), card.name(), card.faction(),
                    own.hasFactionAdvantage(), card.attack(), own.effectiveAttack(), own.damageDealt(),
                    own.defenseBefore(), own.defenseAfter(), own.struckFirst(), own.dodged(), own.criticalHit(),
                    own.hits(), own.reflectedDamage(), own.directHealthDamage(), activeEffects);
        }

        private static List<EffectCard> without(List<EffectCard> effects, EffectCard removed) {
            List<EffectCard> remaining = new ArrayList<>(effects);
            remaining.remove(removed);
            return remaining;
        }

        int takeDamage(int damage) {
            int applied = Math.min(damage, health);
            health -= applied;
            return applied;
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
