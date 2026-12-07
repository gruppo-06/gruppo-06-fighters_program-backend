package it.fightersprogram.matches.domain;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public record PlayerRecord(int played, int wins, int losses, int draws, int winStreak) {

    private static final double PERCENT = 100.0;

    public static PlayerRecord of(long playerId, List<Match> finishedNewestFirst) {
        List<MatchResultForPlayer> results = finishedNewestFirst.stream()
                .map(match -> match.resultFor(playerId))
                .toList();
        int winStreak = (int) results.stream()
                .takeWhile(result -> result == MatchResultForPlayer.WIN)
                .count();
        return new PlayerRecord(results.size(), count(results, MatchResultForPlayer.WIN),
                count(results, MatchResultForPlayer.LOSS), count(results, MatchResultForPlayer.DRAW), winStreak);
    }

    public static Map<Long, PlayerRecord> byDeck(long playerId, List<Match> finishedNewestFirst) {
        return finishedNewestFirst.stream()
                .collect(Collectors.groupingBy(match -> match.deckOf(playerId), LinkedHashMap::new,
                        Collectors.collectingAndThen(Collectors.toList(), matches -> of(playerId, matches))));
    }

    public int winRate() {
        return played == 0 ? 0 : (int) Math.round(wins * PERCENT / played);
    }

    private static int count(List<MatchResultForPlayer> results, MatchResultForPlayer wanted) {
        return (int) results.stream().filter(result -> result == wanted).count();
    }
}
