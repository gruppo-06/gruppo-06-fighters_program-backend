package it.fightersprogram.collection;

import java.time.OffsetDateTime;
import java.util.List;

import it.fightersprogram.catalog.EffectCardView;

public record DeckDetail(long id, String name, OffsetDateTime createdAt, List<DeckCardView> cards,
        List<EffectCardView> effects) {
}
