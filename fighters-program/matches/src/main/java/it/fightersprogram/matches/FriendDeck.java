package it.fightersprogram.matches;

import java.util.List;

import it.fightersprogram.collection.DeckCardView;

public record FriendDeck(long id, String name, int cardCount, int matchesPlayed, int wins,
        List<DeckCardView> cards) {
}
