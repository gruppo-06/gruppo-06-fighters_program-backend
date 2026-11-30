package it.fightersprogram.matches;

import it.fightersprogram.matches.domain.PlayerRecord;

public record MatchRecordView(int played, int wins, int losses, int draws, int winRate, int winStreak) {

    static MatchRecordView of(PlayerRecord record) {
        return new MatchRecordView(record.played(), record.wins(), record.losses(), record.draws(), record.winRate(),
                record.winStreak());
    }
}
