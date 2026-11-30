package it.fightersprogram.matches;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.collection.DeckCardView;
import it.fightersprogram.collection.DeckDetail;
import it.fightersprogram.collection.DeckService;
import it.fightersprogram.identity.Friend;
import it.fightersprogram.identity.FriendService;
import it.fightersprogram.identity.UserDirectory;
import it.fightersprogram.matches.domain.Match;
import it.fightersprogram.matches.domain.MatchRepository;
import it.fightersprogram.matches.domain.PlayerRecord;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FriendProfileService {

    private static final int RECENT_MATCHES = 5;
    private static final PlayerRecord UNUSED_DECK = PlayerRecord.of(0, List.of());

    private final FriendService friendService;
    private final UserDirectory userDirectory;
    private final DeckService deckService;
    private final MatchRepository matchRepository;

    public FriendProfile profile(long userId, String nickname) {
        Friend friend = friendService.friendOf(userId, nickname);
        List<Match> matches = matchRepository.findAllFinishedFor(friend.userId());
        List<Match> againstUser = matches.stream().filter(match -> match.involves(userId)).toList();
        return new FriendProfile(friend.nickname(), friend.since(),
                MatchRecordView.of(PlayerRecord.of(friend.userId(), matches)),
                MatchRecordView.of(PlayerRecord.of(userId, againstUser)),
                recentMatches(friend.userId(), matches),
                decks(friend.userId(), PlayerRecord.byDeck(friend.userId(), matches)));
    }

    private List<RecentMatch> recentMatches(long friendId, List<Match> matches) {
        return matches.stream()
                .limit(RECENT_MATCHES)
                .map(match -> new RecentMatch(userDirectory.nicknameOf(match.otherPlayer(friendId)),
                        match.resultFor(friendId).name(), match.getFinishedAt()))
                .toList();
    }

    private List<FriendDeck> decks(long friendId, Map<Long, PlayerRecord> recordByDeck) {
        return deckService.findDeckDetails(friendId).stream()
                .map(deck -> toFriendDeck(deck, recordByDeck.getOrDefault(deck.id(), UNUSED_DECK)))
                .sorted(Comparator.comparingInt(FriendDeck::matchesPlayed).reversed())
                .toList();
    }

    private static FriendDeck toFriendDeck(DeckDetail deck, PlayerRecord record) {
        int cardCount = deck.cards().stream().mapToInt(DeckCardView::copies).sum();
        return new FriendDeck(deck.id(), deck.name(), cardCount, record.played(), record.wins(), deck.cards());
    }
}
