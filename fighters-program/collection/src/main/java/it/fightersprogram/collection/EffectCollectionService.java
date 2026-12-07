package it.fightersprogram.collection;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.catalog.EffectCardService;
import it.fightersprogram.catalog.EffectCardView;
import it.fightersprogram.collection.domain.UserEffectCard;
import it.fightersprogram.collection.domain.UserEffectCardRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EffectCollectionService {

    static final int STARTER_EFFECT_CARDS = 3;

    private final UserEffectCardRepository userEffectCardRepository;
    private final EffectCardService effectCardService;
    private final SecureRandom random = new SecureRandom();

    public List<EffectCardView> ownedEffects(long userId) {
        return effectCardService.findByIds(ownedIds(userId)).values().stream()
                .sorted(Comparator.comparing(EffectCardView::code))
                .toList();
    }

    public Set<String> ownedCodes(long userId) {
        return ownedEffects(userId).stream().map(EffectCardView::code).collect(Collectors.toSet());
    }

    @Transactional
    public void grantStarterEffects(long userId) {
        List<Short> ids = new ArrayList<>(effectCardService.findAllIds());
        Collections.shuffle(ids, random);
        ids.stream()
                .limit(STARTER_EFFECT_CARDS)
                .forEach(id -> userEffectCardRepository.save(new UserEffectCard(userId, id)));
    }

    private List<Short> ownedIds(long userId) {
        return userEffectCardRepository.findByUserId(userId).stream().map(UserEffectCard::getEffectCardId).toList();
    }
}
