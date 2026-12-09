package it.fightersprogram.matches;

public record MatchFinished(long matchId, long challengerId, long opponentId, Long winnerId) {
}
