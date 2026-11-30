package it.fightersprogram.matches.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PlayerRecordTest {

    private static final long PLAYER = 1;
    private static final long FRIEND = 2;
    private static final long STRANGER = 3;
    private static final long PLAYER_DECK = 10;
    private static final long OTHER_PLAYER_DECK = 11;
    private static final long FRIEND_DECK = 20;
    private static final long STRANGER_DECK = 30;

    @Test
    void anEmptyHistoryHasNoMatchesAndNoWinRate() {
        PlayerRecord record = PlayerRecord.of(PLAYER, List.of());

        assertEquals(new PlayerRecord(0, 0, 0, 0, 0), record);
        assertEquals(0, record.winRate());
    }

    @Test
    void countsWinsLossesAndDrawsFromThePlayersSide() {
        List<Match> newestFirst = List.of(
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, PLAYER),
                finished(FRIEND, FRIEND_DECK, PLAYER, PLAYER_DECK, FRIEND),
                finished(STRANGER, STRANGER_DECK, PLAYER, PLAYER_DECK, null),
                finished(PLAYER, PLAYER_DECK, STRANGER, STRANGER_DECK, PLAYER));

        PlayerRecord record = PlayerRecord.of(PLAYER, newestFirst);

        assertEquals(4, record.played());
        assertEquals(2, record.wins());
        assertEquals(1, record.losses());
        assertEquals(1, record.draws());
        assertEquals(50, record.winRate());
    }

    @Test
    void theWinRateIsRoundedToTheNearestPercent() {
        List<Match> newestFirst = List.of(
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, PLAYER),
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, PLAYER),
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, FRIEND));

        assertEquals(67, PlayerRecord.of(PLAYER, newestFirst).winRate());
    }

    @Test
    void theWinStreakCountsTheLatestConsecutiveWins() {
        List<Match> newestFirst = List.of(
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, PLAYER),
                finished(FRIEND, FRIEND_DECK, PLAYER, PLAYER_DECK, PLAYER),
                finished(PLAYER, PLAYER_DECK, STRANGER, STRANGER_DECK, null),
                finished(PLAYER, PLAYER_DECK, STRANGER, STRANGER_DECK, PLAYER));

        assertEquals(2, PlayerRecord.of(PLAYER, newestFirst).winStreak());
    }

    @Test
    void aLatestLossMeansNoStreak() {
        List<Match> newestFirst = List.of(
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, FRIEND),
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, PLAYER));

        assertEquals(0, PlayerRecord.of(PLAYER, newestFirst).winStreak());
    }

    @Test
    void groupsTheRecordByTheDeckThePlayerUsedOnEitherSide() {
        List<Match> newestFirst = List.of(
                finished(PLAYER, PLAYER_DECK, FRIEND, FRIEND_DECK, PLAYER),
                finished(FRIEND, FRIEND_DECK, PLAYER, PLAYER_DECK, FRIEND),
                finished(STRANGER, STRANGER_DECK, PLAYER, OTHER_PLAYER_DECK, PLAYER));

        Map<Long, PlayerRecord> byDeck = PlayerRecord.byDeck(PLAYER, newestFirst);

        assertEquals(Map.of(
                PLAYER_DECK, new PlayerRecord(2, 1, 1, 0, 1),
                OTHER_PLAYER_DECK, new PlayerRecord(1, 1, 0, 0, 1)), byDeck);
    }

    private static Match finished(long challenger, long challengerDeck, long opponent, long opponentDeck,
            Long winner) {
        Match match = Match.challenge(challenger, opponent, challengerDeck);
        match.finish(opponent, opponentDeck, winner, 42L, "{}", "[]", "[]");
        return match;
    }
}
