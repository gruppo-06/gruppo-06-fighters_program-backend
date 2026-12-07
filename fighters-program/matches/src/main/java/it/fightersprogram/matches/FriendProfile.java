package it.fightersprogram.matches;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * A friend's public game profile. {@code headToHead} is seen from the viewer's side: its wins are the viewer's wins
 * against the friend.
 */
public record FriendProfile(String nickname, OffsetDateTime friendsSince, MatchRecordView stats,
        MatchRecordView headToHead, List<RecentMatch> recentMatches, List<FriendDeck> decks) {
}
