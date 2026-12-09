package it.fightersprogram.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.fightersprogram.catalog.domain.EffectCard;
import it.fightersprogram.catalog.domain.EffectCardRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EffectCardService {

    private final EffectCardRepository effectCardRepository;

    public List<EffectCardView> findAll() {
        return effectCardRepository.findAllByOrderByCodeAsc().stream().map(EffectCardService::toView).toList();
    }

    public List<Short> findAllIds() {
        return effectCardRepository.findAll().stream().map(EffectCard::getId).toList();
    }

    public Map<String, EffectCardView> findByCodes(Collection<String> codes) {
        if (codes.isEmpty()) {
            return Map.of();
        }
        return effectCardRepository.findAllByCodeIn(codes).stream()
                .map(EffectCardService::toView)
                .collect(Collectors.toMap(EffectCardView::code, Function.identity()));
    }

    public Map<Short, EffectCardView> findByIds(Collection<Short> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return effectCardRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(EffectCard::getId, EffectCardService::toView));
    }

    public Map<String, Short> findIdsByCodes(Collection<String> codes) {
        if (codes.isEmpty()) {
            return Map.of();
        }
        return effectCardRepository.findAllByCodeIn(codes).stream()
                .collect(Collectors.toMap(EffectCard::getCode, EffectCard::getId));
    }

    public Optional<String> imageFileOf(String code) {
        return effectCardRepository.findByCode(code).map(EffectCard::getImageFile);
    }

    private static EffectCardView toView(EffectCard card) {
        return new EffectCardView(card.getCode(), card.getName(), card.getDescription(), card.getEffectType(),
                "/api/effect-cards/" + card.getCode() + "/image");
    }
}
